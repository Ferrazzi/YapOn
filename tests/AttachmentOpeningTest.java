package com.ferra.directchat;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.crypto.spec.SecretKeySpec;
public final class AttachmentOpeningTest{
    static int checks;
    static void pass(boolean b,String description){if(!b)throw new AssertionError(description);checks++;System.out.println("PASS "+description);}
    public static void main(String[] args)throws Exception{
        pass(AttachmentMime.APK.equals(AttachmentMime.resolve("app-debug.APK","application/octet-stream")),"APK detected despite generic sender MIME");
        pass(AttachmentMime.APK.equals(AttachmentMime.resolve("package.apk","application/zip")),"APK recognized despite ZIP MIME");
        pass(AttachmentMime.APK.equals(AttachmentMime.resolve("download","application/x-android-package")),"APK alias normalized");
        pass("application/pdf".equals(AttachmentMime.resolve("doc.PDF",null)),"PDF inferred from safe filename");
        pass("text/plain".equals(AttachmentMime.resolve("app.apk.txt",null)),"double-extension text remains text");
        Path root=Files.createTempDirectory("yapon-open");
        try{
            byte[] data=new byte[BlobStore.CHUNK*3+319];Random rand=new Random(25);rand.nextBytes(data);
            SecretKeySpec key=new SecretKeySpec(new byte[32],"AES");
            BlobStore store=new BlobStore(root.toFile(),key,key);
            BlobStore.Meta m=store.importStream(new ByteArrayInputStream(data),BlobStore.MAX);
            AtomicBoolean allowed=new AtomicBoolean(true);
            try(SeekableBlobReader reader=new SeekableBlobReader(store,m,allowed::get)){
                pass(reader.size()==data.length,"seekable descriptor exposes correct file length");
                byte[] seek=new byte[16500];int offset=BlobStore.CHUNK-5;
                pass(reader.read(offset,seek.length,seek)==seek.length&&Arrays.equals(seek,Arrays.copyOfRange(data,offset,offset+seek.length)),"read spans multiple authenticated chunks");
                byte[] back=new byte[29];pass(reader.read(3,29,back)==29&&Arrays.equals(back,Arrays.copyOfRange(data,3,32)),"backward random access works");
                pass(reader.read(data.length-8,20,seek)==8&&reader.read(data.length,8,seek)==0,"short final read and exact EOF");
                pass(reader.read(0,0,seek)==0,"zero length read");
                try{reader.read(-1,1,seek);throw new AssertionError();}catch(IOException ex){pass(true,"negative offset rejected");}
                try{reader.read(0,seek.length+1,seek);throw new AssertionError();}catch(IOException ex){pass(true,"buffer overrun rejected");}
                allowed.set(false);try{reader.read(3,10,seek);throw new AssertionError();}catch(IOException ex){pass(true,"revoked access rejected even for previously cached chunk");}
            }
            try(java.util.stream.Stream<Path> files=Files.list(root)){pass(files.count()==1,"only the encrypted blob exists: no plaintext cache");}
            try(SeekableBlobReader reader=new SeekableBlobReader(store,m,()->true)){
                reader.close();try{reader.read(0,1,new byte[1]);throw new AssertionError();}catch(IOException ex){pass(true,"closed read rejected");}
            }
        }finally{try(java.util.stream.Stream<Path> paths=Files.walk(root)){paths.sorted(Comparator.reverseOrder()).forEach(p->{try{Files.deleteIfExists(p);}catch(IOException ignored){}});}}
        System.out.println("ATTACHMENT OPENING ASSERTIONS: "+checks);
    }
}
