package com.ferra.directchat;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
/** Minimal bounded Tor ControlPort client. SAFECOOKIE authenticates the local daemon before use. */
final class TorControl implements Closeable {
    private final Socket socket;private final InputStream in;private final OutputStream out;
    private final Set<String> uploaded=new LinkedHashSet<>();
    TorControl(int port)throws IOException{
        if(port<1||port>65535)throw new IOException();socket=new Socket(Proxy.NO_PROXY);socket.connect(new InetSocketAddress(SocksOnion.LOOPBACK,port),3000);socket.setSoTimeout(5000);in=socket.getInputStream();out=socket.getOutputStream();
    }
    synchronized Map<String,String> command(String cmd)throws IOException{
        if(cmd.length()>1500||cmd.indexOf('\r')>=0||cmd.indexOf('\n')>=0)throw new IOException("Control command");
        out.write((cmd+"\r\n").getBytes(StandardCharsets.US_ASCII));out.flush();Map<String,String> result=new LinkedHashMap<>();
        for(int count=0;count<256;count++){
            String line=line();if(line.startsWith("650 ")){event(line);continue;}if(line.length()<4||!line.startsWith("250"))throw new IOException("Comando Tor rifiutato");
            char sep=line.charAt(3);if(sep!='-'&&sep!=' ')throw new IOException("Risposta ControlPort");
            String item=line.substring(4);int pos=item.indexOf('=');if(pos>0)result.put(item.substring(0,pos),item.substring(pos+1));else if(!item.equals("OK"))result.put("response",item);
            if(sep==' ')return result;
        }throw new IOException("Risposta Tor troppo lunga");
    }
    private void event(String line){
        String[] parts=line.split(" ",6);
        if(parts.length<5||!parts[1].equals("HS_DESC")||!parts[2].equals("UPLOADED"))return;
        try{
            String id=OnionId.validate(parts[3]);
            if(uploaded.size()>=16)uploaded.clear();uploaded.add(id);
        }catch(Exception ignored){}
    }
    synchronized boolean published(String onion){return uploaded.contains(onion);}
    void watchPublication()throws IOException{command("SETEVENTS HS_DESC");}
    private String line()throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();for(int i=0;i<8192;i++){int c=in.read();if(c<0)throw new EOFException();if(c=='\n'){String s=new String(b.toByteArray(),StandardCharsets.US_ASCII);return s.endsWith("\r")?s.substring(0,s.length()-1):s;}b.write(c);}throw new IOException("Riga ControlPort troppo lunga");}
    static byte[] hash(String role,byte[] cookie,byte[] client,byte[] server)throws Exception{
        if(cookie.length!=32||client.length!=32||server.length!=32)throw new GeneralSecurityException();Mac m=Mac.getInstance("HmacSHA256");m.init(new SecretKeySpec(SignalCrypto.bytes("Tor safe cookie authentication "+role+" hash"),"HmacSHA256"));m.update(cookie);m.update(client);return m.doFinal(server);
    }
    void authenticate(byte[] cookie)throws Exception{
        byte[] client=SignalCrypto.random(32);Map<String,String> r=command("AUTHCHALLENGE SAFECOOKIE "+SignalCrypto.hex(client));String challenge=r.get("AUTHCHALLENGE SERVERHASH");
        if(challenge==null)throw new GeneralSecurityException("SAFECOOKIE");String[] p=challenge.split(" ");if(p.length!=2||!p[1].startsWith("SERVERNONCE="))throw new GeneralSecurityException("SAFECOOKIE");
        byte[] server=SignalCrypto.unhex(p[1].substring(12).toLowerCase(Locale.ROOT),32),claimed=SignalCrypto.unhex(p[0].toLowerCase(Locale.ROOT),32);
        if(!MessageDigest.isEqual(claimed,hash("server-to-controller",cookie,client,server)))throw new GeneralSecurityException("Daemon Tor non autenticato");
        command("AUTHENTICATE "+SignalCrypto.hex(hash("controller-to-server",cookie,client,server)));command("TAKEOWNERSHIP");
    }
    static int parsePort(String address)throws IOException{
        if(address==null)throw new IOException("Porta Tor non disponibile");String a=address.trim();if(a.startsWith("\"")&&a.endsWith("\""))a=a.substring(1,a.length()-1);
        if(!a.matches("127\\.0\\.0\\.1:[0-9]{1,5}"))throw new IOException("Tor deve ascoltare solo su loopback");int p=Integer.parseInt(a.substring(a.lastIndexOf(':')+1));if(p<1||p>65535)throw new IOException();return p;
    }
    static boolean hasSocksPair(String listeners,int a,int b){
        if(a==b||listeners==null)return false;
        try{String[] values=listeners.trim().split(" +");return values.length==2&&((parsePort(values[0])==a&&parsePort(values[1])==b)||(parsePort(values[0])==b&&parsePort(values[1])==a));}catch(Exception e){return false;}
    }
    int socks()throws IOException{return parsePort(command("GETINFO net/listeners/socks").get("net/listeners/socks"));}
    boolean bootstrapped()throws IOException{String s=command("GETINFO status/bootstrap-phase").get("status/bootstrap-phase");return s!=null&&s.matches(".*\\bPROGRESS=100\\b.*");}
    boolean circuitEstablished()throws IOException{return "1".equals(command("GETINFO status/circuit-established").get("status/circuit-established"));}
    Map<String,String> onion(String key,int target)throws Exception{
        if(!"NEW:ED25519-V3".equals(key)&&!key.matches("ED25519-V3:[A-Za-z0-9+/]{85,88}={0,2}"))throw new GeneralSecurityException("Chiave Onion non valida");
        if(target<1||target>65535)throw new IllegalArgumentException();return command("ADD_ONION "+key+" MaxStreams=4 Port="+TorHandshake.VIRTUAL_PORT+",127.0.0.1:"+target);
    }
    @Override public void close(){try{socket.close();}catch(Exception ignored){}}
}
