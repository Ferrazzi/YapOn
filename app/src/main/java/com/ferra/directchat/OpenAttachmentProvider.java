package com.ferra.directchat;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.os.storage.StorageManager;
import android.provider.OpenableColumns;
import android.system.*;
import java.io.*;
import java.util.*;
/** Narrow, temporary, read-only URI grant. No cleartext cache or exported endpoint. */
public final class OpenAttachmentProvider extends ContentProvider {
    private static final long TTL=15*60*1000L;
    private static final Map<String,Entry> entries=new LinkedHashMap<>();
    private static final Handler expiry=new Handler(Looper.getMainLooper());
    private static Handler callbacks;private static int descriptors;
    private static final class Entry {
        final Context context;final BlobStore blobs;final BlobStore.Meta meta;final String name,mime,token;final Uri uri;final long expires;
        int opens;
        Entry(Context c,BlobStore b,BlobStore.Meta m,String n,String type){
            context=c.getApplicationContext();blobs=b;meta=m;name=FileWire.safeName(n);mime=AttachmentMime.resolve(name,type);
            token=UUID.randomUUID().toString();uri=new Uri.Builder().scheme("content").authority(c.getPackageName()+".openattachment").appendPath(token).appendPath(name).build();expires=SystemClock.elapsedRealtime()+TTL;
        }
    }
    public boolean onCreate(){return true;}
    static synchronized Uri issue(Context c,BlobStore b,BlobStore.Meta m,String name,String mime){
        while(entries.size()>=16)remove(entries.values().iterator().next());
        Entry e=new Entry(c,b,m,name,mime);entries.put(e.token,e);expiry.postDelayed(()->{synchronized(OpenAttachmentProvider.class){remove(e);}},TTL);return e.uri;
    }
    private static synchronized void remove(Entry e){
        if(entries.get(e.token)!=e)return;entries.remove(e.token);
        try{e.context.revokeUriPermission(e.uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
    }
    static synchronized void invalidate(String blob){for(Entry e:new ArrayList<>(entries.values()))if(e.meta.blob.equals(blob))remove(e);}
    static synchronized void revoke(Uri uri){for(Entry e:new ArrayList<>(entries.values()))if(e.uri.equals(uri))remove(e);}
    private static synchronized boolean live(Entry e){return entries.get(e.token)==e&&SystemClock.elapsedRealtime()<e.expires;}
    private Entry lookup(Uri u)throws FileNotFoundException{
        if(u==null||!"content".equals(u.getScheme())||!(getContext().getPackageName()+".openattachment").equals(u.getAuthority())||u.getPathSegments().size()!=2||u.getQuery()!=null||u.getFragment()!=null)throw new FileNotFoundException();
        synchronized(OpenAttachmentProvider.class){Entry e=entries.get(u.getPathSegments().get(0));if(e==null||!e.uri.equals(u)||!live(e))throw new FileNotFoundException();return e;}
    }
    public String getType(Uri u){try{return lookup(u).mime;}catch(Exception e){return null;}}
    public Cursor query(Uri u,String[] p,String s,String[] args,String sort){
        try{Entry e=lookup(u);String[] cols=p==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:p;MatrixCursor c=new MatrixCursor(cols);Object[] row=new Object[cols.length];for(int i=0;i<cols.length;i++)row[i]=OpenableColumns.DISPLAY_NAME.equals(cols[i])?e.name:OpenableColumns.SIZE.equals(cols[i])?e.meta.size:null;c.addRow(row);return c;}catch(Exception e){return null;}
    }
    public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(!"r".equals(mode))throw new FileNotFoundException();Entry e=lookup(uri);Handler handler;
        synchronized(OpenAttachmentProvider.class){
            if(!live(e)||descriptors>=24||e.opens>=8)throw new FileNotFoundException();
            if(callbacks==null){HandlerThread t=new HandlerThread("YapOn-attachment");t.start();callbacks=new Handler(t.getLooper());}
            handler=callbacks;descriptors++;e.opens++;
        }
        SeekableBlobReader reader=new SeekableBlobReader(e.blobs,e.meta,()->live(e));
        ProxyFileDescriptorCallback callback=new ProxyFileDescriptorCallback(){
            private boolean released;
            public long onGetSize()throws ErrnoException{try{return reader.size();}catch(IOException ex){throw new ErrnoException("size",OsConstants.EIO);}}
            public int onRead(long offset,int size,byte[] data)throws ErrnoException{try{return reader.read(offset,size,data);}catch(IOException ex){throw new ErrnoException("read",OsConstants.EIO);}}
            public void onRelease(){synchronized(this){if(released)return;released=true;}reader.close();synchronized(OpenAttachmentProvider.class){descriptors--;e.opens--;}}
        };
        try{return getContext().getSystemService(StorageManager.class).openProxyFileDescriptor(ParcelFileDescriptor.MODE_READ_ONLY,callback,handler);}
        catch(Exception ex){callback.onRelease();throw new FileNotFoundException("Attachment unavailable");}
    }
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
