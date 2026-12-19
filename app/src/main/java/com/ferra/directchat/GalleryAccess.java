package com.ferra.directchat;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.provider.MediaStore;
import android.util.Size;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** Only local MediaStore images. No upload, filesystem enumeration or persistent thumbnail cache. */
final class GalleryAccess {
    static final int NONE=0, PARTIAL=1, FULL=2;
    static final int RECENT_LIMIT=300, MAX_SELECTION=10;
    private static final Uri IMAGES=MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
    private GalleryAccess(){}

    private static boolean granted(Context c,String permission){return c.checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;}
    static int access(Context c) {
        if(Build.VERSION.SDK_INT>=33){
            if(granted(c,Manifest.permission.READ_MEDIA_IMAGES))return FULL;
            if(Build.VERSION.SDK_INT>=34&&granted(c,Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED))return PARTIAL;
            return NONE;
        }
        return granted(c,Manifest.permission.READ_EXTERNAL_STORAGE)?FULL:NONE;
    }
    static String[] permissions(){
        if(Build.VERSION.SDK_INT>=34)return new String[]{Manifest.permission.READ_MEDIA_IMAGES,Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED};
        if(Build.VERSION.SDK_INT>=33)return new String[]{Manifest.permission.READ_MEDIA_IMAGES};
        return new String[]{Manifest.permission.READ_EXTERNAL_STORAGE};
    }

    static List<Uri> recent(Context c,CancellationSignal cancel) {
        if(access(c)==NONE)throw new SecurityException("Gallery not authorized");
        GalleryRecent sorted=new GalleryRecent(RECENT_LIMIT,System.currentTimeMillis());
        String[] columns={MediaStore.Images.Media._ID,MediaStore.Images.Media.DATE_TAKEN,MediaStore.Images.Media.DATE_ADDED,MediaStore.Images.Media.DATE_MODIFIED};
        // A provider can ignore structured sort arguments. Select newest locally, with bounded memory.
        try(Cursor cursor=c.getContentResolver().query(IMAGES,columns,null,null,null,cancel)){
            if(cursor!=null)while(cursor.moveToNext()){cancel.throwIfCanceled();sorted.add(cursor.getLong(0),cursor.getLong(1),cursor.getLong(2),cursor.getLong(3));}
        }
        List<Uri> result=new ArrayList<>();
        for(long id:sorted.ids())result.add(ContentUris.withAppendedId(IMAGES,id));
        return result;
    }
    static boolean isLocalImage(Uri u){
        if(u==null||!"content".equals(u.getScheme())||!IMAGES.getAuthority().equals(u.getAuthority()))return false;
        List<String> root=IMAGES.getPathSegments(),segments=u.getPathSegments();
        if(segments.size()!=root.size()+1||!segments.subList(0,root.size()).equals(root))return false;
        try{return Long.parseLong(segments.get(segments.size()-1))>0;}catch(NumberFormatException e){return false;}
    }
    static Bitmap thumbnail(Context c,Uri uri,int target) throws Exception {
        if(!isLocalImage(uri)||access(c)==NONE)return null;
        int size=Math.min(320,Math.max(96,target));
        ContentResolver resolver=c.getContentResolver();
        if(Build.VERSION.SDK_INT>=29)return resolver.loadThumbnail(uri,new Size(size,size),null);
        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
        try(InputStream in=resolver.openInputStream(uri)){if(in==null)return null;BitmapFactory.decodeStream(in,null,bounds);}
        if(bounds.outWidth<=0||bounds.outHeight<=0||(long)bounds.outWidth*bounds.outHeight>80_000_000L)return null;
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inSampleSize=1;opts.inPreferredConfig=Bitmap.Config.ARGB_8888;
        while(Math.max(bounds.outWidth,bounds.outHeight)/opts.inSampleSize>size*2)opts.inSampleSize*=2;
        Bitmap bitmap;try(InputStream in=resolver.openInputStream(uri)){bitmap=in==null?null:BitmapFactory.decodeStream(in,null,opts);}
        if(bitmap==null)return null;
        int orientation;try(InputStream in=resolver.openInputStream(uri)){orientation=PhotoOrientation.read(in);}
        Bitmap rotated=PhotoOrientation.apply(bitmap,orientation);if(rotated!=bitmap)bitmap.recycle();return rotated;
    }
}
