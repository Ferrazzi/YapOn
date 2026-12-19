package com.ferra.directchat;

import android.graphics.*;
import android.media.ExifInterface;
import java.io.*;

/** Normalize all eight EXIF orientations before compressing without metadata. */
final class PhotoOrientation {
    static int read(InputStream in){try{return in==null?1:new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);}catch(Exception e){return 1;}}
    static Bitmap apply(Bitmap b,int orientation){
        Matrix m=new Matrix();
        switch(orientation){
            case 2:m.setScale(-1,1);break;
            case 3:m.setRotate(180);break;
            case 4:m.setScale(1,-1);break;
            case 5:m.setRotate(90);m.postScale(-1,1);break;
            case 6:m.setRotate(90);break;
            case 7:m.setRotate(270);m.postScale(-1,1);break;
            case 8:m.setRotate(270);break;
            default:return b;
        }
        return Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);
    }
}
