package com.ferra.directchat;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.crypto.spec.SecretKeySpec;

/** The shared encrypted archive supports independent per-peer transfer state.
 * This is a host protocol test, not an Android service lifecycle test. */
public final class ParallelTransferTest {
    static int checks;
    static void check(boolean b,String description){if(!b)throw new AssertionError(description);checks++;System.out.println("PASS "+description);}
    static SecurityAuditTest.Endpoint ep(BlobStore b){return new SecurityAuditTest.Endpoint(b);}
    static void step(SecurityAuditTest.Endpoint from,SecurityAuditTest.Endpoint to){if(!from.wire.isEmpty())to.engine.frame(from.wire.remove());}
    static void pump(SecurityAuditTest.Endpoint a,SecurityAuditTest.Endpoint b,SecurityAuditTest.Endpoint c,SecurityAuditTest.Endpoint d){
        for(int i=0;i<20000;i++){if(a.wire.isEmpty()&&b.wire.isEmpty()&&c.wire.isEmpty()&&d.wire.isEmpty())return;step(a,b);step(c,d);step(b,a);step(d,c);}throw new AssertionError("protocol loop");
    }
    static BlobStore store(Path root,String name)throws Exception{return new BlobStore(root.resolve(name).toFile(),new SecretKeySpec(SignalCrypto.random(32),"AES"));}
    public static void main(String[] args)throws Exception{
        Path root=Files.createTempDirectory("veylo-parallel");
        try{
            BlobStore center=store(root,"center"),peerA=store(root,"peerA"),peerB=store(root,"peerB");
            byte[] x=new byte[32000],y=new byte[50000];new Random(10).nextBytes(x);new Random(20).nextBytes(y);
            BlobStore.Meta xMeta=peerA.importStream(new ByteArrayInputStream(x),BlobStore.MAX),yMeta=peerB.importStream(new ByteArrayInputStream(y),BlobStore.MAX);
            // Deliberately reuse a peer-chosen transfer ID across two authenticated channels.
            String id=UUID.randomUUID().toString();
            SecurityAuditTest.Endpoint a=ep(peerA),b=ep(center),c=ep(peerB),d=ep(center);
            a.engine.start(new TransferEngine.Job(id,"FILE","first.dat","application/octet-stream",xMeta));
            c.engine.start(new TransferEngine.Job(id,"FILE","second.dat","application/octet-stream",yMeta));
            step(a,b);step(c,d);check(b.engine.receiving()&&d.engine.receiving(),"two contacts receive independent offers");
            step(b,a);step(d,c);step(a,b);step(c,d);
            check(center.used()>BlobStore.CHUNK,"both transfers write encrypted chunks concurrently");
            // Close only the first session; second must still be in progress and finish.
            a.engine.reset();b.engine.reset();a.wire.clear();b.wire.clear();
            check(!b.engine.receiving()&&d.engine.receiving(),"reset first session leaves second session active");
            SecurityAuditTest.exchange(c,d);
            check(c.finished&&c.ok&&Arrays.equals(center.small(d.got,BlobStore.MAX),y),"second attachment completes after first disconnect");
            check(!a.finished&&!b.received,"interrupted attachment has not been acknowledged");
            a.engine.start(new TransferEngine.Job(id,"FILE","first.dat","application/octet-stream",xMeta));pump(a,b,c,d);
            check(a.finished&&a.ok&&Arrays.equals(center.small(b.got,BlobStore.MAX),x),"first queued attachment transfers after reconnect");
            check(!b.got.blob.equals(d.got.blob),"same remote ID in different contacts produces distinct encrypted blobs");
            long used=center.used();b.engine.frame(FileWire.offer(id,"FILE","first.dat","application/octet-stream",xMeta.size,xMeta.hash));
            check(center.used()==used&&FileWire.parse(b.wire.remove()).op.equals("K"),"duplicate retry acknowledged without duplicate storage");
            System.out.println("PARALLEL ASSERTIONS: "+checks);
        }finally{try(java.util.stream.Stream<Path> paths=Files.walk(root)){paths.sorted(Comparator.reverseOrder()).forEach(p->{try{Files.delete(p);}catch(IOException ignored){}});}}
    }
}
