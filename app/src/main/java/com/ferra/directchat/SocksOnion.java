package com.ferra.directchat;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
/** A deliberately narrow transport API: only loopback SOCKS, only valid Tor v3 addresses. */
final class SocksOnion {
    static final InetAddress LOOPBACK;
    static {try{LOOPBACK=InetAddress.getByAddress(new byte[]{127,0,0,1});}catch(Exception e){throw new AssertionError(e);}}
    static Socket connect(int socks,String onion,int timeout)throws IOException{
        Socket socket=new Socket(Proxy.NO_PROXY);
        try{return connect(socket,socks,onion,timeout);}catch(IOException|RuntimeException e){try{socket.close();}catch(Exception ignored){}throw e;}
    }
    /** Transport owns this socket from before negotiation, so stopping/retrying closes it immediately. */
    static Socket connect(Socket socket,int socks,String onion,int timeout)throws IOException{
        String host=OnionId.host(onion);if(socks<1||socks>65535)throw new IOException("SOCKS non pronto");
        socket.connect(new InetSocketAddress(LOOPBACK,socks),Math.min(timeout,5000));
        socket.setSoTimeout(timeout);socket.setTcpNoDelay(true);
        negotiate(socket.getInputStream(),socket.getOutputStream(),host,TorHandshake.VIRTUAL_PORT);return socket;
    }
    static void negotiate(InputStream raw,OutputStream rawOut,String host,int port)throws IOException{
        if(!host.endsWith(".onion")||port!=TorHandshake.VIRTUAL_PORT)throw new IOException("Solo Onion Service");
        OnionId.validate(host.substring(0,host.length()-6));
        DataInputStream in=new DataInputStream(raw);DataOutputStream out=new DataOutputStream(rawOut);
        // No resolution by Android: send the literal onion hostname as SOCKS5 ATYP=DOMAIN.
        out.write(new byte[]{5,1,0});out.flush();if(in.readUnsignedByte()!=5||in.readUnsignedByte()!=0)throw new IOException("SOCKS handshake");
        byte[] name=host.getBytes(StandardCharsets.US_ASCII);out.write(new byte[]{5,1,0,3,(byte)name.length});out.write(name);out.writeShort(port);out.flush();
        if(in.readUnsignedByte()!=5)throw new IOException("SOCKS version");int code=in.readUnsignedByte();if(in.readUnsignedByte()!=0)throw new IOException("SOCKS reserved");if(code!=0)throw new DialStatus.Reply(code);
        int type=in.readUnsignedByte(),n=type==1?4:type==4?16:type==3?in.readUnsignedByte():-1;if(n<0||n>255)throw new IOException("SOCKS risposta");byte[] bound=new byte[n+2];in.readFully(bound);
    }
}
