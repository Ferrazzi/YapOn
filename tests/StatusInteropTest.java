package com.ferra.directchat;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public final class StatusInteropTest {
    static int n;
    static void pass(boolean b,String description){if(!b)throw new AssertionError(description);System.out.println("PASS "+description);n++;}
    public static void main(String[] args)throws Exception{
        SignalCrypto a=new SignalCrypto(SignalCrypto.generate()),b=new SignalCrypto(SignalCrypto.generate());
        String oa=OnionId.fromPublic(SignalCrypto.random(32)),ob=OnionId.fromPublic(SignalCrypto.random(32)),cap=SignalCrypto.hex(SignalCrypto.random(32));
        String id=UUID.randomUUID().toString();TorInvite target=new TorInvite(ob,b.hex,cap);
        ExecutorService worker=Executors.newSingleThreadExecutor();
        try{
            try(ServerSocket server=new ServerSocket(0,1,SocksOnion.LOOPBACK)){
                Future<Boolean> ok=worker.submit(()->{try(Socket s=server.accept()){s.setSoTimeout(5000);DataInputStream in=new DataInputStream(s.getInputStream());DataOutputStream out=new DataOutputStream(s.getOutputStream());
                    LegacyHandshake.Result r=LegacyHandshake.server(in,out,b,ob,"Legacy",p->true);
                    try{return TorHandshake.encrypted(in,r.cipher).equals("M "+id+" legacy");}finally{r.cipher.close();}
                }});
                try(Socket s=new Socket(SocksOnion.LOOPBACK,server.getLocalPort())){s.setSoTimeout(5000);DataInputStream in=new DataInputStream(s.getInputStream());DataOutputStream out=new DataOutputStream(s.getOutputStream());
                    TorHandshake.Result r=TorHandshake.client(in,out,a,oa,"Modern",target);
                    pass(!r.peer.statusV11,"new client recognizes old server and suppresses status frames");
                    TorHandshake.encrypted(out,r.cipher,"M "+id+" legacy");pass(ok.get(5,TimeUnit.SECONDS),"new client still sends legacy text successfully");r.cipher.close();
                }
            }
            try(ServerSocket server=new ServerSocket(0,1,SocksOnion.LOOPBACK)){
                Future<Boolean> ok=worker.submit(()->{try(Socket s=server.accept()){s.setSoTimeout(5000);DataInputStream in=new DataInputStream(s.getInputStream());DataOutputStream out=new DataOutputStream(s.getOutputStream());
                    TorHandshake.Result r=TorHandshake.server(in,out,b,ob,"Modern",p->true);
                    try{boolean legacy=!r.peer.statusV11&&TorHandshake.encrypted(in,r.cipher).equals("M "+id+" old client");TorHandshake.encrypted(out,r.cipher,"A "+id);return legacy;}finally{r.cipher.close();}
                }});
                try(Socket s=new Socket(SocksOnion.LOOPBACK,server.getLocalPort())){s.setSoTimeout(5000);DataInputStream in=new DataInputStream(s.getInputStream());DataOutputStream out=new DataOutputStream(s.getOutputStream());
                    LegacyHandshake.Result r=LegacyHandshake.client(in,out,a,oa,"Legacy",target);
                    TorHandshake.encrypted(out,r.cipher,"M "+id+" old client");
                    pass(TorHandshake.encrypted(in,r.cipher).equals("A "+id)&&ok.get(5,TimeUnit.SECONDS),"old client receives legacy delivery ACK from modern server");r.cipher.close();
                }
            }
            // New authenticated channels carry privacy and receipt frames in both directions.
            byte[] transcript=SignalCrypto.sha(SignalCrypto.bytes("status-interop"));
            TorCipher left=new TorCipher(a,b.hex,transcript,true),right=new TorCipher(b,a.hex,transcript,false);
            pass(right.open(left.seal(StatusWire.state(true,true,true))).equals("S 1 1 1"),"status encrypted/authenticated");
            pass(right.open(left.seal("R "+id)).equals("R "+id),"read acknowledgment encrypted/authenticated");
            pass(left.open(right.seal("Q "+id)).equals("Q "+id),"receipt confirmation encrypted/authenticated in reverse direction");
            left.close();right.close();
        }finally{worker.shutdownNow();}
        System.out.println("STATUS INTEROP ASSERTIONS: "+n);
    }
}
