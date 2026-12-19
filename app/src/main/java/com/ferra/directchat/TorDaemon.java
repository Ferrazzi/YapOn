package com.ferra.directchat;
import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
/** Executes the Guardian Project Tor daemon from the read-only, extracted native library directory.
 * No external Orbot, no clearnet proxy, no hidden-service private key file. */
final class TorDaemon {
    interface Events{void status(String s);void ready(String onion,int socks);void unavailable(String s);default void publication(boolean published){}}
    private final Context context;private final Vault vault;private final Events events;
    private volatile int onionSocks;private volatile boolean stopped;private volatile Process process;private volatile TorControl control;
    TorDaemon(Context c,Vault v,Events events){context=c.getApplicationContext();vault=v;this.events=events;}
    void stop(){stopped=true;TorControl ctl=control;if(ctl!=null)ctl.close();Process p=process;if(p!=null)p.destroy();}
    void run(int localPort){
        Process owned=null;TorControl ctl=null;byte[] cookie=null;boolean notified=false;
        try{
            if(stopped)return;File dir=new File(context.getNoBackupFilesDir(),"dc6-tor");if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException();
            File data=new File(dir,"data");if(!data.isDirectory()&&!data.mkdirs())throw new IOException();data.setReadable(false,false);data.setWritable(false,false);data.setExecutable(false,false);data.setReadable(true,true);data.setWritable(true,true);data.setExecutable(true,true);File cfg=new File(dir,"torrc"),portFile=new File(dir,"control.port"),cookieFile=new File(dir,"control.cookie");portFile.delete();cookieFile.delete();
            File exe=new File(context.getApplicationInfo().nativeLibraryDir,"libtor.so");if(!exe.isFile()||!exe.canExecute())throw new IOException("Motore Tor non eseguibile");
            String conf="DataDirectory "+quote(data)+"\nSocksPort auto OnionTrafficOnly IsolateDestAddr ExtendedErrors\nSocksTimeout 120\nSocksPolicy accept 127.0.0.1\nSocksPolicy reject *\nSafeSocks 1\nControlPort auto\nControlPortWriteToFile "+quote(portFile)+"\nCookieAuthentication 1\nCookieAuthFile "+quote(cookieFile)+"\nClientOnly 1\nAvoidDiskWrites 1\nSafeLogging 1\nLog notice stdout\n__OwningControllerProcess "+android.os.Process.myPid()+"\n";
            try(FileOutputStream file=new FileOutputStream(cfg)){file.write(conf.getBytes(StandardCharsets.UTF_8));}
            events.status("Avvio rete Tor…");owned=new ProcessBuilder(exe.getAbsolutePath(),"-f",cfg.getAbsolutePath()).redirectErrorStream(true).start();process=owned;Process p=owned;
            if(stopped){p.destroy();return;}
            Thread drain=new Thread(()->{try(InputStream in=p.getInputStream()){byte[] b=new byte[4096];while(in.read(b)!=-1){/* never persist Tor logs */}}catch(Exception ignored){}},"DC6-Tor-log");drain.setDaemon(true);drain.start();
            long until=System.currentTimeMillis()+25000;
            while(!stopped&&p.isAlive()&&System.currentTimeMillis()<until&&(!portFile.isFile()||cookieFile.length()!=32))Thread.sleep(150);
            if(stopped)return;if(!p.isAlive()||!portFile.isFile()||cookieFile.length()!=32)throw new IOException("ControlPort Tor non disponibile");
            String portText=new String(Files.readAllBytes(portFile.toPath()),StandardCharsets.US_ASCII).trim();if(!portText.startsWith("PORT=")||portText.length()>90)throw new IOException();
            cookie=Files.readAllBytes(cookieFile.toPath());ctl=new TorControl(TorControl.parsePort(portText.substring(5)));control=ctl;ctl.authenticate(cookie);Arrays.fill(cookie,(byte)0);cookie=null;
            int socks=ctl.socks();onionSocks=socks;ctl.watchPublication();byte[] saved=vault.get("tor6_onion_identity");String key="NEW:ED25519-V3",known="";
            if(saved!=null){String dataKey=new String(saved,StandardCharsets.US_ASCII);int sep=dataKey.indexOf(' ');if(sep<0)throw new SecurityException("Identità Tor incompleta");known=OnionId.validate(dataKey.substring(0,sep));key=dataKey.substring(sep+1);Arrays.fill(saved,(byte)0);}
            Map<String,String> result=ctl.onion(key,localPort);String onion=OnionId.validate(result.get("ServiceID"));
            if(known.isEmpty()){String privateKey=result.get("PrivateKey");if(privateKey==null||!privateKey.startsWith("ED25519-V3:"))throw new SecurityException();vault.put("tor6_onion_identity",SignalCrypto.bytes(onion+" "+privateKey));}
            else if(!onion.equals(known))throw new SecurityException("Identità Onion cambiata");
            events.status("Collegamento alla rete Tor…");boolean published=false;events.publication(false);
            while(!stopped&&p.isAlive()){
                boolean ready=ctl.bootstrapped()&&ctl.circuitEstablished();if(ready&&!notified){notified=true;events.ready(onion,socks);events.publication(ctl.published(onion));}else if(!ready&&notified){notified=false;events.unavailable("Tor si sta riconnettendo…");}
                boolean uploaded=ctl.published(onion);if(uploaded!=published){published=uploaded;events.publication(uploaded);}
                Thread.sleep(2500);
            }
            if(!stopped)events.unavailable("Tor arrestato · comunicazioni bloccate");
        }catch(Exception|LinkageError e){if(!stopped)events.unavailable("Tor non disponibile · nessun ripiego ("+e.getClass().getSimpleName()+")");}
        finally{if(cookie!=null)Arrays.fill(cookie,(byte)0);if(ctl!=null)ctl.close();control=null;if(owned!=null){owned.destroy();try{if(!owned.waitFor(3,java.util.concurrent.TimeUnit.SECONDS))owned.destroyForcibly();}catch(Exception ignored){owned.destroyForcibly();}}process=null;}
    }
    /** Temporary second SOCKS listener, never used for messaging. Fail closed if Tor is unavailable. */
    synchronized byte[][] protectionFeeds(java.util.function.BooleanSupplier enabled)throws Exception{
        TorControl ctl=control;int primary=onionSocks;if(stopped||!enabled.getAsBoolean()||ctl==null||primary<1)throw new IOException("Tor not ready");
        int port;try(java.net.ServerSocket reserve=new java.net.ServerSocket()){reserve.bind(new java.net.InetSocketAddress(SocksOnion.LOOPBACK,0));port=reserve.getLocalPort();}
        String original="SocksPort=\"127.0.0.1:"+primary+" OnionTrafficOnly IsolateDestAddr ExtendedErrors\"";
        try{
            ctl.command("SETCONF "+original+" SocksPort=\"127.0.0.1:"+port+" NoOnionTraffic IsolateDestAddr IsolateDestPort\"");
            if(stopped||!enabled.getAsBoolean())throw new IOException();
            String listeners=ctl.command("GETINFO net/listeners/socks").get("net/listeners/socks");
            if(!TorControl.hasSocksPair(listeners,primary,port))throw new IOException("Tor unsafe listener configuration");
            byte[] hashes=ProtectionFeed.fetch(port,ProtectionFeed.HASH_PATH);
            if(stopped||!enabled.getAsBoolean())throw new IOException();byte[] domains=ProtectionFeed.fetch(port,ProtectionFeed.DOMAIN_PATH);
            return new byte[][]{hashes,domains};
        }finally{
            try{ctl.command("SETCONF "+original);if(ctl.socks()!=primary)throw new IOException();}catch(Exception e){if(!stopped)events.unavailable("Tor non disponibile · ripristino proxy non riuscito");stop();}
        }
    }
    private static String quote(File f)throws IOException{return "\""+f.getCanonicalPath().replace("\\","\\\\").replace("\"","\\\"")+"\"";}
}
