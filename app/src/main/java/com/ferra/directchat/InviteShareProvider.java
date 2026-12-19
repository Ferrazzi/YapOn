package com.ferra.directchat;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import java.io.*;
/** Read-only, temporary URI grants to one randomly named generated QR. */
public final class InviteShareProvider extends ContentProvider {
    public boolean onCreate(){return true;}
    static File dir(Context c){File d=new File(c.getCacheDir(),"invite-qr");d.mkdirs();return d;}
    static void prune(Context c){File[] files=dir(c).listFiles();if(files!=null)for(File f:files)if(System.currentTimeMillis()-f.lastModified()>3600000L)f.delete();}
    private File file(Uri u)throws FileNotFoundException{
        try{
            if(!"content".equals(u.getScheme())||!(getContext().getPackageName()+".invite").equals(u.getAuthority())||u.getPathSegments().size()!=1||u.getQuery()!=null||u.getFragment()!=null)throw new IOException();
            String n=u.getLastPathSegment();if(n==null||!n.matches("[0-9a-f-]{36}\\.png"))throw new IOException();
            File root=dir(getContext()).getCanonicalFile(),f=new File(root,n).getCanonicalFile();
            if(!root.equals(f.getParentFile())||!f.isFile()||System.currentTimeMillis()-f.lastModified()>3600000L)throw new IOException();
            return f;
        }catch(Exception e){throw new FileNotFoundException();}
    }
    public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{if(!"r".equals(mode))throw new FileNotFoundException();return ParcelFileDescriptor.open(file(u),ParcelFileDescriptor.MODE_READ_ONLY);}
    public Cursor query(Uri u,String[] p,String s,String[] a,String sort){try{File f=file(u);String[] cols=p==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:p;MatrixCursor c=new MatrixCursor(cols);Object[] v=new Object[cols.length];for(int i=0;i<cols.length;i++)v[i]=OpenableColumns.DISPLAY_NAME.equals(cols[i])?"Invito_YapOn.png":OpenableColumns.SIZE.equals(cols[i])?f.length():null;c.addRow(v);return c;}catch(Exception e){return null;}}
    public String getType(Uri u){return "image/png";}
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
