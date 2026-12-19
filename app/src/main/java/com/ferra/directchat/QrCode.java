package com.ferra.directchat;
import android.graphics.Bitmap;
import android.graphics.Color;
import com.google.zxing.*;
import com.google.zxing.common.*;
import com.google.zxing.qrcode.*;
import java.util.*;
final class QrCode {
    static Bitmap render(String text,int size)throws Exception{BitMatrix m=new QRCodeWriter().encode(text,BarcodeFormat.QR_CODE,size,size,Collections.singletonMap(EncodeHintType.MARGIN,3));int[] px=new int[size*size];for(int y=0;y<size;y++)for(int x=0;x<size;x++)px[y*size+x]=m.get(x,y)?Color.BLACK:Color.WHITE;return Bitmap.createBitmap(px,size,size,Bitmap.Config.ARGB_8888);}
    static Bitmap render(android.content.Context context,String text,int size)throws Exception{
        Map<EncodeHintType,Object> hints=new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.MARGIN,4);
        hints.put(EncodeHintType.ERROR_CORRECTION,com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.H);
        BitMatrix matrix=new QRCodeWriter().encode(text,BarcodeFormat.QR_CODE,size,size,hints);
        int[] pixels=new int[size*size];
        for(int y=0;y<size;y++)for(int x=0;x<size;x++)pixels[y*size+x]=matrix.get(x,y)?Color.BLACK:Color.WHITE;
        Bitmap bitmap=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);bitmap.setPixels(pixels,0,size,0,0,size,size);
        android.graphics.Canvas canvas=new android.graphics.Canvas(bitmap);
        android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        int half=size/12,center=size/2,pad=Math.max(2,size/100);
        paint.setColor(Color.WHITE);
        canvas.drawRoundRect(center-half-pad,center-half-pad,center+half+pad,center+half+pad,pad*2,pad*2,paint);
        android.graphics.drawable.Drawable logo=context.getDrawable(R.drawable.ic_launcher);
        if(logo!=null){logo.setBounds(center-half,center-half,center+half,center+half);logo.draw(canvas);}
        try{if(text.equals(decode(bitmap)))return bitmap;}catch(Exception ignored){}
        bitmap.recycle();
        return Bitmap.createBitmap(pixels,size,size,Bitmap.Config.ARGB_8888);
    }
    static String decode(Bitmap b)throws Exception{int w=b.getWidth(),h=b.getHeight();if(w<1||h<1||(long)w*h>6_000_000)throw new IllegalArgumentException();int[] px=new int[w*h];b.getPixels(px,0,w,0,0,w,h);RGBLuminanceSource source=new RGBLuminanceSource(w,h,px);BinaryBitmap binary=new BinaryBitmap(new HybridBinarizer(source));try{return new QRCodeReader().decode(binary,Collections.singletonMap(DecodeHintType.TRY_HARDER,true)).getText();}catch(ReaderException e){return new QRCodeReader().decode(binary,Collections.singletonMap(DecodeHintType.PURE_BARCODE,true)).getText();}}
}
