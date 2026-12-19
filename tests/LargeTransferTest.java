package com.ferra.directchat;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.crypto.spec.SecretKeySpec;

public final class LargeTransferTest {
    static int checks;
    static void pass(boolean b,String description){if(!b)throw new AssertionError(description);checks++;System.out.println("PASS "+description);}
    static SecretKeySpec key(){return new SecretKeySpec(SignalCrypto.random(32),"AES");}
    static void rejects(SecurityAuditTest.Checked r,String description)throws Exception{try{r.run();}catch(Exception e){pass(true,description);return;}throw new AssertionError(description);}
    public static void main(String[] args)throws Exception{
        Path root=Files.createTempDirectory("veylo20-large");
        try{
            SecretKeySpec legacyKey=key(),mediaKey=key();
            BlobStore v19=new BlobStore(root.resolve("sender").toFile(),legacyKey);
            byte[] tiny=new byte[27000];new Random(20).nextBytes(tiny);
            BlobStore.Meta legacy=v19.importStream(new ByteArrayInputStream(tiny),BlobStore.MAX);
            BlobStore from=new BlobStore(root.resolve("sender").toFile(),legacyKey,mediaKey);
            pass(Arrays.equals(from.small(legacy,BlobStore.MAX),tiny),"1.9 encrypted attachments remain readable in 2.0");
            BlobStore.Meta upgraded=from.modernize(legacy,null);
            pass(!legacy.blob.equals(upgraded.blob)&&legacy.hash.equals(upgraded.hash)&&Arrays.equals(from.small(upgraded,BlobStore.MAX),tiny),"legacy queue conversion preserves exact content under new UUID");
            pass(Files.exists(root.resolve("sender").resolve(legacy.blob+".blob")),"legacy conversion never destroys old attachment before commit");
            from.delete(upgraded.blob);
            byte[] payload=new byte[33100000];new Random(905).nextBytes(payload);
            long start=System.nanoTime();ArrayList<Long> progress=new ArrayList<>();
            BlobStore.Meta big=from.importStream(new ByteArrayInputStream(payload),BlobStore.MAX,progress::add);
            System.out.printf(Locale.ROOT,"BENCH host encrypted 33.1 MB import: %.2f s%n",(System.nanoTime()-start)/1e9);
            pass(progress.size()>25&&progress.get(progress.size()-1)==payload.length,"33.1 MB import emits actual byte progress");
            Path modern=root.resolve("sender").resolve(big.blob+".blob2");
            pass(Files.size(modern)==big.size+28L*FileWire.count(big.size),"new media has authenticated records with bounded overhead");
            pass(Arrays.equals(from.read(big,0),Arrays.copyOf(payload,BlobStore.CHUNK)),"modern encrypted data authenticates");
            pass(!Arrays.equals(Arrays.copyOfRange(Files.readAllBytes(modern),0,BlobStore.CHUNK),Arrays.copyOf(payload,BlobStore.CHUNK)),"new media not stored as plaintext");
            BlobStore wrong=new BlobStore(root.resolve("sender").toFile(),legacyKey,key());
            rejects(()->wrong.read(big,0),"wrong media master key rejected");
            try(RandomAccessFile f=new RandomAccessFile(modern.toFile(),"rw")){f.seek(30);int b=f.read();f.seek(30);f.write(b^1);rejects(()->from.read(big,0),"modern ciphertext tampering rejected");f.seek(30);f.write(b);}
            SecretKeySpec rk=key(),rmedia=key();BlobStore to=new BlobStore(root.resolve("receiver").toFile(),rk,rmedia);
            SecurityAuditTest.Endpoint sender=new SecurityAuditTest.Endpoint(from),receiver=new SecurityAuditTest.Endpoint(to);
            String id=UUID.randomUUID().toString();
            start=System.nanoTime();sender.engine.start(new TransferEngine.Job(id,"FILE","large.apk","application/vnd.android.package-archive",big));
            pass(sender.engine.phase()==TransferEngine.Phase.OFFER,"offer state distinguishes connecting from sending");
            receiver.engine.frame(sender.wire.remove());sender.engine.frame(receiver.wire.remove());
            pass(sender.engine.phase()==TransferEngine.Phase.SENDING&&sender.wire.size()<=TransferEngine.WINDOW,"bounded data window after recipient acceptance");
            // Disconnect after a few blocks; the stored outgoing job remains readable.
            for(int i=0;i<5;i++){receiver.engine.frame(sender.wire.remove());sender.engine.frame(receiver.wire.remove());}
            sender.engine.reset();receiver.engine.reset();sender.wire.clear();receiver.wire.clear();
            pass(to.used()==0&&!sender.finished,"interruption cleans partial storage and never reports delivery");
            sender.engine.start(new TransferEngine.Job(id,"FILE","large.apk","application/vnd.android.package-archive",big));
            SecurityAuditTest.exchange(sender,receiver);
            System.out.printf(Locale.ROOT,"BENCH host 33.1 MB transfer (including restart): %.2f s%n",(System.nanoTime()-start)/1e9);
            pass(sender.finished&&sender.ok&&receiver.got.hash.equals(big.hash),"33.1 MB transfer completes after reconnect");
            pass(Arrays.equals(to.small(receiver.got,BlobStore.MAX),payload),"recipient receives all 33.1 MB exactly");
            BlobStore reopened=new BlobStore(root.resolve("receiver").toFile(),rk,rmedia);
            pass(Arrays.equals(reopened.read(receiver.got,0),Arrays.copyOf(payload,BlobStore.CHUNK)),"new media readable after process recreation");
            to.delete(receiver.got.blob);pass(to.used()==0,"new-format deletion releases encrypted storage quota");
            from.prune(Collections.singleton(legacy.blob));pass(Files.exists(root.resolve("sender").resolve(legacy.blob+".blob"))&&!Files.exists(modern),"prune preserves old referenced media and removes unreferenced modern media");
            if(args.length>0){
                Path apk=Paths.get(args[0]);DeepScanner.Definitions defs=new DeepScanner.Definitions(Collections.emptySet(),DeepScanner.Pack.EMPTY);
                start=System.nanoTime();
                DeepScanner.Result result=DeepScanner.scan(()->Files.newInputStream(apk),null,defs,false,"app-debug.apk","application/vnd.android.package-archive");
                System.out.printf(Locale.ROOT,"BENCH host APK scan: %.2f s (%s: %s)%n",(System.nanoTime()-start)/1e9,result.verdict,result.reason);
                pass(result.clean(),"normal antivirus accepts the test APK structure with built-in map and scanner");
                pass(DeepScanner.scan(()->Files.newInputStream(apk),null,defs,true,"app-debug.apk","application/vnd.android.package-archive").verdict!=DeepScanner.Verdict.CLEAN,"strict protection still isolates executable APK");
            }
            System.out.println("LARGE TRANSFER ASSERTIONS: "+checks);
        }finally{try(java.util.stream.Stream<Path> paths=Files.walk(root)){paths.sorted(Comparator.reverseOrder()).forEach(p->{try{Files.delete(p);}catch(IOException ignored){}});}}
    }
}
