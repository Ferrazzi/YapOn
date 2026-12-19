package com.ferra.directchat;
import java.io.*;
import java.util.*;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.*;

/** Encrypted per-chunk storage. No external path from remote metadata is ever used. */
final class BlobStore {
    static final int CHUNK=8192,MAX=64*1024*1024;static final long QUOTA=300L*1024*1024;
    final File root;final SecretKey key;private final SecretKey dataKey;private final SecureRandom random=new SecureRandom();private long usedBytes;
    static final class Meta{
        final String blob,hash;final long size;
        Meta(String blob,long size,String hash){this.blob=FileWire.uuid(blob);this.size=size;this.hash=hash;if(size<1||size>MAX||!hash.matches("[0-9a-f]{64}"))throw new IllegalArgumentException();}
    }
    BlobStore(File root,SecretKey key)throws IOException{
        this(root,key,null);
    }
    BlobStore(File root,SecretKey legacyKey,SecretKey dataKey)throws IOException{
        this.root=root;this.key=legacyKey;this.dataKey=dataKey;if(!root.isDirectory()&&!root.mkdirs())throw new IOException("Archivio allegati non disponibile");
        File[] files=root.listFiles();if(files!=null)for(File f:files){if(f.getName().endsWith(".part"))f.delete();if(f.exists())usedBytes+=f.length();}
    }
    private File path(String id,String suffix){return new File(root,FileWire.uuid(id)+suffix);}
    synchronized long used(){return usedBytes;}
    private synchronized void erase(File f){long n=f.length();if(f.delete())usedBytes=Math.max(0,usedBytes-n);}
    Writer writer()throws Exception{return new Writer(UUID.randomUUID().toString());}
    Writer restoreWriter(String id)throws Exception{return new Writer(FileWire.uuid(id));}
    final class Writer implements Closeable {
        final String id;final File partial;final RandomAccessFile out;final MessageDigest sha=MessageDigest.getInstance("SHA-256");final SecretKey fileKey;final Cipher cipher;long size;int index;boolean done;
        Writer(String id)throws Exception{this.id=id;fileKey=dataKey==null?key:derive(id);cipher=Cipher.getInstance("AES/GCM/NoPadding");partial=path(id,".part");if(!partial.createNewFile())throw new IOException();out=new RandomAccessFile(partial,"rw");}
        synchronized void append(byte[] data)throws Exception{
            if(done||data.length<1||data.length>CHUNK||size+data.length>MAX||(size%CHUNK!=0))throw new IOException("Chunk non valido");
            synchronized(BlobStore.this){
                if(used()+data.length+28>QUOTA)throw new IOException("Limite archivio raggiunto");
                byte[] iv;
                if(dataKey==null){cipher.init(Cipher.ENCRYPT_MODE,fileKey);iv=cipher.getIV();}
                else{iv=new byte[12];random.nextBytes(iv);cipher.init(Cipher.ENCRYPT_MODE,fileKey,new GCMParameterSpec(128,iv));}
                if(iv.length!=12)throw new IOException("IV non valido");cipher.updateAAD(aad(id,index,data.length,dataKey!=null));byte[] enc=cipher.doFinal(data);
                long before=partial.length();try{out.write(iv);out.write(enc);}finally{usedBytes+=Math.max(0,partial.length()-before);}
                sha.update(data);size+=data.length;index++;
            }
        }
        synchronized Meta finish(long expected,String digest)throws Exception{
            if(done||size<1||size!=expected)throw new IOException("Dimensione incompleta");
            String actual=SignalCrypto.hex(sha.digest());if(digest!=null&&!actual.equals(digest))throw new GeneralSecurityException("Hash allegato diverso");
            out.getFD().sync();out.close();File dest=path(id,dataKey==null?".blob":".blob2");
            if(dest.exists()||!partial.renameTo(dest))throw new IOException("Finalizzazione fallita");done=true;return new Meta(id,size,actual);
        }
        @Override public synchronized void close(){try{out.close();}catch(Exception ignored){}if(!done)erase(partial);done=true;}
    }
    private byte[] aad(String id,int index,int len,boolean fast){return SignalCrypto.bytes((fast?"VEYLO20-blob:":"DC5-blob:")+id+":"+index+":"+len);}
    private SecretKey derive(String id)throws GeneralSecurityException{
        Mac mac=Mac.getInstance("HmacSHA256");byte[] master=dataKey.getEncoded();
        try{mac.init(new SecretKeySpec(master,"HmacSHA256"));}finally{Arrays.fill(master,(byte)0);}
        byte[] raw=mac.doFinal(SignalCrypto.bytes("VEYLO20-media-key:"+id));
        try{return new SecretKeySpec(raw,"AES");}finally{Arrays.fill(raw,(byte)0);}
    }
    interface ImportProgress { void update(long bytes); }

    Meta importStream(InputStream in,int max)throws Exception{
        return importStream(in,max,null);
    }
    Meta importStream(InputStream in,int max,ImportProgress progress)throws Exception{
        if(max<1||max>MAX)throw new IllegalArgumentException();
        try(Writer w=writer()){
            byte[] buf=new byte[CHUNK];int n;
            try{
                long report=0;
                // Buffer provider reads independently of the encrypted wire-chunk format.
                InputStream buffered=new BufferedInputStream(in,128*1024);
                while((n=readChunk(buffered,buf))>0){if(w.size+n>max)throw new IOException("File troppo grande");byte[] data=n==buf.length?buf:Arrays.copyOf(buf,n);try{w.append(data);}finally{if(data!=buf)Arrays.fill(data,(byte)0);}if(progress!=null&&w.size-report>=256*1024){report=w.size;progress.update(report);}}
                if(progress!=null)progress.update(w.size);
                return w.finish(w.size,null);
            }finally{Arrays.fill(buf,(byte)0);}
        }
    }
    static int readChunk(InputStream in,byte[] buf)throws IOException{
        int off=0;while(off<buf.length){int n=in.read(buf,off,buf.length-off);if(n<0)break;if(n==0){int b=in.read();if(b<0)break;buf[off++]=(byte)b;}else off+=n;}return off;
    }
    byte[] read(Meta meta,int index)throws Exception{
        long start=(long)index*CHUNK;if(index<0||start>=meta.size)throw new IOException("Indice non valido");
        int len=(int)Math.min(CHUNK,meta.size-start);File legacy=path(meta.blob,".blob"),modern=path(meta.blob,".blob2");
        boolean fast=modern.exists();if(fast&&(legacy.exists()||dataKey==null))throw new IOException("Formato archivio non valido");
        File file=fast?modern:legacy;
        long records=(meta.size+CHUNK-1)/CHUNK;
        if(!file.isFile()||file.length()!=meta.size+records*28)throw new IOException("Archivio incompleto");
        try(RandomAccessFile r=new RandomAccessFile(file,"r")){
            r.seek((long)index*(CHUNK+28));byte[] iv=new byte[12],enc=new byte[len+16];r.readFully(iv);r.readFully(enc);
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,fast?derive(meta.blob):key,new GCMParameterSpec(128,iv));c.updateAAD(aad(meta.blob,index,len,fast));return c.doFinal(enc);
        }
    }
    boolean legacy(Meta meta){return dataKey!=null&&path(meta.blob,".blob").isFile()&&!path(meta.blob,".blob2").exists();}
    /** Convert a queued legacy attachment under a fresh UUID. Old data stays intact
     * until the caller durably commits the new metadata. Never overwrite an old blob. */
    Meta modernize(Meta old,ImportProgress progress)throws Exception{
        if(!legacy(old))throw new IOException("Non è un allegato legacy");
        try(Writer writer=writer()){
            long report=0;
            for(int i=0;(long)i*CHUNK<old.size;i++){
                byte[] chunk=read(old,i);try{writer.append(chunk);}finally{Arrays.fill(chunk,(byte)0);}
                if(progress!=null&&writer.size-report>=256*1024){report=writer.size;progress.update(report);}
            }
            if(progress!=null)progress.update(writer.size);
            return writer.finish(old.size,old.hash);
        }
    }
    void export(Meta meta,OutputStream out)throws Exception{
        MessageDigest sha=MessageDigest.getInstance("SHA-256");
        for(int i=0;(long)i*CHUNK<meta.size;i++){byte[] data=read(meta,i);sha.update(data);out.write(data);}
        if(!SignalCrypto.hex(sha.digest()).equals(meta.hash))throw new GeneralSecurityException("Hash archivio errato");
    }
    byte[] small(Meta meta,int max)throws Exception{if(meta.size>max)throw new IOException("Troppo grande");ByteArrayOutputStream o=new ByteArrayOutputStream((int)meta.size);export(meta,o);return o.toByteArray();}
    void delete(String id){try{erase(path(id,".blob"));erase(path(id,".blob2"));}catch(Exception ignored){}}
    synchronized void prune(Set<String> keep){File[] files=root.listFiles();if(files!=null)for(File f:files)if((f.getName().endsWith(".blob")||f.getName().endsWith(".blob2"))&&!keep.contains(f.getName().substring(0,f.getName().lastIndexOf('.'))))erase(f);}
}
