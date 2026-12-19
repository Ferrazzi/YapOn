package com.ferra.directchat;
import android.graphics.*;
import android.graphics.drawable.Drawable;
/** A restrained, original triangular mesh behind the conversation. */
final class VeyloWallpaper extends Drawable {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int fill,stroke;
    private final float cell,density;
    VeyloWallpaper(int fill,boolean dark,float density){this.fill=fill;this.stroke=dark?0x183E666A:0x48FFFFFF;this.density=density;cell=74*density;}
    @Override public void draw(Canvas c){
        Rect b=getBounds(); c.save();c.clipRect(b);c.drawColor(fill);
        p.setColor(stroke);p.setStrokeWidth(.8f*density);p.setStyle(Paint.Style.STROKE);
        for(int yi=-1;yi<=b.height()/cell+1;yi++)for(int xi=-1;xi<=b.width()/cell+1;xi++){
            float x=b.left+xi*cell+(yi%2==0?0:cell*.5f),y=b.top+yi*cell;
            c.drawLine(x,y,x+cell,y,p);c.drawLine(x,y,x+cell*.5f,y+cell,p);c.drawLine(x+cell,y,x+cell*.5f,y+cell,p);
            if((xi+yi)%3==0)c.drawLine(x,y,x+cell*.5f,y+cell*.5f,p);
        } c.restore();
    }
    @Override public void setAlpha(int a){}
    @Override public void setColorFilter(ColorFilter f){}
    @Override public int getOpacity(){return PixelFormat.OPAQUE;}
}
