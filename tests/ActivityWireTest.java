package com.ferra.directchat;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public final class ActivityWireTest{
    static int n;
    static void pass(boolean b,String description){if(!b)throw new AssertionError(description);System.out.println("PASS "+description);n++;}
    static void reject(String frame){try{TorCipher.validateFrame(frame);throw new AssertionError("Invalid frame accepted");}catch(IllegalArgumentException ex){pass(true,"malformed activity rejected: "+frame);}}
    public static void main(String[] args)throws Exception{
        String eph=new SignalCrypto(SignalCrypto.generate()).hex,nonce=ActivityWire.nonce(eph),g=UUID.randomUUID().toString();
        pass(nonce.length()==64&&ActivityWire.supports(nonce,eph)&&ReactionWire.supports(nonce)&&GroupWire.supportsV15(nonce)&&DeleteWire.supports(nonce)&&StatusWire.supports(nonce),"signed capability remains compatible with existing features");
        pass(!ActivityWire.supports(ReactionWire.FEATURE+"0000000000000000",eph),"legacy capability does not enable activity");
        pass(!ActivityWire.supports(nonce,new SignalCrypto(SignalCrypto.generate()).hex),"capability bound to fresh ephemeral key");
        pass(!ActivityWire.supports(GroupWire.nonce(),eph),"older group peer does not enable activity");
        for(int k=0;k<=3;k++){String frame=ActivityWire.activity(g,k);TorCipher.validateFrame(frame);pass(ActivityWire.kind(frame)==k&&ActivityWire.scope(frame).equals(g),"activity grammar kind "+k);}
        TorCipher.validateFrame(ActivityWire.permission(true));TorCipher.validateFrame(ActivityWire.permission(false));
        pass(ActivityWire.activity("-",1).equals("Y A - 1"),"direct activity has no draft content");
        reject("Y A - 4");reject("Y A invalid 1");reject("Y A - 1 hello");reject("Y P 2");reject("Y A - 01");
        pass(!ActivityWire.allowed(false,true,true)&&!ActivityWire.allowed(true,false,true),"both privacy preferences required");
        pass(!ActivityWire.allowed(true,true,false),"unapproved chat or group cannot share activity");
        pass(ActivityWire.allowed(true,true,true),"authenticated mutual opt-in");
        pass(ActivityWire.fresh(100,6099,ActivityWire.TYPING_TTL)&&!ActivityWire.fresh(100,6100,ActivityWire.TYPING_TTL),"typing expires on inactivity");
        ActivityWire.Pulse a=new ActivityWire.Pulse(1,100);
        pass(a.active(10099)&&!a.active(10100),"remote indicator expires without heartbeat");
        pass(!a.due(1,3099)&&a.due(1,3100)&&a.due(2,101),"heartbeat throttling and immediate changes");
        ActivityWire.Queue q=new ActivityWire.Queue();q.permission(true);q.put("-",1,100);q.put("-",2,101);
        pass(q.poll(102).equals("Y P 1"),"negotiation precedes transient state");
        pass(q.poll(102).equals("Y A - 2")&&q.poll(102)==null,"coalescing does not replay old typing");
        q.put(g,1,100);pass(q.poll(4100)==null,"stalled writer discards expired indicators");
        q.put(g,2,100);q.put(g,0,101);pass(q.poll(102).equals("Y A "+g+" 0"),"stop supersedes active state");
        q.put(g,3,200);q.permission(false);pass("Y P 0".equals(q.poll(201))&&q.poll(201)==null,"privacy off discards pending activity");
        q.put(g,3,300);q.discard(g);pass(q.poll(301)==null,"removed group activity discarded");
        q.put("-",1,300);q.clear();pass(q.poll(301)==null,"remote opt-out clears the pending activity queue");
        SetupWizard w=SetupWizard.decode(null);pass(!w.activity,"new and upgraded preference is opt-in");w.activity=true;pass(SetupWizard.decode(w.encode()).activity,"wizard activity opt-in persisted");
        byte[] raw=w.encode();raw[0]=1;pass(!SetupWizard.decode(Arrays.copyOf(raw,raw.length-2)).activity,"legacy draft migrates without implicit opt-in");
        SignalCrypto x=new SignalCrypto(SignalCrypto.generate()),y=new SignalCrypto(SignalCrypto.generate());
        String xo=OnionId.fromPublic(SignalCrypto.random(32)),yo=OnionId.fromPublic(SignalCrypto.random(32)),cap=SignalCrypto.hex(SignalCrypto.random(32));
        TorInvite invite=new TorInvite(yo,y.hex,cap);ExecutorService worker=Executors.newSingleThreadExecutor();
        try{
            try(ServerSocket server=new ServerSocket(0,1,SocksOnion.LOOPBACK)){
                Future<Boolean> f=worker.submit(()->{try(Socket socket=server.accept()){socket.setSoTimeout(5000);DataInputStream in=new DataInputStream(socket.getInputStream());DataOutputStream out=new DataOutputStream(socket.getOutputStream());TorHandshake.Result result=TorHandshake.server(in,out,y,yo,"Beta",p->true);
                    try{boolean ok=result.peer.activityV28&&TorHandshake.encrypted(in,result.cipher).equals("Y P 1")&&TorHandshake.encrypted(in,result.cipher).equals("Y A - 1");TorHandshake.encrypted(out,result.cipher,"Y A - 0");return ok;}finally{result.cipher.close();}
                }});
                try(Socket socket=new Socket(SocksOnion.LOOPBACK,server.getLocalPort())){socket.setSoTimeout(5000);DataInputStream in=new DataInputStream(socket.getInputStream());DataOutputStream out=new DataOutputStream(socket.getOutputStream());TorHandshake.Result result=TorHandshake.client(in,out,x,xo,"Alpha",invite);
                    try{pass(result.peer.activityV28,"mutual signed activity capability");TorHandshake.encrypted(out,result.cipher,"Y P 1");TorHandshake.encrypted(out,result.cipher,"Y A - 1");pass(TorHandshake.encrypted(in,result.cipher).equals("Y A - 0")&&f.get(5,TimeUnit.SECONDS),"activity frames travel in authenticated encryption");}finally{result.cipher.close();}
                }
            }
            try(ServerSocket server=new ServerSocket(0,1,SocksOnion.LOOPBACK)){
                String msg="M "+UUID.randomUUID()+" legacy";
                Future<Boolean> f=worker.submit(()->{try(Socket socket=server.accept()){socket.setSoTimeout(5000);DataInputStream in=new DataInputStream(socket.getInputStream());DataOutputStream out=new DataOutputStream(socket.getOutputStream());V27Handshake.Result result=V27Handshake.server(in,out,y,yo,"Legacy",p->true);
                    try{return result.peer.reactionV16&&V27Handshake.encrypted(in,result.cipher).equals(msg);}finally{result.cipher.close();}
                }});
                try(Socket socket=new Socket(SocksOnion.LOOPBACK,server.getLocalPort())){socket.setSoTimeout(5000);DataInputStream in=new DataInputStream(socket.getInputStream());DataOutputStream out=new DataOutputStream(socket.getOutputStream());TorHandshake.Result result=TorHandshake.client(in,out,x,xo,"Alpha",invite);
                    try{pass(!result.peer.activityV28&&result.peer.reactionV16,"2.7 peer can chat but cannot receive activity frames");TorHandshake.encrypted(out,result.cipher,msg);pass(f.get(5,TimeUnit.SECONDS),"legacy 2.7 text delivery still works");}finally{result.cipher.close();}
                }
            }
        }finally{worker.shutdownNow();}
        System.out.println("ACTIVITY ASSERTIONS: "+n);
    }
}
