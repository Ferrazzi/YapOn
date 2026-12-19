package com.ferra.directchat;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import java.nio.charset.StandardCharsets;

public final class ConnectionDiagnosticsTest {
    static int checks;
    static void pass(boolean b,String description){if(!b)throw new AssertionError(description);checks++;System.out.println("PASS "+description);}
    public static void main(String[] args)throws Exception{
        String onion=OnionId.fromPublic(SignalCrypto.random(32));
        // A simulated loopback Tor proxy returns the documented extended onion error.
        try(ServerSocket server=new ServerSocket(0,1,SocksOnion.LOOPBACK)){
            FutureTask<Void> proxy=new FutureTask<>(()->{
                try(Socket s=server.accept()){
                    DataInputStream in=new DataInputStream(s.getInputStream());OutputStream out=s.getOutputStream();
                    byte[] greeting=new byte[3];in.readFully(greeting);out.write(new byte[]{5,0});out.flush();
                    byte[] header=new byte[5];in.readFully(header);byte[] dest=new byte[(header[4]&255)+2];in.readFully(dest);
                    out.write(new byte[]{5,(byte)0xF0,0,1,0,0,0,0,0,0});out.flush();
                }return null;
            });new Thread(proxy).start();
            try{SocksOnion.connect(server.getLocalPort(),onion,3000);throw new AssertionError("SOCKS error accepted");}
            catch(DialStatus.Reply e){pass(e.code==0xF0&&DialStatus.failure(DialStatus.Phase.ROUTE,e).contains("F0"),"extended SOCKS failure preserved and classified");}
            proxy.get(3,TimeUnit.SECONDS);
        }
        pass(DialStatus.failure(DialStatus.Phase.ROUTE,new DialStatus.Reply(0xF3)).contains("F3"),"rendezvous failure distinguished");
        pass(DialStatus.failure(DialStatus.Phase.AUTH,new SocketTimeoutException("ignored")).contains("verifica"),"authentication timeout distinguished");
        pass(DialStatus.failure(DialStatus.Phase.AUTH,new SecurityException("secret-address")).contains("identità")&&!DialStatus.failure(DialStatus.Phase.AUTH,new SecurityException("secret-address")).contains("secret-address"),"authentication failure is sanitized");
        pass(DialStatus.retryDelay(1,true)==10000&&DialStatus.retryDelay(4,true)==80000&&DialStatus.retryDelay(100,false)==120000,"bounded backoff after unsuccessful attempts");
        pass(DialStatus.SOCKS_TIMEOUT>120000&&DialStatus.DEADLINE>DialStatus.SOCKS_TIMEOUT+DialStatus.AUTH_TIMEOUT,"Tor receives time to complete bounded SOCKS and handshake");
        // Verify closing the already-owned socket cancels an ongoing SOCKS negotiation.
        try(ServerSocket server=new ServerSocket(0,1,SocksOnion.LOOPBACK);Socket socket=new Socket(Proxy.NO_PROXY)){
            CountDownLatch started=new CountDownLatch(1);
            FutureTask<Void> proxy=new FutureTask<>(()->{try(Socket s=server.accept()){byte[] greeting=new byte[3];new DataInputStream(s.getInputStream()).readFully(greeting);started.countDown();s.getInputStream().read();}return null;});
            new Thread(proxy).start();
            FutureTask<Boolean> client=new FutureTask<>(()->{try{SocksOnion.connect(socket,server.getLocalPort(),onion,125000);return false;}catch(IOException expected){return true;}});
            new Thread(client).start();
            pass(started.await(3,TimeUnit.SECONDS),"pending SOCKS dial reaches proxy");socket.close();
            pass(client.get(2,TimeUnit.SECONDS),"cancellation interrupts pending SOCKS immediately");
            proxy.get(3,TimeUnit.SECONDS);
        }
        // TorControl parses publication events interleaved with command replies.
        try(ServerSocket server=new ServerSocket(0,1,SocksOnion.LOOPBACK)){
            String other=OnionId.fromPublic(SignalCrypto.random(32));
            FutureTask<Void> controller=new FutureTask<>(()->{
                try(Socket socket=server.accept();BufferedReader reader=new BufferedReader(new InputStreamReader(socket.getInputStream(),StandardCharsets.US_ASCII))){
                    OutputStream out=socket.getOutputStream();if(!"SETEVENTS HS_DESC".equals(reader.readLine()))throw new AssertionError("missing subscription");
                    out.write(("250 OK\r\n").getBytes(StandardCharsets.US_ASCII));out.flush();
                    if(!reader.readLine().startsWith("GETINFO "))throw new AssertionError();
                    out.write(("650 HS_DESC UPLOAD "+other+" NO_AUTH UNKNOWN\r\n650 HS_DESC UPLOADED "+onion+" NO_AUTH UNKNOWN\r\n250-status/circuit-established=1\r\n250 OK\r\n").getBytes(StandardCharsets.US_ASCII));out.flush();
                }return null;
            });new Thread(controller).start();
            try(TorControl ctl=new TorControl(server.getLocalPort())){
                ctl.watchPublication();
                pass(!ctl.published(onion),"unconfirmed publication not treated as published");
                pass(ctl.circuitEstablished(),"interleaved event does not break command reply");
                pass(ctl.published(onion)&&!ctl.published(other),"only UPLOADED confirms the matching service publication");
            }
            controller.get(3,TimeUnit.SECONDS);
        }
        System.out.println("CONNECTION DIAGNOSTICS ASSERTIONS: "+checks);
    }
}
