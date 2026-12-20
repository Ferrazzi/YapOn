package com.ferra.directchat;
import android.util.Log;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.regex.*;

final class UPnPHelper {
    interface Result { void onResult(String externalIp, int externalPort); }

    private String controlUrl;
    private String serviceType;
    private int mappedPort;

    void mapPortAsync(int internalPort, Result callback) {
        new Thread(() -> {
            try {
                String location = discover();
                if (location == null) { Log.i("YapOn","UPnP: no gateway found"); callback.onResult(null, 0); return; }
                Log.i("YapOn","UPnP: gateway at " + location);
                parseControlUrl(location);
                if (controlUrl == null) { Log.i("YapOn","UPnP: no control URL"); callback.onResult(null, 0); return; }
                Log.i("YapOn","UPnP: control URL = " + controlUrl);
                String localIp = getLocalIp();
                if (localIp == null) { callback.onResult(null, 0); return; }
                String extIp = getExternalIp();
                if (extIp == null) { Log.i("YapOn","UPnP: can't get external IP"); callback.onResult(null, 0); return; }
                Log.i("YapOn","UPnP: external IP = " + extIp);
                int extPort = internalPort;
                boolean ok = addPortMapping(extPort, "UDP", localIp, internalPort, "YapOn Call");
                if (!ok) {
                    extPort = internalPort + 1000;
                    ok = addPortMapping(extPort, "UDP", localIp, internalPort, "YapOn Call");
                }
                if (ok) {
                    mappedPort = extPort;
                    Log.i("YapOn","UPnP: mapped " + extIp + ":" + extPort + " -> " + localIp + ":" + internalPort);
                    callback.onResult(extIp, extPort);
                } else {
                    Log.i("YapOn","UPnP: port mapping failed");
                    callback.onResult(null, 0);
                }
            } catch (Exception e) {
                Log.e("YapOn","UPnP error", e);
                callback.onResult(null, 0);
            }
        }, "upnp-map").start();
    }

    void removeMapping() {
        if (controlUrl == null || mappedPort == 0) return;
        new Thread(() -> {
            try { deletePortMapping(mappedPort, "UDP"); } catch (Exception ignored) {}
        }, "upnp-unmap").start();
    }

    private String discover() throws Exception {
        String search = "M-SEARCH * HTTP/1.1\r\n" +
                "HOST: 239.255.255.250:1900\r\n" +
                "MAN: \"ssdp:discover\"\r\n" +
                "MX: 3\r\n" +
                "ST: urn:schemas-upnp-org:device:InternetGatewayDevice:1\r\n\r\n";
        DatagramSocket sock = new DatagramSocket();
        sock.setSoTimeout(3000);
        byte[] req = search.getBytes(StandardCharsets.UTF_8);
        sock.send(new DatagramPacket(req, req.length, InetAddress.getByName("239.255.255.250"), 1900));
        byte[] buf = new byte[2048];
        try {
            while (true) {
                DatagramPacket pkt = new DatagramPacket(buf, buf.length);
                sock.receive(pkt);
                String resp = new String(pkt.getData(), 0, pkt.getLength(), StandardCharsets.UTF_8);
                Matcher m = Pattern.compile("(?i)LOCATION:\\s*(\\S+)").matcher(resp);
                if (m.find()) { sock.close(); return m.group(1); }
            }
        } catch (SocketTimeoutException e) {
            sock.close();
            return null;
        }
    }

    private void parseControlUrl(String location) throws Exception {
        URL url = new URL(location);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(5000); conn.setReadTimeout(5000);
        String xml = readAll(conn.getInputStream());
        conn.disconnect();
        String base = url.getProtocol() + "://" + url.getHost() + ":" + url.getPort();
        String[] services = {"WANIPConnection", "WANPPPConnection"};
        for (String svc : services) {
            Pattern p = Pattern.compile("(?s)<serviceType>(urn:schemas-upnp-org:service:" + svc + ":\\d+)</serviceType>.*?<controlURL>([^<]+)</controlURL>");
            Matcher m = p.matcher(xml);
            if (m.find()) {
                serviceType = m.group(1);
                String ctrl = m.group(2);
                controlUrl = ctrl.startsWith("http") ? ctrl : base + (ctrl.startsWith("/") ? "" : "/") + ctrl;
                return;
            }
        }
    }

    private String getExternalIp() throws Exception {
        String soap = "<?xml version=\"1.0\"?>" +
                "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">" +
                "<s:Body><u:GetExternalIPAddress xmlns:u=\"" + serviceType + "\"/></s:Body></s:Envelope>";
        String resp = soapRequest("GetExternalIPAddress", soap);
        Matcher m = Pattern.compile("<NewExternalIPAddress>([^<]+)</NewExternalIPAddress>").matcher(resp);
        return m.find() ? m.group(1) : null;
    }

    private boolean addPortMapping(int extPort, String proto, String intIp, int intPort, String desc) throws Exception {
        String soap = "<?xml version=\"1.0\"?>" +
                "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">" +
                "<s:Body><u:AddPortMapping xmlns:u=\"" + serviceType + "\">" +
                "<NewRemoteHost></NewRemoteHost>" +
                "<NewExternalPort>" + extPort + "</NewExternalPort>" +
                "<NewProtocol>" + proto + "</NewProtocol>" +
                "<NewInternalPort>" + intPort + "</NewInternalPort>" +
                "<NewInternalClient>" + intIp + "</NewInternalClient>" +
                "<NewEnabled>1</NewEnabled>" +
                "<NewPortMappingDescription>" + desc + "</NewPortMappingDescription>" +
                "<NewLeaseDuration>3600</NewLeaseDuration>" +
                "</u:AddPortMapping></s:Body></s:Envelope>";
        try {
            soapRequest("AddPortMapping", soap);
            return true;
        } catch (Exception e) {
            Log.w("YapOn","UPnP AddPortMapping failed: " + e.getMessage());
            return false;
        }
    }

    private void deletePortMapping(int extPort, String proto) throws Exception {
        String soap = "<?xml version=\"1.0\"?>" +
                "<s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" s:encodingStyle=\"http://schemas.xmlsoap.org/soap/encoding/\">" +
                "<s:Body><u:DeletePortMapping xmlns:u=\"" + serviceType + "\">" +
                "<NewRemoteHost></NewRemoteHost>" +
                "<NewExternalPort>" + extPort + "</NewExternalPort>" +
                "<NewProtocol>" + proto + "</NewProtocol>" +
                "</u:DeletePortMapping></s:Body></s:Envelope>";
        soapRequest("DeletePortMapping", soap);
    }

    private String soapRequest(String action, String body) throws Exception {
        URL url = new URL(controlUrl);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setConnectTimeout(5000); conn.setReadTimeout(5000);
        conn.setRequestProperty("Content-Type", "text/xml; charset=\"utf-8\"");
        conn.setRequestProperty("SOAPAction", "\"" + serviceType + "#" + action + "\"");
        byte[] data = body.getBytes(StandardCharsets.UTF_8);
        conn.setRequestProperty("Content-Length", String.valueOf(data.length));
        conn.getOutputStream().write(data);
        int code = conn.getResponseCode();
        String resp = readAll(code >= 400 ? conn.getErrorStream() : conn.getInputStream());
        conn.disconnect();
        if (code >= 400) throw new IOException("SOAP " + action + " HTTP " + code + ": " + resp);
        return resp;
    }

    private static String getLocalIp() {
        try {
            for (java.util.Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces(); en.hasMoreElements(); ) {
                NetworkInterface ni = en.nextElement();
                if (ni.isLoopback() || !ni.isUp()) continue;
                for (java.util.Enumeration<InetAddress> addrs = ni.getInetAddresses(); addrs.hasMoreElements(); ) {
                    InetAddress addr = addrs.nextElement();
                    if (!addr.isLoopbackAddress() && addr instanceof Inet4Address) return addr.getHostAddress();
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static String readAll(InputStream in) throws IOException {
        if (in == null) return "";
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096]; int n;
        while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
        in.close();
        return bos.toString("UTF-8");
    }
}
