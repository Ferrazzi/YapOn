package com.ferra.directchat;
import android.media.MediaDataSource;
import java.io.IOException;
import java.util.Arrays;

/** MediaPlayer/Extractor random access to authenticated encrypted chunks.
 * No plaintext media cache on disk. A small decrypted chunk exists only in RAM. */
final class BlobMediaSource extends MediaDataSource {
    private final BlobStore blobs;private final BlobStore.Meta meta;private int index=-1;private byte[] chunk;private boolean closed;
    BlobMediaSource(BlobStore b,BlobStore.Meta m){blobs=b;meta=m;}
    @Override public synchronized long getSize(){return closed?-1:meta.size;}
    @Override public synchronized int readAt(long position,byte[] buffer,int offset,int size)throws IOException{
        if(closed||position<0||offset<0||size<0||offset>buffer.length-size)throw new IOException("Invalid media read");
        if(size==0)return 0;if(position>=meta.size)return -1;
        int available=(int)Math.min(size,meta.size-position),done=0;
        try{while(done<available){
            int next=(int)((position+done)/BlobStore.CHUNK),inside=(int)((position+done)%BlobStore.CHUNK);
            if(next!=index){if(chunk!=null)Arrays.fill(chunk,(byte)0);chunk=blobs.read(meta,next);index=next;}
            int n=Math.min(available-done,chunk.length-inside);if(n<=0)throw new IOException("Incomplete chunk");
            System.arraycopy(chunk,inside,buffer,offset+done,n);done+=n;
        }return done;}catch(Exception e){throw new IOException("Media read failed",e);}
    }
    @Override public synchronized void close(){closed=true;if(chunk!=null)Arrays.fill(chunk,(byte)0);chunk=null;index=-1;}
}
