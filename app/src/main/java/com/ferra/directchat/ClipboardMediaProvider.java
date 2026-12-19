package com.ferra.directchat;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
/** User-initiated clipboard only: random, revocable, time-limited, read-only
 * capability. Decrypted attachment bytes flow through an OS pipe, never a cache file. */
public final class ClipboardMediaProvider extends ContentProvider {
    private static final long TTL=5*60*1000L;
    private static final Map<String,Entry> entries=new HashMap<>();
    private static final ThreadPoolExecutor pipes=new ThreadPoolExecutor(0,2,30,TimeUnit.SECONDS,new SynchronousQueue<>());
    private static final class Entry{
        final BlobStore blobs;final BlobStore.Meta meta;final String name,mime;final long expires;
        Entry(BlobStore b,BlobStore.Meta m,String name,String mime){blobs=b;meta=m;this.name=FileWire.safeName(name);this.mime=FileWire.safeMime(mime);expires=SystemClock.elapsedRealtime()+TTL;}
    }
    public boolean onCreate(){return true;}
    static synchronized Uri issue(Context c,BlobStore b,BlobStore.Meta m,String name,String mime){
        entries.clear();String token=UUID.randomUUID().toString();entries.put(token,new Entry(b,m,name,mime));
        return Uri.parse("content://"+c.getPackageName()+".clipboard/"+token);
    }
    static synchronized void clear(){entries.clear();}
    static synchronized void invalidate(String blob){entries.values().removeIf(e->e.meta.blob.equals(blob));}
    private synchronized Entry lookup(Uri u)throws FileNotFoundException{
        if(u==null||!"content".equals(u.getScheme())||!(getContext().getPackageName()+".clipboard").equals(u.getAuthority())||u.getPathSegments().size()!=1||u.getQuery()!=null||u.getFragment()!=null)throw new FileNotFoundException();
        synchronized(ClipboardMediaProvider.class){
            Entry e=entries.get(u.getLastPathSegment());if(e==null||SystemClock.elapsedRealtime()>=e.expires){entries.remove(u.getLastPathSegment());throw new FileNotFoundException();}return e;
        }
    }
    public String getType(Uri u){try{return lookup(u).mime;}catch(Exception e){return null;}}
    public Cursor query(Uri u,String[] p,String s,String[] args,String sort){
        try{Entry e=lookup(u);String[] cols=p==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:p;MatrixCursor c=new MatrixCursor(cols);Object[] row=new Object[cols.length];for(int i=0;i<cols.length;i++)row[i]=OpenableColumns.DISPLAY_NAME.equals(cols[i])?e.name:OpenableColumns.SIZE.equals(cols[i])?e.meta.size:null;c.addRow(row);return c;}catch(Exception e){return null;}
    }
    public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{
        if(!"r".equals(mode))throw new FileNotFoundException();
        Entry e=lookup(u);ParcelFileDescriptor[] fd;
        try{fd=ParcelFileDescriptor.createReliablePipe();}catch(IOException ex){throw new FileNotFoundException();}
        try{
            pipes.execute(()->{
                ParcelFileDescriptor.AutoCloseOutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(fd[1]);
                try{
                    for(int i=0;(long)i*BlobStore.CHUNK<e.meta.size;i++){
                        if(lookup(u)!=e)throw new IOException("Clipboard scaduta");out.write(e.blobs.read(e.meta,i));
                    }
                    out.close();
                }catch(Exception ex){try{fd[1].closeWithError("Allegato non disponibile");}catch(Exception ignored){}}
            });
        }catch(RejectedExecutionException ex){try{fd[0].close();fd[1].close();}catch(IOException ignored){}throw new FileNotFoundException();}
        return fd[0];
    }
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
