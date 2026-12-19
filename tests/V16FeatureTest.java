package com.ferra.directchat;
import java.io.*;
import java.util.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import javax.crypto.spec.SecretKeySpec;

public class V16FeatureTest {
    static int checks;
    interface F{void run()throws Exception;}
    static void pass(boolean b,String s){if(!b)throw new AssertionError(s);checks++;System.out.println("PASS "+s);}
    static void reject(F f,String s)throws Exception{try{f.run();}catch(Exception e){pass(true,s);return;}throw new AssertionError(s);}
    static byte[] bytes(String s){return s.getBytes(StandardCharsets.UTF_8);}
    static final class Old implements LegacyTransferEngine.Link{
        final ArrayDeque<String> wire=new ArrayDeque<>();final LegacyTransferEngine engine;boolean ok;BlobStore.Meta meta;
        Old(BlobStore b){engine=new LegacyTransferEngine(b,this);}
        public boolean send(String f){wire.add(f);return true;}
        public void offered(FileWire f,Runnable accept,Runnable decline){accept.run();}
        public boolean alreadyReceived(String id){return false;}
        public boolean received(FileWire f,BlobStore.Meta m){meta=m;return true;}
        public void finished(String id,boolean ok){this.ok=ok;}
        public void progress(String id,long done,long total){}
    }
    static void exchange(SecurityAuditTest.Endpoint current,Old old){
        for(int i=0;i<20000;i++){if(old.wire.isEmpty()&&current.wire.isEmpty())return;
            while(!old.wire.isEmpty())current.engine.frame(old.wire.remove());
            while(!current.wire.isEmpty())old.engine.frame(current.wire.remove());
        }throw new AssertionError("legacy transfer loop");
    }
    public static void main(String[] args)throws Exception{
        String n=ReactionWire.nonce(),id=UUID.randomUUID().toString();
        pass(ReactionWire.supports(n)&&GroupWire.supportsV15(n)&&DeleteWire.supports(n)&&StatusWire.supports(n),"V16 nonce advertises old and new features");
        pass(!ReactionWire.supports(GroupWire.nonce()),"V15 peers cannot receive V16 reactions");
        ReactionWire.Packet a=new ReactionWire.Packet(false,"-","-",id,1,1);
        pass(ReactionWire.parse(a.frame()).state.emoji==1&&ReactionWire.parse(a.receipt().frame()).ack,"direct reaction and ACK grammar");
        String code=new SignalCrypto(SignalCrypto.generate()).code;
        ReactionWire.Packet g=new ReactionWire.Packet(false,UUID.randomUUID().toString(),code,id,3,2);
        pass(ReactionWire.parse(g.frame()).author.equals(code),"group reaction target carries original author");
        TorCipher.validateFrame(g.frame());
        pass(!new ReactionWire.State(2,0).newerThan(new ReactionWire.State(3,1)),"stale remove cannot overwrite newer emoji");
        pass(new ReactionWire.State(4,0).newerThan(new ReactionWire.State(3,1)),"newer removal accepted");
        reject(()->ReactionWire.parse("J S - - "+id+" 0 1"),"zero revision rejected");
        reject(()->ReactionWire.parse("J S - - "+id+" 1 98"),"unknown emoji rejected");
        reject(()->ReactionWire.parse("J S - "+code+" "+id+" 1 1"),"direct cannot inject group author");
        reject(()->ReactionWire.parse("J S - - "+id+" 01 1"),"noncanonical revision rejected");
        pass(ProtectionRules.EICAR.equals(SignalCrypto.hex(SignalCrypto.sha(bytes("X5O!P%@AP[4\\PZX54(P^)7CC)7}$"+"EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*")))),"harmless AV test hash");
        String known="a".repeat(64);Set<String> hashes=ProtectionRules.hashes(bytes(known+"\n"));
        pass(ProtectionRules.badHash(known,hashes)&&!ProtectionRules.badHash("b".repeat(64),hashes),"exact hash check only");
        reject(()->ProtectionRules.hashes(bytes("<html>error</html>")),"invalid hash feed rejected");
        Set<String> domains=ProtectionRules.domains(bytes("timestamp,domain\n2026-12-18,malicious.example\n"));
        pass(ProtectionRules.badText("Guarda https://sub.malicious.example/a",domains),"subdomain of listed phishing domain");
        pass(!ProtectionRules.badText("https://malicious.example.safe.example",domains),"lookalike suffix not flagged");
        pass(!ProtectionRules.badText("https://safe.example/a",domains),"known list does not flag unrelated links");
        reject(()->ProtectionRules.domains(bytes("not a dataset")),"invalid domain feed rejected");
        long deadline=System.nanoTime()+10_000_000_000L;
        pass(Arrays.equals(ProtectionFeed.body(new ByteArrayInputStream(bytes("HTTP/1.1 200 OK\r\nContent-Length: 3\r\n\r\nabc")),deadline),bytes("abc")),"bounded HTTP response reads body");
        pass(Arrays.equals(ProtectionFeed.body(new ByteArrayInputStream(bytes("HTTP/1.1 200 OK\r\nTransfer-Encoding: chunked\r\n\r\n3\r\nabc\r\n0\r\n\r\n")),deadline),bytes("abc")),"chunked feed response");
        reject(()->ProtectionFeed.body(new ByteArrayInputStream(bytes("HTTP/1.1 302 Found\r\nLocation: https://example.test/\r\n\r\n")),deadline),"no feed redirects");
        reject(()->ProtectionFeed.body(new ByteArrayInputStream(bytes("HTTP/1.1 200 OK\r\nContent-Length: 999999999\r\n\r\n")),deadline),"oversized feed rejected");
        reject(()->ProtectionFeed.body(new ByteArrayInputStream(bytes("HTTP/1.1 200 OK\r\nContent-Length: 10\r\n\r\nabc")),deadline),"truncated feed rejected");
        pass(TorControl.hasSocksPair("\"127.0.0.1:1234\" \"127.0.0.1:4321\"",1234,4321),"two specific loopback listeners");
        pass(!TorControl.hasSocksPair("\"0.0.0.0:1234\" \"127.0.0.1:4321\"",1234,4321),"reject non-loopback listener");
        Path root=Files.createTempDirectory("veylo16-test");
        try{
            BlobStore x=new BlobStore(root.resolve("x").toFile(),new SecretKeySpec(SignalCrypto.random(32),"AES"));
            BlobStore y=new BlobStore(root.resolve("y").toFile(),new SecretKeySpec(SignalCrypto.random(32),"AES"));
            byte[] data=new byte[200000];new Random(77).nextBytes(data);
            BlobStore.Meta meta=x.importStream(new ByteArrayInputStream(data),BlobStore.MAX);
            pass(x.used()==meta.size+28L*FileWire.count(meta.size),"cached quota matches actual encrypted bytes");
            SecurityAuditTest.Endpoint sender=new SecurityAuditTest.Endpoint(x),receiver=new SecurityAuditTest.Endpoint(y);
            sender.engine.start(new TransferEngine.Job(id,"FILE","file.bin","application/octet-stream",meta));
            receiver.engine.frame(sender.wire.remove());sender.engine.frame(receiver.wire.remove());
            pass(sender.wire.size()==TransferEngine.WINDOW,"bounded window of blocks in flight before first ACK");
            int before=sender.wire.size();sender.engine.frame(FileWire.req(id,TransferEngine.WINDOW+1));pass(sender.wire.size()==before,"ACK beyond sent window ignored");
            sender.engine.frame(FileWire.req(id,0));pass(sender.wire.size()==before,"duplicate ACK does not enqueue extra blocks");
            SecurityAuditTest.exchange(sender,receiver);
            pass(sender.ok&&Arrays.equals(y.small(receiver.got,BlobStore.MAX),data),"pipelined transfer exact data");
            y.delete(receiver.got.blob);pass(y.used()==0,"quota decremented for deleted file");
            SecurityAuditTest.Endpoint newer=new SecurityAuditTest.Endpoint(x);Old older=new Old(y);
            newer.engine.start(new TransferEngine.Job(UUID.randomUUID().toString(),"FILE","new-old.bin","application/octet-stream",meta));
            exchange(newer,older);pass(newer.ok&&Arrays.equals(data,y.small(older.meta,BlobStore.MAX)),"V16 sender interoperates with actual V15 receiver");
            Old oldSender=new Old(x);SecurityAuditTest.Endpoint newReceiver=new SecurityAuditTest.Endpoint(y);
            oldSender.engine.start(new LegacyTransferEngine.Job(UUID.randomUUID().toString(),"FILE","old-new.bin","application/octet-stream",meta));
            exchange(newReceiver,oldSender);pass(oldSender.ok&&Arrays.equals(data,y.small(newReceiver.got,BlobStore.MAX)),"V15 sender interoperates with V16 receiver");

        }finally{try(java.util.stream.Stream<Path> paths=Files.walk(root)){paths.sorted(Comparator.reverseOrder()).forEach(p->{try{Files.delete(p);}catch(IOException ignored){}});}}
        System.out.println("V16 ASSERTIONS: "+checks);
    }
}
