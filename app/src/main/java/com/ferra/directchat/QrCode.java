package com.ferra.directchat;
import android.graphics.Bitmap;
import android.graphics.Color;
import com.google.zxing.*;
import com.google.zxing.common.*;
import com.google.zxing.qrcode.*;
import java.util.*;
final class QrCode {
    static Bitmap render(String text,int size)throws Exception{BitMatrix m=new QRCodeWriter().encode(text,BarcodeFormat.QR_CODE,size,size,Collections.singletonMap(EncodeHintType.MARGIN,3));int[] px=new int[size*size];for(int y=0;y<size;y++)for(int x=0;x<size;x++)px[y*size+x]=m.get(x,y)?Color.BLACK:Color.WHITE;return Bitmap.createBitmap(px,size,size,Bitmap.Config.ARGB_8888);}
    static String decode(Bitmap b)throws Exception{int w=b.getWidth(),h=b.getHeight();if(w<1||h<1||(long)w*h>6_000_000)throw new IllegalArgumentException();int[] px=new int[w*h];b.getPixels(px,0,w,0,0,w,h);RGBLuminanceSource source=new RGBLuminanceSource(w,h,px);BinaryBitmap binary=new BinaryBitmap(new HybridBinarizer(source));try{return new QRCodeReader().decode(binary,Collections.singletonMap(DecodeHintType.TRY_HARDER,true)).getText();}catch(ReaderException e){return new QRCodeReader().decode(binary,Collections.singletonMap(DecodeHintType.PURE_BARCODE,true)).getText();}}
}
