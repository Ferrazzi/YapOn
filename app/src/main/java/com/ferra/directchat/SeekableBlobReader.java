package com.ferra.directchat;
import java.io.*;
import java.util.Arrays;
import java.util.function.BooleanSupplier;
/** Bounded random access to authenticated chunks, never plaintext on disk. */
final class SeekableBlobReader implements Closeable {
    private final BlobStore blobs;private final BlobStore.Meta meta;private final BooleanSupplier active;
    private byte[] chunk;private int index=-1;private boolean closed;
    SeekableBlobReader(BlobStore b,BlobStore.Meta m,BooleanSupplier a){blobs=b;meta=m;active=a;}
    synchronized long size()throws IOException{check();return meta.size;}
    private void check()throws IOException{if(closed||!active.getAsBoolean())throw new IOException("Access expired");}
    synchronized int read(long offset,int size,byte[] buffer)throws IOException {
        check();if(offset<0||size<0||buffer==null||size>buffer.length)throw new IOException("Invalid read");
        if(offset>=meta.size||size==0)return 0;
        int n=(int)Math.min(size,meta.size-offset),done=0;
        try{
            while(done<n){check();int i=(int)((offset+done)/BlobStore.CHUNK),inside=(int)((offset+done)%BlobStore.CHUNK);
                if(i!=index){wipe();chunk=blobs.read(meta,i);index=i;}
                int count=Math.min(n-done,chunk.length-inside);if(count<=0)throw new IOException("Incomplete chunk");
                System.arraycopy(chunk,inside,buffer,done,count);done+=count;
            }
            check();return done;
        }catch(Exception e){Arrays.fill(buffer,0,done,(byte)0);throw new IOException("Attachment read failed",e);}
    }
    private void wipe(){if(chunk!=null)Arrays.fill(chunk,(byte)0);chunk=null;index=-1;}
    public synchronized void close(){closed=true;wipe();}
}
