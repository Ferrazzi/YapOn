package com.ferra.directchat;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
public final class BackgroundDeliveryTest{
    static int checks;
    static void pass(boolean b,String description){if(!b)throw new AssertionError(description);checks++;System.out.println("PASS "+description);}
    static void reverseSession()throws Exception{
        SignalCrypto sender=new SignalCrypto(SignalCrypto.generate()),receiver=new SignalCrypto(SignalCrypto.generate());
        String so=OnionId.fromPublic(SignalCrypto.random(32)),ro=OnionId.fromPublic(SignalCrypto.random(32)),id=UUID.randomUUID().toString();
        String queued="M "+id+" in coda",fileId=UUID.randomUUID().toString(),offer=FileWire.offer(fileId,"FILE","file.pdf","application/pdf",3,SignalCrypto.hex(SignalCrypto.sha(new byte[]{1,2,3})));
        ExecutorService worker=Executors.newSingleThreadExecutor();
        try(ServerSocket listener=new ServerSocket(0,1,SocksOnion.LOOPBACK)){
            Future<Boolean> result=worker.submit(()->{try(Socket socket=listener.accept()){
                socket.setSoTimeout(5000);DataInputStream in=new DataInputStream(socket.getInputStream());DataOutputStream out=new DataOutputStream(socket.getOutputStream());
                TorHandshake.Result r=TorHandshake.server(in,out,sender,so,"Mittente",peer->peer.pub.equals(receiver.hex)&&peer.onion.equals(ro)&&"-".equals(peer.cap));
                try{TorHandshake.encrypted(out,r.cipher,queued);TorHandshake.encrypted(out,r.cipher,offer);return TorHandshake.encrypted(in,r.cipher).equals("A "+id)&&TorHandshake.encrypted(in,r.cipher).equals(FileWire.req(fileId,0));}finally{r.cipher.close();}
            }});
            try(Socket client=new Socket(SocksOnion.LOOPBACK,listener.getLocalPort())){
                client.setSoTimeout(5000);DataInputStream in=new DataInputStream(client.getInputStream());DataOutputStream out=new DataOutputStream(client.getOutputStream());
                TorHandshake.Result r=TorHandshake.client(in,out,receiver,ro,"Destinatario",new TorInvite(so,sender.hex,"-"));
                try{pass(TorHandshake.encrypted(in,r.cipher).equals(queued),"recipient-initiated session carries sender's queued text");
                    pass(TorHandshake.encrypted(in,r.cipher).equals(offer),"recipient-initiated session carries sender's file offer");
                    TorHandshake.encrypted(out,r.cipher,"A "+id);TorHandshake.encrypted(out,r.cipher,FileWire.req(fileId,0));
                    pass(result.get(5,TimeUnit.SECONDS),"reverse session preserves delivery and transfer acknowledgements");
                }finally{r.cipher.close();}
            }
        }finally{worker.shutdownNow();}
    }
    public static void main(String[] args)throws Exception{
        BackgroundDelivery p=new BackgroundDelivery();
        pass(p.canProbe(0,-1,0,false,true),"first approved contact can be polled without foreground UI");
        p.probed(0);
        pass(!p.canProbe(24999,-1,0,false,true),"global poll burst cap");
        pass(p.canProbe(25000,-1,0,false,true),"another contact eligible after global interval");
        pass(!p.canProbe(119999,0,0,false,true)&&p.canProbe(120000,0,0,false,true),"two minute healthy peer cooldown");
        pass(!p.canProbe(239999,0,2,false,true)&&p.canProbe(240000,0,2,false,true),"failure backs off within bounded interval");
        pass(!p.canProbe(480000,0,3,true,true)&&!p.canProbe(480000,0,3,false,false),"poll cannot consume active dial or full session capacity");
        pass(!p.shouldRecover(0,true,false,false,false)&&!p.shouldRecover(179999,true,false,false,false),"bootstrap watchdog gives Tor time");
        pass(p.shouldRecover(180000,true,false,false,false),"stalled bootstrap requests local recovery");
        p.restarted();
        pass(!p.shouldRecover(181000,true,false,false,false)&&!p.shouldRecover(360000,true,false,false,false),"recovery backoff prevents restart loops");
        pass(!p.shouldRecover(900000,false,false,false,false),"offline watchdog never restarts Tor repeatedly");
        p.newNetwork();
        pass(!p.shouldRecover(1000000,true,true,false,false)&&!p.shouldRecover(1299999,true,true,false,false),"publication watchdog has five minute grace");
        pass(!p.shouldRecover(1300000,true,true,false,true),"do not restart active transfer");
        pass(p.shouldRecover(1300001,true,true,false,false),"unpublished idle service can recover");
        pass(!p.shouldRecover(1300002,true,true,true,false),"confirmed publication resets watchdog");
        reverseSession();
        System.out.println("BACKGROUND DELIVERY ASSERTIONS: "+checks);
    }
}
