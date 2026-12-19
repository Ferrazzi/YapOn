package com.ferra.directchat;
import java.io.*;
import java.nio.file.*;
import java.util.*;
/** Optional actual Linux Tor daemon with ReachableAddresses reject *:*: no relay connections; tests local control and identity persistence. */
public final class TorDaemonHostTest {
    public static void main(String[] args)throws Exception{
        if(args.length!=1)throw new IllegalArgumentException("Usage: TorDaemonHostTest /path/to/tor");Path dir=Files.createTempDirectory("dc6-tor-host-");Process process=null;
        try{
            Path data=dir.resolve("data"),port=dir.resolve("control.port"),cookie=dir.resolve("control.cookie"),config=dir.resolve("torrc");Files.createDirectories(data);
            Files.writeString(config,"DataDirectory "+data+"\nSocksPort auto OnionTrafficOnly IsolateDestAddr ExtendedErrors\nSocksTimeout 120\nSocksPolicy accept 127.0.0.1\nSocksPolicy reject *\nSafeSocks 1\nControlPort auto\nControlPortWriteToFile "+port+"\nCookieAuthentication 1\nCookieAuthFile "+cookie+"\nClientOnly 1\nAvoidDiskWrites 1\nSafeLogging 1\nLog notice stdout\nReachableAddresses reject *:*\n__OwningControllerProcess "+ProcessHandle.current().pid()+"\n");
            process=new ProcessBuilder(args[0],"-f",config.toString()).redirectErrorStream(true).redirectOutput(dir.resolve("tor.log").toFile()).start();long until=System.currentTimeMillis()+10000;
            while(process.isAlive()&&System.currentTimeMillis()<until&&(!Files.isRegularFile(port)||!Files.isRegularFile(cookie)))Thread.sleep(100);
            if(!process.isAlive()||!Files.isRegularFile(port)||!Files.isRegularFile(cookie)){System.out.println(Files.readString(dir.resolve("tor.log")));throw new AssertionError("Tor failed to start");}
            String text=Files.readString(port).trim();try(TorControl ctl=new TorControl(TorControl.parsePort(text.substring(5)))){
                ctl.authenticate(Files.readAllBytes(cookie));System.out.println("PASS real Tor SAFECOOKIE authentication and TAKEOWNERSHIP");
                ctl.watchPublication();System.out.println("PASS real Tor accepts publication event subscription");
                int socks=ctl.socks();if(socks<1)throw new AssertionError();System.out.println("PASS real Tor accepts OnionTrafficOnly SOCKS and returns loopback port");
                int update;try(java.net.ServerSocket reserve=new java.net.ServerSocket()){reserve.bind(new java.net.InetSocketAddress(SocksOnion.LOOPBACK,0));update=reserve.getLocalPort();}
                String original="SocksPort=\"127.0.0.1:"+socks+" OnionTrafficOnly IsolateDestAddr ExtendedErrors\"";
                ctl.command("SETCONF "+original+" SocksPort=\"127.0.0.1:"+update+" NoOnionTraffic IsolateDestAddr IsolateDestPort\"");
                if(!TorControl.hasSocksPair(ctl.command("GETINFO net/listeners/socks").get("net/listeners/socks"),socks,update))throw new AssertionError("SOCKS split");System.out.println("PASS real Tor temporary isolated update SOCKS");
                ctl.command("SETCONF "+original);if(ctl.socks()!=socks)throw new AssertionError("SOCKS restore");System.out.println("PASS real Tor restores only onion SOCKS");
                Map<String,String> r=ctl.onion("NEW:ED25519-V3",30303);String id=OnionId.validate(r.get("ServiceID")),key=r.get("PrivateKey");if(key==null)throw new AssertionError();System.out.println("PASS real Tor ADD_ONION creates valid v3 service and private key");
                ctl.command("DEL_ONION "+id);Map<String,String> restored=ctl.onion(key,30303);if(!id.equals(restored.get("ServiceID")))throw new AssertionError();System.out.println("PASS Tor onion identity restored from same key");
                if(ctl.published(id))throw new AssertionError("Blocked network reports publication");System.out.println("PASS blocked network cannot confirm Onion publication");
                if(ctl.bootstrapped()||ctl.circuitEstablished())throw new AssertionError();System.out.println("PASS blocked network cannot report bootstrapped");
            }
        }finally{if(process!=null){process.destroy();process.waitFor(4,java.util.concurrent.TimeUnit.SECONDS);if(process.isAlive())process.destroyForcibly();}try(java.util.stream.Stream<Path> paths=Files.walk(dir)){paths.sorted(Comparator.reverseOrder()).forEach(p->{try{Files.delete(p);}catch(IOException ignored){}});}}
    }
}
