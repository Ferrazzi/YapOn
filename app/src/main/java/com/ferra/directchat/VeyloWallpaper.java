package com.ferra.directchat;
import android.graphics.*;
import android.graphics.drawable.Drawable;
/** A restrained, original triangular mesh behind the conversation. */
final class VeyloWallpaper extends Drawable {
    static final int STYLE_MESH=0,STYLE_SOLID=1,STYLE_DOTS=2,STYLE_WAVES=3,STYLE_GRADIENT=4;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int fill,stroke,style;
    private final float cell,density;
    VeyloWallpaper(int fill,boolean dark,float density){this(fill,dark,density,STYLE_MESH);}
    VeyloWallpaper(int fill,boolean dark,float density,int style){this.fill=fill;this.stroke=dark?0x183E666A:0x48FFFFFF;this.density=density;cell=74*density;this.style=style;}
    @Override public void draw(Canvas c){
        Rect b=getBounds(); c.save();c.clipRect(b);
        if(style==STYLE_GRADIENT){
            int lighter=blendColor(fill,0xFFFFFFFF,0.25f);
            LinearGradient grad=new LinearGradient(b.left,b.top,b.left,b.bottom,fill,lighter,Shader.TileMode.CLAMP);
            p.setShader(grad);p.setStyle(Paint.Style.FILL);c.drawRect(b,p);p.setShader(null);c.restore();return;
        }
        c.drawColor(fill);
        if(style==STYLE_SOLID){c.restore();return;}
        p.setColor(stroke);p.setStrokeWidth(.8f*density);p.setStyle(Paint.Style.STROKE);
        if(style==STYLE_DOTS){
            p.setStyle(Paint.Style.FILL);float r=2.2f*density;float gap=36*density;
            for(float y=b.top;y<=b.bottom+gap;y+=gap)for(float x=b.left;x<=b.right+gap;x+=gap)c.drawCircle(x+((int)(y/gap)%2==0?0:gap*.5f),y,r,p);
        }else if(style==STYLE_WAVES){
            p.setStrokeWidth(1.2f*density);float gap=42*density;
            for(float y=b.top-gap;y<=b.bottom+gap;y+=gap){
                android.graphics.Path path=new android.graphics.Path();path.moveTo(b.left,y);
                for(float x=b.left;x<=b.right+gap;x+=gap)path.quadTo(x+gap*.25f,y-gap*.3f,x+gap*.5f,y);
                c.drawPath(path,p);
            }
        }else{
            for(int yi=-1;yi<=b.height()/cell+1;yi++)for(int xi=-1;xi<=b.width()/cell+1;xi++){
                float x=b.left+xi*cell+(yi%2==0?0:cell*.5f),y=b.top+yi*cell;
                c.drawLine(x,y,x+cell,y,p);c.drawLine(x,y,x+cell*.5f,y+cell,p);c.drawLine(x+cell,y,x+cell*.5f,y+cell,p);
                if((xi+yi)%3==0)c.drawLine(x,y,x+cell*.5f,y+cell*.5f,p);
            }
        }
        c.restore();
    }
    private static int blendColor(int c1,int c2,float ratio){
        float inv=1f-ratio;return Color.argb(255,(int)(Color.red(c1)*inv+Color.red(c2)*ratio),(int)(Color.green(c1)*inv+Color.green(c2)*ratio),(int)(Color.blue(c1)*inv+Color.blue(c2)*ratio));
    }
    @Override public void setAlpha(int a){}
    @Override public void setColorFilter(ColorFilter f){}
    @Override public int getOpacity(){return PixelFormat.OPAQUE;}
}
