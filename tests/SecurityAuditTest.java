package com.ferra.directchat;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.crypto.spec.SecretKeySpec;

public final class SecurityAuditTest {
    interface Checked{void run()throws Exception;}
    static int checks;
    static void pass(boolean b,String t){if(!b)throw new AssertionError(t);checks++;System.out.println("PASS "+t);}
    static void reject(Checked r,String t)throws Exception{try{r.run();}catch(Exception e){pass(true,t);return;}throw new AssertionError(t);}
    static final class Endpoint implements TransferEngine.Link {
        final ArrayDeque<String> wire=new ArrayDeque<>();final Set<String> seen=new HashSet<>();boolean accept=true,received,finished,ok;BlobStore.Meta got;Runnable acceptLater;TransferEngine engine;
        Endpoint(BlobStore b){engine=new TransferEngine(b,this);}
        public boolean send(String data){wire.add(data);return true;}
        public void offered(FileWire f,Runnable yes,Runnable no){if(accept)yes.run();else acceptLater=no;}
        public boolean alreadyReceived(String id){return seen.contains(id);}
        public boolean received(FileWire f,BlobStore.Meta m){received=true;got=m;seen.add(f.id);return true;}
        public void finished(String id,boolean ok){finished=true;this.ok=ok;}
        public void progress(String id,long done,long total){}
    }
    static void exchange(Endpoint a,Endpoint b){for(int i=0;i<20000;i++){if(a.wire.isEmpty()&&b.wire.isEmpty())return;while(!a.wire.isEmpty())b.engine.frame(a.wire.remove());while(!b.wire.isEmpty())a.engine.frame(b.wire.remove());}throw new AssertionError("protocol loop");}
    public static void main(String[] args)throws Exception{
        Path temp=Files.createTempDirectory("dc-audit-");
        try{
            byte[] key=SignalCrypto.random(32),bytes=new byte[27000];new Random(48).nextBytes(bytes);byte[] marker="PRIVATE_TEST_ATTACHMENT_CONTENT".getBytes();System.arraycopy(marker,0,bytes,0,marker.length);
            BlobStore a=new BlobStore(temp.resolve("a").toFile(),new SecretKeySpec(key,"AES"));
            BlobStore b=new BlobStore(temp.resolve("b").toFile(),new SecretKeySpec(SignalCrypto.random(32),"AES"));
            BlobStore.Meta input=a.importStream(new ByteArrayInputStream(bytes),BlobStore.MAX);
            pass(Arrays.equals(a.small(input,BlobStore.MAX),bytes),"encrypted archive round trip");
            byte[] raw=Files.readAllBytes(temp.resolve("a").resolve(input.blob+".blob"));pass(!new String(raw,java.nio.charset.StandardCharsets.ISO_8859_1).contains("PRIVATE_TEST_ATTACHMENT_CONTENT"),"plaintext marker absent on disk");
            BlobStore wrong=new BlobStore(temp.resolve("a").toFile(),new SecretKeySpec(SignalCrypto.random(32),"AES"));
            reject(()->wrong.read(input,0),"wrong archive key rejected");
            raw[30]^=1;Files.write(temp.resolve("a").resolve(input.blob+".blob"),raw);reject(()->a.read(input,0),"ciphertext tampering rejected");raw[30]^=1;Files.write(temp.resolve("a").resolve(input.blob+".blob"),raw);
            reject(()->new BlobStore.Meta("../../escape",12,input.hash),"path traversal archive identifier blocked");
            reject(()->a.importStream(new ByteArrayInputStream(bytes),100),"input size limit enforced");
            String id=UUID.randomUUID().toString();
            pass(!FileWire.safeName("../../x\u202e.apk").contains("/")&&!FileWire.safeName("../../x\u202e.apk").contains("\u202e"),"path separators and bidi control sanitized");
            reject(()->FileWire.parse(FileWire.offer(id,"FILE","x","application/octet-stream",(long)BlobStore.MAX+1,input.hash)),"oversize file offer rejected");
            reject(()->FileWire.parse(FileWire.offer(id,"AVATAR","x","image/jpeg",FileWire.AVATAR_LIMIT+1,input.hash)),"oversize avatar rejected");
            reject(()->FileWire.parse(FileWire.offer(id,"AVATAR","x","text/html",100,input.hash)),"non-JPEG avatar declaration rejected");
            reject(()->FileWire.parse("F D "+id+" -1 AAA"),"negative chunk index rejected");
            reject(()->FileWire.parse("F D "+id+" 9000 AAA"),"out-of-range chunk index rejected");
            reject(()->FileWire.parse("F D "+id+" 0 "+"A".repeat(12000)),"oversize encoded chunk rejected");
            Endpoint left=new Endpoint(a),right=new Endpoint(b);
            right.engine.frame(FileWire.data(id,0,new byte[BlobStore.CHUNK]));pass(!right.received&&right.wire.isEmpty(),"unsolicited chunk ignored");
            left.engine.start(new TransferEngine.Job(id,"FILE","test.dat","application/octet-stream",input));exchange(left,right);
            pass(left.finished&&left.ok&&right.received&&Arrays.equals(b.small(right.got,BlobStore.MAX),bytes),"full chunk transfer and verified receipt");
            long used=b.used();right.engine.frame(FileWire.offer(id,"FILE","test.dat","application/octet-stream",input.size,input.hash));pass(b.used()==used&&FileWire.parse(right.wire.remove()).op.equals("K"),"duplicate offer acknowledged without rewriting");
            Endpoint refuse=new Endpoint(b);refuse.accept=false;Endpoint send=new Endpoint(a);String refuseId=UUID.randomUUID().toString();send.engine.start(new TransferEngine.Job(refuseId,"FILE","test","application/octet-stream",input));exchange(send,refuse);
            pass(!send.finished&&b.used()==used,"no bytes stored before recipient consent");
            refuse.acceptLater.run();exchange(send,refuse);pass(send.finished&&!send.ok,"declined transfer stops");
            Endpoint corrupt=new Endpoint(b);String bad=UUID.randomUUID().toString();String fakeHash="0".repeat(64);corrupt.engine.frame(FileWire.offer(bad,"FILE","bad","application/octet-stream",3,fakeHash));corrupt.wire.clear();corrupt.engine.frame(FileWire.data(bad,0,new byte[]{1,2,3}));corrupt.engine.frame(FileWire.end(bad));
            pass(!corrupt.received&&b.used()==used&&FileWire.parse(corrupt.wire.removeLast()).op.equals("N"),"incorrect whole-file digest rejected and partial removed");
            Endpoint incomplete=new Endpoint(b);String partial=UUID.randomUUID().toString();incomplete.engine.frame(FileWire.offer(partial,"FILE","partial","application/octet-stream",input.size,input.hash));incomplete.engine.frame(FileWire.data(partial,0,Arrays.copyOf(bytes,BlobStore.CHUNK)));pass(b.used()>used,"partial encrypted file created");incomplete.engine.reset();pass(b.used()==used,"partial cleaned on disconnect");
            Endpoint skipped=new Endpoint(a);String skip=UUID.randomUUID().toString();skipped.engine.start(new TransferEngine.Job(skip,"FILE","test","application/octet-stream",input));skipped.wire.clear();skipped.engine.frame(FileWire.req(skip,4));pass(skipped.wire.isEmpty(),"malicious request to skip file blocks ignored");
            skipped.engine.frame(FileWire.req(skip,0));skipped.wire.clear();skipped.engine.frame(FileWire.result(skip,true));pass(!skipped.finished,"premature final receipt in middle of transfer ignored");
            SignalCrypto alice=new SignalCrypto(SignalCrypto.generate()),bob=new SignalCrypto(SignalCrypto.generate());
            byte[] transcript=SignalCrypto.sha(SignalCrypto.bytes("synthetic signed transcript"));TorCipher sa=new TorCipher(alice,bob.hex,transcript,true),sb=new TorCipher(bob,alice.hex,transcript,false);
            String frame=FileWire.data(id,0,new byte[8192]);byte[] packet=sa.seal(frame);
            pass(sb.open(packet).equals(frame),"maximum chunk authenticates in Onion application protocol");
            reject(()->sb.open(packet),"replayed encrypted media chunk rejected");
            pass(packet.length<16000,"maximum chunk fits bounded Tor stream frame");
            sa.close();sb.close();
            pass(CardCodec.parse(CardCodec.contact("Mario","+39 123456")).detail.equals("+39 123456"),"contact card round trip");
            pass(CardCodec.parse(CardCodec.location(45.4,9.2)).kind.equals("LOCATION"),"GPS card round trip");
            reject(()->CardCodec.location(Double.NaN,9),"nonfinite coordinate rejected");
            pass(CardCodec.parse("DC5:L:91:0")==null,"invalid coordinate card rejected");
            Random rng=new Random(55);for(int i=0;i<10000;i++){int len=rng.nextInt(300);StringBuilder s=new StringBuilder("F ");for(int j=0;j<len;j++)s.append((char)rng.nextInt(256));try{FileWire.parse(s.toString());}catch(IllegalArgumentException expected){}CardCodec.parse(s.toString());}pass(true,"10000 malformed input fuzz cases completed without unexpected exception");
            System.out.println("SECURITY ASSERTIONS: "+checks);
        }finally{try(java.util.stream.Stream<Path> paths=Files.walk(temp)){paths.sorted(Comparator.reverseOrder()).forEach(p->{try{Files.delete(p);}catch(IOException ignored){}});}}
    }
}
