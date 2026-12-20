package com.ferra.directchat;
import android.net.wifi.WifiManager;
import android.content.Context;
import android.util.Log;
import java.net.*;
import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.concurrent.atomic.AtomicBoolean;

final class NatTraversal {
    interface Listener {
        void onMappedAddress(String ip, int port, String method);
        void onHolePunchSuccess();
    }

    private final Context context;
    private final Listener listener;
    private UPnPHelper upnp;
    private DatagramSocket punchSocket;
    private final AtomicBoolean running = new AtomicBoolean(true);
    private Thread traversalThread, punchThread;
    private String remoteIp;
    private int remotePort;
    private int localPort;

    NatTraversal(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
    }

    void start() {
        traversalThread = new Thread(() -> {
            try {
                punchSocket = new DatagramSocket();
                punchSocket.setReuseAddress(true);
                punchSocket.setSoTimeout(500);
                localPort = punchSocket.getLocalPort();
                Log.i("YapOn", "NAT: local UDP port " + localPort);

                // 1. Try UPnP (works on WiFi)
                if (isOnWifi()) {
                    Log.i("YapOn", "NAT: trying UPnP...");
                    upnp = new UPnPHelper();
                    final Object lock = new Object();
                    final String[] result = new String[1];
                    final int[] resultPort = new int[1];
                    upnp.mapPortAsync(localPort, (ip, port) -> {
                        synchronized (lock) { result[0] = ip; resultPort[0] = port; lock.notify(); }
                    });
                    synchronized (lock) { lock.wait(5000); }
                    if (result[0] != null) {
                        Log.i("YapOn", "NAT: UPnP success " + result[0] + ":" + resultPort[0]);
                        listener.onMappedAddress(result[0], resultPort[0], "upnp");
                        return;
                    }
                }

                // 2. STUN probe from our punch socket to detect external address
                String[][] stunServers = {
                    {"stun.l.google.com", "19302"},
                    {"stun.cloudflare.com", "3478"},
                    {"stun1.l.google.com", "19302"}
                };
                String extIp = null;
                int extPort1 = 0, extPort2 = 0;

                for (int i = 0; i < stunServers.length && running.get(); i++) {
                    int[] mapped = stunProbe(punchSocket, stunServers[i][0], Integer.parseInt(stunServers[i][1]));
                    if (mapped != null) {
                        String ip = (mapped[0] & 0xFF) + "." + (mapped[1] & 0xFF) + "." + (mapped[2] & 0xFF) + "." + (mapped[3] & 0xFF);
                        int port = mapped[4];
                        Log.i("YapOn", "NAT: STUN " + stunServers[i][0] + " -> " + ip + ":" + port);
                        if (extIp == null) { extIp = ip; extPort1 = port; }
                        else { extPort2 = port; break; }
                    }
                }

                if (extIp == null) {
                    Log.i("YapOn", "NAT: STUN probes failed");
                    return;
                }

                // 3. Analyze NAT type and predict port
                int predictedPort;
                String method;
                if (extPort2 == 0 || extPort1 == extPort2) {
                    // Cone NAT or only one probe succeeded — use the port we got
                    predictedPort = extPort1;
                    method = "stun";
                } else {
                    // Symmetric NAT — try port prediction
                    int delta = extPort2 - extPort1;
                    if (Math.abs(delta) <= 10) {
                        predictedPort = extPort2 + delta;
                        method = "predicted";
                        Log.i("YapOn", "NAT: symmetric, delta=" + delta + ", predicted=" + predictedPort);
                    } else {
                        // Random allocation — can't predict, send what we have
                        predictedPort = extPort2;
                        method = "symmetric";
                        Log.i("YapOn", "NAT: symmetric random allocation, delta=" + delta);
                    }
                }

                listener.onMappedAddress(extIp, predictedPort, method);

            } catch (Exception e) {
                Log.e("YapOn", "NAT traversal error", e);
            }
        }, "nat-traversal");
        traversalThread.start();
    }

    void setRemoteEndpoint(String ip, int port) {
        this.remoteIp = ip;
        this.remotePort = port;
        startHolePunch();
    }

    private void startHolePunch() {
        if (punchSocket == null || remoteIp == null || remotePort == 0) return;
        punchThread = new Thread(() -> {
            try {
                InetAddress addr = InetAddress.getByName(remoteIp);
                byte[] ping = "YAPHOLE".getBytes();
                Log.i("YapOn", "NAT: hole punching to " + remoteIp + ":" + remotePort);

                // Send packets to remote + a range of nearby ports (for symmetric NAT)
                for (int attempt = 0; attempt < 60 && running.get(); attempt++) {
                    // Send to the exact port
                    punchSocket.send(new DatagramPacket(ping, ping.length, addr, remotePort));
                    // Also try nearby ports for symmetric NAT prediction
                    for (int offset = -5; offset <= 5; offset++) {
                        int p = remotePort + offset;
                        if (p > 0 && p < 65536 && p != remotePort) {
                            punchSocket.send(new DatagramPacket(ping, ping.length, addr, p));
                        }
                    }

                    // Check if we received anything back
                    byte[] buf = new byte[64];
                    try {
                        DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                        punchSocket.receive(pkt);
                        String data = new String(pkt.getData(), 0, pkt.getLength());
                        if (data.startsWith("YAP")) {
                            Log.i("YapOn", "NAT: hole punch SUCCESS from " + pkt.getAddress() + ":" + pkt.getPort());
                            listener.onHolePunchSuccess();
                            // Keep sending to maintain the hole
                            while (running.get()) {
                                punchSocket.send(new DatagramPacket(ping, ping.length, addr, pkt.getPort()));
                                Thread.sleep(1000);
                            }
                            return;
                        }
                    } catch (SocketTimeoutException ignored) {}

                    Thread.sleep(100);
                }
                Log.i("YapOn", "NAT: hole punch timed out after 60 attempts");
            } catch (Exception e) {
                if (running.get()) Log.e("YapOn", "NAT: hole punch error", e);
            }
        }, "hole-punch");
        punchThread.start();
    }

    int getLocalPort() { return localPort; }

    void stop() {
        running.set(false);
        if (upnp != null) upnp.removeMapping();
        if (punchSocket != null) { try { punchSocket.close(); } catch (Exception ignored) {} }
        if (traversalThread != null) traversalThread.interrupt();
        if (punchThread != null) punchThread.interrupt();
    }

    private boolean isOnWifi() {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            android.net.NetworkInfo ni = cm.getActiveNetworkInfo();
            return ni != null && ni.getType() == android.net.ConnectivityManager.TYPE_WIFI;
        } catch (Exception e) { return false; }
    }

    // Minimal STUN Binding Request + response parser
    private static int[] stunProbe(DatagramSocket sock, String host, int port) {
        try {
            byte[] txId = new byte[12];
            new SecureRandom().nextBytes(txId);
            ByteBuffer req = ByteBuffer.allocate(20);
            req.putShort((short) 0x0001); // Binding Request
            req.putShort((short) 0x0000); // Length
            req.putInt(0x2112A442);       // Magic Cookie
            req.put(txId);
            byte[] data = req.array();

            InetAddress addr = InetAddress.getByName(host);
            sock.send(new DatagramPacket(data, data.length, addr, port));

            byte[] buf = new byte[256];
            DatagramPacket pkt = new DatagramPacket(buf, buf.length);
            int oldTimeout = sock.getSoTimeout();
            sock.setSoTimeout(2000);
            try { sock.receive(pkt); } finally { sock.setSoTimeout(oldTimeout); }

            ByteBuffer resp = ByteBuffer.wrap(pkt.getData(), 0, pkt.getLength());
            if (resp.remaining() < 20) return null;
            short type = resp.getShort();
            if (type != 0x0101) return null; // Not Binding Response
            short length = resp.getShort();
            int cookie = resp.getInt();
            resp.position(20); // Skip header

            while (resp.remaining() >= 4) {
                short attrType = resp.getShort();
                short attrLen = resp.getShort();
                int attrStart = resp.position();

                // XOR-MAPPED-ADDRESS (0x0020) or MAPPED-ADDRESS (0x0001)
                if ((attrType == 0x0020 || attrType == 0x0001) && attrLen >= 8) {
                    resp.get(); // reserved
                    byte family = resp.get();
                    if (family == 0x01) { // IPv4
                        short mappedPort = resp.getShort();
                        byte[] ip = new byte[4];
                        resp.get(ip);
                        if (attrType == 0x0020) {
                            // XOR with magic cookie
                            mappedPort ^= (short) (0x2112A442 >> 16);
                            ip[0] ^= (byte) (0x2112A442 >> 24);
                            ip[1] ^= (byte) (0x2112A442 >> 16);
                            ip[2] ^= (byte) (0x2112A442 >> 8);
                            ip[3] ^= (byte) (0x2112A442);
                        }
                        return new int[]{ip[0], ip[1], ip[2], ip[3], mappedPort & 0xFFFF};
                    }
                }
                resp.position(attrStart + ((attrLen + 3) & ~3)); // Align to 4 bytes
            }
        } catch (Exception e) {
            Log.w("YapOn", "STUN probe " + host + " failed: " + e.getMessage());
        }
        return null;
    }
}
