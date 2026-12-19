package com.ferra.directchat;
import java.io.*;
import java.util.*;
import java.net.*;
import java.nio.file.*;
import java.util.concurrent.*;
import javax.crypto.spec.SecretKeySpec;

public final class DeleteNotificationTest{
    interface Checked{void run()throws Exception;}
    static int checks;
    static void pass(boolean b,String description){if(!b)throw new AssertionError(description);System.out.println("PASS "+description);checks++;}
    static void reject(Checked x,String description)throws Exception{try{x.run();}catch(Exception e){pass(true,description);return;}throw new AssertionError(description);}
    public static void main(String[] args)throws Exception{
        String id=UUID.randomUUID().toString(),id2=UUID.randomUUID().toString();
        pass(DeleteWire.supports(DeleteWire.nonce())&&StatusWire.supports(DeleteWire.nonce()),"1.3 signed capability keeps 1.1 status marker");
        pass(!DeleteWire.supports(StatusWire.nonce()),"1.2 capability does not enable deletion");
        pass(!DeleteWire.supports("0".repeat(64)),"legacy capability does not enable deletion");
        pass(DeleteWire.permits(true,false)&&DeleteWire.permits(false,false)&&!DeleteWire.permits(true,true),"only peer-authored or not-yet-received IDs can be revoked");
        pass(DeleteWire.request(id).equals("D "+id)&&DeleteWire.ack(id).equals("H "+id),"delete and acknowledgement bind to UUID");
        reject(()->TorCipher.validateFrame("D "+id+" extra"),"extra fields in deletion rejected");
        reject(()->TorCipher.validateFrame("H ../"+id),"invalid acknowledgement rejected");
        reject(()->TorCipher.validateFrame("D "+id.toUpperCase(Locale.ROOT)),"noncanonical UUID rejected");
        SignalCrypto a=new SignalCrypto(SignalCrypto.generate()),b=new SignalCrypto(SignalCrypto.generate());
        String oa=OnionId.fromPublic(SignalCrypto.random(32)),ob=OnionId.fromPublic(SignalCrypto.random(32)),cap=SignalCrypto.hex(SignalCrypto.random(32));
        TorInvite to=new TorInvite(ob,b.hex,cap);
        ExecutorService worker=Executors.newSingleThreadExecutor();
        try{
            try(ServerSocket server=new ServerSocket(0,1,SocksOnion.LOOPBACK)){
                Future<Boolean> ok=worker.submit(()->{try(Socket s=server.accept()){s.setSoTimeout(5000);DataInputStream in=new DataInputStream(s.getInputStream());DataOutputStream out=new DataOutputStream(s.getOutputStream());
                    TorHandshake.Result r=TorHandshake.server(in,out,b,ob,"B",p->true);
                    try{boolean correct=r.peer.deleteV13&&r.peer.statusV11&&TorHandshake.encrypted(in,r.cipher).equals(DeleteWire.request(id));TorHandshake.encrypted(out,r.cipher,DeleteWire.ack(id));return correct;}finally{r.cipher.close();}
                }});
                try(Socket s=new Socket(SocksOnion.LOOPBACK,server.getLocalPort())){s.setSoTimeout(5000);DataInputStream in=new DataInputStream(s.getInputStream());DataOutputStream out=new DataOutputStream(s.getOutputStream());
                    TorHandshake.Result r=TorHandshake.client(in,out,a,oa,"A",to);pass(r.peer.deleteV13&&r.peer.statusV11,"signed deletion capability negotiated client side");TorHandshake.encrypted(out,r.cipher,DeleteWire.request(id));
                    pass(TorHandshake.encrypted(in,r.cipher).equals(DeleteWire.ack(id))&&ok.get(5,TimeUnit.SECONDS),"mutual authenticated revocation and ACK round trip");r.cipher.close();}
            }
            try(ServerSocket server=new ServerSocket(0,1,SocksOnion.LOOPBACK)){
                Future<Boolean> ok=worker.submit(()->{try(Socket s=server.accept()){s.setSoTimeout(5000);DataInputStream in=new DataInputStream(s.getInputStream());DataOutputStream out=new DataOutputStream(s.getOutputStream());
                    V12Handshake.Result r=V12Handshake.server(in,out,b,ob,"Old",p->true);try{return r.peer.statusV11&&TorHandshake.encrypted(in,r.cipher).equals("M "+id+" compatible");}finally{r.cipher.close();}
                }});
                try(Socket s=new Socket(SocksOnion.LOOPBACK,server.getLocalPort())){s.setSoTimeout(5000);DataInputStream in=new DataInputStream(s.getInputStream());DataOutputStream out=new DataOutputStream(s.getOutputStream());TorHandshake.Result r=TorHandshake.client(in,out,a,oa,"New",to);
                    pass(r.peer.statusV11&&!r.peer.deleteV13,"1.3 client sees 1.2 server: status yes, delete no");TorHandshake.encrypted(out,r.cipher,"M "+id+" compatible");pass(ok.get(5,TimeUnit.SECONDS),"actual 1.2 server accepts new client text");r.cipher.close();}
            }
            try(ServerSocket server=new ServerSocket(0,1,SocksOnion.LOOPBACK)){
                Future<Boolean> ok=worker.submit(()->{try(Socket s=server.accept()){s.setSoTimeout(5000);DataInputStream in=new DataInputStream(s.getInputStream());DataOutputStream out=new DataOutputStream(s.getOutputStream());TorHandshake.Result r=TorHandshake.server(in,out,b,ob,"New",p->true);
                    try{boolean compatible=r.peer.statusV11&&!r.peer.deleteV13&&TorHandshake.encrypted(in,r.cipher).equals("M "+id+" compatible");TorHandshake.encrypted(out,r.cipher,"A "+id);return compatible;}finally{r.cipher.close();}
                }});
                try(Socket s=new Socket(SocksOnion.LOOPBACK,server.getLocalPort())){s.setSoTimeout(5000);DataInputStream in=new DataInputStream(s.getInputStream());DataOutputStream out=new DataOutputStream(s.getOutputStream());V12Handshake.Result r=V12Handshake.client(in,out,a,oa,"Old",to);
                    pass(r.peer.statusV11,"actual 1.2 client recognizes status in 1.3 server");TorHandshake.encrypted(out,r.cipher,"M "+id+" compatible");pass(TorHandshake.encrypted(in,r.cipher).equals("A "+id)&&ok.get(5,TimeUnit.SECONDS),"1.3 server still accepts 1.2 client");r.cipher.close();}
            }
        }finally{worker.shutdownNow();}
        byte[] transcript=SignalCrypto.sha(SignalCrypto.bytes("delete-auth"));TorCipher tx=new TorCipher(a,b.hex,transcript,true),rx=new TorCipher(b,a.hex,transcript,false);
        byte[] wire=tx.seal(DeleteWire.request(id)),tampered=wire.clone();tampered[tampered.length-1]^=1;reject(()->rx.open(tampered),"tampered encrypted deletion rejected");
        pass(rx.open(wire).equals(DeleteWire.request(id)),"authentic deletion survives failed tamper");reject(()->rx.open(wire),"replay deletion ciphertext rejected");tx.close();rx.close();
        Path path=Files.createTempDirectory("veylo-delete");
        try{
            BlobStore x=new BlobStore(path.resolve("a").toFile(),new SecretKeySpec(SignalCrypto.random(32),"AES")),y=new BlobStore(path.resolve("b").toFile(),new SecretKeySpec(SignalCrypto.random(32),"AES"));
            byte[] data=new byte[30000];new Random(13).nextBytes(data);BlobStore.Meta meta=x.importStream(new ByteArrayInputStream(data),BlobStore.MAX);
            SecurityAuditTest.Endpoint send=new SecurityAuditTest.Endpoint(x),recv=new SecurityAuditTest.Endpoint(y);
            send.engine.start(new TransferEngine.Job(id,"FILE","photo.dat","application/octet-stream",meta));
            recv.engine.frame(send.wire.remove());send.engine.frame(recv.wire.remove());recv.engine.frame(send.wire.remove());
            pass(recv.engine.receiving()&&y.used()>0&&send.engine.busy(),"transfer is partially in progress");
            send.engine.cancelOutgoing(id);recv.seen.add(id);recv.engine.cancelIncoming(id);
            pass(!send.engine.busy()&&!recv.engine.receiving()&&y.used()==0,"revocation cancels exact transfer and destroys partial file");
            send.wire.clear();recv.wire.clear();recv.engine.frame(FileWire.data(id,1,new byte[BlobStore.CHUNK]));
            pass(y.used()==0&&recv.wire.isEmpty(),"late chunk ignored after cancellation");
            recv.engine.frame(FileWire.offer(id,"FILE","photo.dat","application/octet-stream",meta.size,meta.hash));
            pass(FileWire.parse(recv.wire.remove()).op.equals("K")&&y.used()==0,"tombstoned retry ACK does not resurrect file");
            send.engine.start(new TransferEngine.Job(id2,"FILE","other.dat","application/octet-stream",meta));send.engine.cancelOutgoing(id);pass(send.engine.busy()&&send.engine.outgoingId().equals(id2),"cancellation cannot stop different outgoing ID");
            SecurityAuditTest.exchange(send,recv);pass(recv.received&&send.finished&&send.ok&&Arrays.equals(y.small(recv.got,BlobStore.MAX),data),"unrelated transfer still completes");
        }finally{try(java.util.stream.Stream<Path> paths=Files.walk(path)){paths.sorted(Comparator.reverseOrder()).forEach(p->{try{Files.delete(p);}catch(IOException ignored){}});}}
        NoticeContent hidden=NoticeContent.build(false,1,"SecretName","SecretBody"),full=NoticeContent.build(true,1,"SecretName","SecretBody");
        pass(hidden.title.equals("YapOn")&&!hidden.text.contains("Secret")&&!hidden.generic.contains("Secret")&&!hidden.preview,"private notification ignores sender and text");
        pass(full.title.equals("SecretName")&&full.text.equals("SecretBody")&&full.preview,"full notification uses sender and message");
        pass(full.generic.equals(hidden.generic),"lock-screen public fallback excludes sender/text");
        pass(NoticeContent.build(false,3,"A","B").text.startsWith("3 "),"private notification aggregates unread count");
        pass(NoticeContent.build(true,1,"A","x".repeat(6000)).text.length()==4096,"preview bounded");
        String route=NoticeContent.routeKey(a.code,id);pass(route.length()==64&&!route.contains(id)&&!route.equals(NoticeContent.routeKey(a.code,id2)),"notification route distinguishes message IDs without plaintext");
        pass(!route.equals(NoticeContent.routeKey(b.code,id)),"notification route distinguishes contact IDs");
        System.out.println("DELETE/NOTIFICATION ASSERTIONS: "+checks);
    }
}
