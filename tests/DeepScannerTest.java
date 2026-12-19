package com.ferra.directchat;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import javax.crypto.spec.SecretKeySpec;

public class DeepScannerTest {
    static int checks;
    static final byte[] EICAR=bytes("X5O!P%@AP[4\\PZX54(P^)7CC)7}$"+"EICAR-STANDARD-ANTIVIRUS-TEST-FILE!$H+H*");
    static final DeepScanner.Definitions EMPTY=new DeepScanner.Definitions(Collections.emptySet(),DeepScanner.Pack.EMPTY);
    static byte[] bytes(String s){return s.getBytes(StandardCharsets.US_ASCII);}
    static void pass(boolean b,String s){if(!b)throw new AssertionError(s);checks++;System.out.println("PASS "+s);}
    static DeepScanner.Result scan(byte[] b,DeepScanner.Definitions d,boolean strict){return DeepScanner.scan(()->new ByteArrayInputStream(b),null,d,strict);}
    static void verdict(byte[] b,DeepScanner.Verdict v,String s){DeepScanner.Result r=scan(b,EMPTY,false);pass(r.verdict==v,s+" ("+r.reason+")");}
    static byte[] zip(String name,byte[] b)throws Exception{ByteArrayOutputStream o=new ByteArrayOutputStream();try(ZipOutputStream z=new ZipOutputStream(o)){z.putNextEntry(new ZipEntry(name));z.write(b);z.closeEntry();}return o.toByteArray();}
    static byte[] gzip(byte[] b)throws Exception{ByteArrayOutputStream o=new ByteArrayOutputStream();try(GZIPOutputStream g=new GZIPOutputStream(o)){g.write(b);}return o.toByteArray();}
    static final class Endpoint implements TransferEngine.Link{
        final TransferEngine engine;final ArrayDeque<String> wire=new ArrayDeque<>();boolean received,ok,finished,retain;BlobStore.Meta staged;
        java.util.function.Consumer<DeepScanner.Result> callback;final boolean async;
        Endpoint(BlobStore b,boolean async){engine=new TransferEngine(b,this);this.async=async;}
        public boolean send(String f){wire.add(f);return true;}
        public void offered(FileWire f,Runnable accept,Runnable decline){accept.run();}
        public boolean alreadyReceived(String id){return received;}
        public boolean received(FileWire f,BlobStore.Meta m){received=true;return true;}
        public void inspect(FileWire f,BlobStore.Meta m,java.util.function.Consumer<DeepScanner.Result> done){staged=m;if(async)callback=done;else done.accept(DeepScanner.CLEAN);}
        public boolean quarantined(FileWire f,BlobStore.Meta m,DeepScanner.Result r){return retain;}
        public void finished(String id,boolean ok){finished=true;this.ok=ok;}
        public void progress(String id,long done,long total){}
    }
    static void pump(Endpoint a,Endpoint b){for(int i=0;i<20000;i++){if(a.wire.isEmpty()&&b.wire.isEmpty())return;while(!a.wire.isEmpty())b.engine.frame(a.wire.remove());while(!b.wire.isEmpty())a.engine.frame(b.wire.remove());}throw new AssertionError("protocol loop");}
    static void transferMode(Path root,int mode)throws Exception{
        BlobStore a=new BlobStore(root.resolve("a"+mode).toFile(),new SecretKeySpec(SignalCrypto.random(32),"AES"));
        BlobStore b=new BlobStore(root.resolve("b"+mode).toFile(),new SecretKeySpec(SignalCrypto.random(32),"AES"));
        BlobStore.Meta input=a.importStream(new ByteArrayInputStream(bytes("ordinary data")),BlobStore.MAX);Endpoint x=new Endpoint(a,false),y=new Endpoint(b,true);String id=UUID.randomUUID().toString();
        x.engine.start(new TransferEngine.Job(id,"FILE","data.dat","application/octet-stream",input));pump(x,y);
        pass(y.callback!=null&&y.engine.receiving()&&!y.received&&!x.finished,"scan pending: no publish or final ACK mode "+mode);
        y.engine.frame(FileWire.end(id));pass(y.wire.isEmpty(),"duplicate END cannot bypass pending scan "+mode);
        if(mode==0){y.callback.accept(DeepScanner.CLEAN);pump(x,y);pass(x.ok&&y.received&&!y.engine.receiving(),"clean scan publishes and acknowledges");}
        if(mode==1){y.retain=true;y.callback.accept(new DeepScanner.Result(DeepScanner.Verdict.MALICIOUS,"test"));pump(x,y);pass(x.finished&&!x.ok&&!y.received&&b.used()>0,"quarantined blob retained without delivery");y.engine.frame(FileWire.end(id));pass(FileWire.parse(y.wire.remove()).op.equals("N"),"duplicate END returns refusal");}
        if(mode==2){y.engine.reset();y.callback.accept(DeepScanner.CLEAN);pass(!y.received&&b.used()==0&&y.wire.isEmpty(),"session reset cancels scan and removes staging");}
        if(mode==3){y.callback.accept(DeepScanner.unavailable("test"));pump(x,y);pass(x.finished&&!x.ok&&!y.received&&b.used()==0,"quarantine overflow/failed persistence deletes staging");}
    }
    public static void main(String[] args)throws Exception{
        verdict(bytes("hello world"),DeepScanner.Verdict.CLEAN,"ordinary text");
        pass(DeepScanner.scan(()->new ByteArrayInputStream(bytes("ordinary")),null,EMPTY,false,"test.zip","application/zip").verdict==DeepScanner.Verdict.UNSCANNABLE,"mislabeled archive isolated");
        verdict(EICAR,DeepScanner.Verdict.MALICIOUS,"EICAR safe demonstration");
        byte[] split=new byte[16420+EICAR.length];System.arraycopy(EICAR,0,split,16360,EICAR.length);
        verdict(split,DeepScanner.Verdict.MALICIOUS,"signature spans read boundary");
        verdict(zip("safe.txt",bytes("ordinary content")),DeepScanner.Verdict.CLEAN,"benign ZIP");
        verdict(zip("test.txt",EICAR),DeepScanner.Verdict.MALICIOUS,"EICAR inside ZIP");
        verdict(gzip(EICAR),DeepScanner.Verdict.MALICIOUS,"EICAR inside GZIP");
        verdict(zip("nested.gz",gzip(EICAR)),DeepScanner.Verdict.MALICIOUS,"EICAR inside nested archive");
        verdict(zip("../safe.txt",bytes("test")),DeepScanner.Verdict.SUSPICIOUS,"archive path traversal isolated");
        byte[] clean=zip("safe.txt",bytes("ordinary"));byte[] truncated=Arrays.copyOf(clean,clean.length-12);
        verdict(truncated,DeepScanner.Verdict.UNSCANNABLE,"truncated ZIP isolated");
        byte[] central=clean.clone();for(int i=0;i<central.length-46;i++)if(central[i]==80&&central[i+1]==75&&central[i+2]==1&&central[i+3]==2){central[i+46]='X';break;}
        verdict(central,DeepScanner.Verdict.UNSCANNABLE,"ZIP central/local name mismatch");
        byte[] encrypted=clean.clone();encrypted[6]|=1;verdict(encrypted,DeepScanner.Verdict.UNSCANNABLE,"encrypted ZIP isolated");
        byte[] mismatch=clean.clone();mismatch[mismatch.length-14]=2;mismatch[mismatch.length-12]=2;verdict(mismatch,DeepScanner.Verdict.UNSCANNABLE,"ZIP directory count mismatch isolated");
        verdict(new byte[]{55,122,(byte)188,(byte)175,39,28,0},DeepScanner.Verdict.UNSCANNABLE,"unsupported archive isolated");
        verdict(zip("a",zip("b",zip("c",zip("d",bytes("test"))))),DeepScanner.Verdict.UNSCANNABLE,"nested depth limit");
        verdict(bytes("%PDF-1.7 /JavaScript /OpenAction"),DeepScanner.Verdict.SUSPICIOUS,"PDF active action indicator");
        verdict(bytes("%PDF-1.7 ordinary"),DeepScanner.Verdict.CLEAN,"PDF without active marker");
        pass(scan(bytes("MZ ordinary example"),EMPTY,true).verdict==DeepScanner.Verdict.SUSPICIOUS,"strict mode executable-like content");
        verdict(bytes("MZ ordinary example"),DeepScanner.Verdict.CLEAN,"normal mode does not label all executables malware");
        byte[] sig=bytes("inert-custom-test-pattern");
        String hash=SignalCrypto.hex(SignalCrypto.sha(bytes("safe-hash-fixture")));
        DeepScanner.Pack p=DeepScanner.parsePack(bytes("sample:0:*:"+SignalCrypto.hex(sig)+"\n"+hash+":17:hashsample\nunsupported:1:0:AA\n"));
        pass(DeepScanner.badText(new String(EICAR,StandardCharsets.US_ASCII),EMPTY),"text with EICAR marker blocked");
        pass(p.hashes.size()==1&&p.patterns.size()==1&&p.skipped==1,"compatible signatures imported with skipped reporting");
        DeepScanner.Definitions d=new DeepScanner.Definitions(Collections.emptySet(),p);
        pass(scan(bytes("prefix inert-custom-test-pattern suffix"),d,false).verdict==DeepScanner.Verdict.MALICIOUS,"custom literal signature");
        pass(scan(zip("file",bytes("safe-hash-fixture")),d,false).verdict==DeepScanner.Verdict.MALICIOUS,"nested exact SHA-256");
        try{DeepScanner.parsePack(bytes("broken file"));throw new AssertionError("invalid signature pack");}catch(IOException e){pass(true,"invalid pack rejected");}
        Path root=Files.createTempDirectory("veylo17");try{for(int i=0;i<4;i++)transferMode(root,i);}finally{try(java.util.stream.Stream<Path> paths=Files.walk(root)){paths.sorted(Comparator.reverseOrder()).forEach(x->{try{Files.delete(x);}catch(IOException ignored){}});}}
        System.out.println("AV ASSERTIONS: "+checks);
    }
}
