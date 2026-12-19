package com.ferra.directchat;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import java.io.*;
/** Only temporarily granted random camera output URI, never an arbitrary path. */
public final class CaptureProvider extends ContentProvider {
    public boolean onCreate(){return true;}
    static File dir(Context c){File d=new File(c.getCacheDir(),"capture");d.mkdirs();return d;}
    private File file(Uri u)throws FileNotFoundException{
        try{if(!"content".equals(u.getScheme())||!u.getAuthority().equals(getContext().getPackageName()+".capture")||u.getPathSegments().size()!=1)throw new IOException();
            String n=u.getLastPathSegment();if(!ComposerPolicy.safeCaptureName(n))throw new IOException();
            File root=dir(getContext()).getCanonicalFile(),f=new File(root,n).getCanonicalFile();
            if(!f.getParentFile().equals(root)||!f.isFile())throw new IOException();return f;
        }catch(Exception e){throw new FileNotFoundException();}
    }
    public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{
        if(!"r".equals(mode)&&!"w".equals(mode)&&!"wt".equals(mode)&&!"rw".equals(mode)&&!"rwt".equals(mode))throw new FileNotFoundException();
        return ParcelFileDescriptor.open(file(u),ParcelFileDescriptor.parseMode(mode));
    }
    public Cursor query(Uri u,String[] p,String s,String[] a,String sort){try{File f=file(u);String[] cols=p==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:p;MatrixCursor c=new MatrixCursor(cols);Object[] v=new Object[cols.length];for(int i=0;i<cols.length;i++)v[i]=OpenableColumns.DISPLAY_NAME.equals(cols[i])?f.getName():OpenableColumns.SIZE.equals(cols[i])?f.length():null;c.addRow(v);return c;}catch(Exception e){return null;}}
    public String getType(Uri u){try{return ComposerPolicy.videoCaptureName(file(u).getName())?"video/mp4":"image/jpeg";}catch(FileNotFoundException e){return null;}}
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
