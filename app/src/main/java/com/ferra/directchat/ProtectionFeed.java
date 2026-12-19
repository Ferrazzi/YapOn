package com.ferra.directchat;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.net.ssl.*;

/** Only fixed SI-CERT update resources are fetched; SOCKS uses remote DNS and HTTPS verifies the hostname. */
final class ProtectionFeed {
    static final String HOST="www.cert.si",HASH_PATH="/misp/sha256/list.txt",DOMAIN_PATH="/misp/rpz/last.txt";
    static byte[] fetch(int port,String path)throws Exception{
        if(!path.equals(HASH_PATH)&&!path.equals(DOMAIN_PATH)||port<1||port>65535)throw new IOException();
        long deadline=System.nanoTime()+120_000_000_000L;
        try(Socket raw=new Socket(Proxy.NO_PROXY)){
            raw.connect(new InetSocketAddress(SocksOnion.LOOPBACK,port),12000);raw.setSoTimeout(25000);
            DataInputStream in=new DataInputStream(raw.getInputStream());DataOutputStream out=new DataOutputStream(raw.getOutputStream());
            out.write(new byte[]{5,1,0});out.flush();if(in.readUnsignedByte()!=5||in.readUnsignedByte()!=0)throw new IOException("SOCKS");
            byte[] host=HOST.getBytes(StandardCharsets.US_ASCII);out.write(new byte[]{5,1,0,3,(byte)host.length});out.write(host);out.writeShort(443);out.flush();
            if(in.readUnsignedByte()!=5||in.readUnsignedByte()!=0||in.readUnsignedByte()!=0)throw new IOException("Tor exit");
            int type=in.readUnsignedByte(),n=type==1?4:type==4?16:type==3?in.readUnsignedByte():-1;
            if(n<1||n>255)throw new IOException();byte[] bound=new byte[n+2];in.readFully(bound);
            SSLSocketFactory factory=(SSLSocketFactory)SSLSocketFactory.getDefault();
            try(SSLSocket tls=(SSLSocket)factory.createSocket(raw,HOST,443,true)){
                SSLParameters params=tls.getSSLParameters();params.setEndpointIdentificationAlgorithm("HTTPS");tls.setSSLParameters(params);tls.setSoTimeout(25000);tls.startHandshake();
                OutputStream request=tls.getOutputStream();request.write(("GET "+path+" HTTP/1.1\r\nHost: "+HOST+"\r\nAccept: text/plain\r\nAccept-Encoding: identity\r\nConnection: close\r\nUser-Agent: Veylo-Protection/1\r\n\r\n").getBytes(StandardCharsets.US_ASCII));request.flush();
                return body(new BufferedInputStream(tls.getInputStream()),deadline);
            }
        }
    }
    private static String line(InputStream in,long deadline)throws IOException{
        ByteArrayOutputStream b=new ByteArrayOutputStream();while(b.size()<4096){
            if(System.nanoTime()>deadline)throw new IOException("Timeout");
            int c=in.read();if(c<0)throw new EOFException();if(c=='\n'){String x=new String(b.toByteArray(),StandardCharsets.US_ASCII);if(!x.endsWith("\r"))throw new IOException();return x.substring(0,x.length()-1);}b.write(c);
        }throw new IOException("Header limit");
    }
    static byte[] body(InputStream in,long deadline)throws IOException{
        String status=line(in,deadline);if(!status.matches("HTTP/1\\.[01] 200(?: .*)?"))throw new IOException("Feed status");
        long length=-1;boolean chunked=false;int count=0;
        while(true){String l=line(in,deadline);if(l.isEmpty())break;if(++count>50)throw new IOException();
            int colon=l.indexOf(':');if(colon<1)throw new IOException();String key=l.substring(0,colon).trim().toLowerCase(Locale.ROOT),value=l.substring(colon+1).trim();
            if(key.equals("content-length")){if(length!=-1||!value.matches("[0-9]{1,9}"))throw new IOException();length=Long.parseLong(value);}
            if(key.equals("transfer-encoding")){if(chunked||!"chunked".equalsIgnoreCase(value))throw new IOException();chunked=true;}
            if(key.equals("content-encoding")&&!"identity".equalsIgnoreCase(value))throw new IOException();
        }
        if(length>ProtectionRules.MAX_FEED||chunked&&length!=-1)throw new IOException();
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        if(chunked){while(true){String size=line(in,deadline);if(!size.matches("[0-9a-fA-F]{1,8}"))throw new IOException();long n=Long.parseLong(size,16);if(n==0){for(int i=0;i<50;i++)if(line(in,deadline).isEmpty())return data.toByteArray();throw new IOException();}
            copy(in,data,n,deadline);if(!line(in,deadline).isEmpty())throw new IOException();}}
        if(length>=0){copy(in,data,length,deadline);return data.toByteArray();}
        byte[] b=new byte[8192];int n;while((n=in.read(b))>=0){if(System.nanoTime()>deadline||data.size()+n>ProtectionRules.MAX_FEED)throw new IOException();data.write(b,0,n);}return data.toByteArray();
    }
    private static void copy(InputStream in,ByteArrayOutputStream out,long n,long deadline)throws IOException{
        if(n<0||n+out.size()>ProtectionRules.MAX_FEED)throw new IOException("Feed limit");
        byte[] b=new byte[8192];while(n>0){if(System.nanoTime()>deadline)throw new IOException("Timeout");int k=in.read(b,0,(int)Math.min(n,b.length));if(k<0)throw new EOFException();out.write(b,0,k);n-=k;}
    }
}
