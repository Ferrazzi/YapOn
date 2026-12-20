package com.ferra.directchat;
import android.content.Context;
import android.graphics.*;
import android.view.View;
/** Small original line icons, scaled to Android density. */
final class Glyph extends View {
    private String kind;private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    Glyph(Context c,String kind,int color){super(c);this.kind=kind;p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.9f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);}
    void setKind(String kind){if(!this.kind.equals(kind)){this.kind=kind;invalidate();}}
    void setInk(int color){p.setColor(color);invalidate();}
    private void path(Canvas c,float... xy){Path a=new Path();a.moveTo(xy[0],xy[1]);for(int i=2;i<xy.length;i+=2)a.lineTo(xy[i],xy[i+1]);c.drawPath(a,p);}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float size=Math.min(getWidth(),getHeight())*.57f,scale=size/24f;c.save();c.translate((getWidth()-size)/2,(getHeight()-size)/2);c.scale(scale,scale);
        switch(kind){
            case "settings":
                c.drawCircle(12,12,3.2f,p);
                path(c,9,3,15,3,15.8f,6.1f,18.3f,7.5f,21,6.8f,22.7f,9.7f,20.6f,12,20.6f,14,22,16.3f,20.1f,19.1f,17.2f,18.4f,15,20,14.4f,22,9.6f,22,9,20,6.8f,18.4f,3.9f,19.1f,2,16.3f,3.4f,14,3.4f,12,1.3f,9.7f,3,6.8f,5.7f,7.5f,8.2f,6.1f,9,3);break;
            case "inbox":path(c,3,11,6,4,18,4,21,11,21,21,3,21,3,11);path(c,3,11,8,11,9,15,15,15,16,11,21,11);break;
            case "person_add":c.drawCircle(9,7,3.5f,p);c.drawArc(1,12,17,25,180,180,false,p);path(c,19,6,19,14);path(c,15,10,23,10);break;
            case "person_remove":c.drawCircle(9,7,3.5f,p);c.drawArc(1,12,17,25,180,180,false,p);path(c,15,10,23,10);break;
            case "smile":c.drawCircle(12,12,9.5f,p);c.drawPoint(8,9,p);c.drawPoint(16,9,p);c.drawArc(7,8,17,17,18,144,false,p);break;
            case "download":path(c,12,3,12,15,7,10);path(c,12,15,17,10);path(c,3,16,3,21,21,21,21,16);break;
            case "exit":path(c,9,3,3,3,3,21,9,21);path(c,9,12,22,12,17,7);path(c,22,12,17,17);break;
            case "copy":c.drawRoundRect(7,7,21,21,2,2,p);path(c,17,7,17,3,3,3,3,17,7,17);break;
            case "forward":path(c,13,4,22,12,13,20,13,15);path(c,13,15,8,15,3,19,3,12,6,9,13,9,13,4);break;
            case "back":path(c,13,5,6,12,13,19);path(c,6,12,21,12);break;
            case "plus":path(c,12,5,12,19);path(c,5,12,19,12);break;
            case "more":p.setStyle(Paint.Style.FILL);for(int y=5;y<=19;y+=7)c.drawCircle(12,y,1.7f,p);p.setStyle(Paint.Style.STROKE);break;
            case "search":c.drawCircle(10,10,6.1f,p);path(c,14.6f,14.6f,21,21);break;
            case "compose_send":
                // YapOn's original forward-arrow mark, heavier and balanced.
                p.setStyle(Paint.Style.FILL);Path arrow=new Path();arrow.moveTo(3.2f,4.2f);arrow.quadTo(2.4f,3.8f,3,5.1f);arrow.lineTo(6.6f,11.1f);arrow.lineTo(15.7f,12);arrow.lineTo(6.6f,12.9f);arrow.lineTo(3,18.9f);arrow.quadTo(2.4f,20.2f,3.2f,19.8f);arrow.lineTo(21.3f,12.9f);arrow.quadTo(23.1f,12,21.3f,11.1f);arrow.close();c.drawPath(arrow,p);p.setStyle(Paint.Style.STROKE);break;
            case "compose_mic":
                p.setStyle(Paint.Style.FILL);c.drawRoundRect(8.1f,2.1f,15.9f,15.1f,3.9f,3.9f,p);p.setStyle(Paint.Style.STROKE);c.drawArc(4.5f,5.2f,19.5f,19.5f,0,180,false,p);path(c,12,19.5f,12,22);path(c,8.5f,22,15.5f,22);break;
            case "compose_video":
                p.setStyle(Paint.Style.FILL);c.drawRoundRect(2.5f,5,16,19,3.5f,3.5f,p);Path cam=new Path();cam.moveTo(17,9);cam.lineTo(21.7f,6.6f);cam.quadTo(22.7f,6,22.7f,7.3f);cam.lineTo(22.7f,16.7f);cam.quadTo(22.7f,18,21.7f,17.4f);cam.lineTo(17,15);cam.close();c.drawPath(cam,p);p.setStyle(Paint.Style.STROKE);break;
            case "compose_emoji":
                c.drawCircle(12,12,9.1f,p);p.setStyle(Paint.Style.FILL);c.drawCircle(8.5f,9.2f,1.15f,p);c.drawCircle(15.5f,9.2f,1.15f,p);p.setStyle(Paint.Style.STROKE);c.drawArc(7.5f,9.5f,16.5f,16.9f,18,144,false,p);break;
            case "compose_keyboard":
                c.drawRoundRect(2,5,22,19,3,3,p);p.setStyle(Paint.Style.FILL);for(int y=9;y<=12;y+=3)for(int x=6;x<=18;x+=4)c.drawRoundRect(x-.65f,y-.65f,x+.65f,y+.65f,.4f,.4f,p);c.drawRoundRect(7,15,17,16.5f,.7f,.7f,p);p.setStyle(Paint.Style.STROKE);break;
            case "compose_attach":
                Path pin=new Path();pin.moveTo(7,15.4f);pin.lineTo(15.1f,7.2f);pin.cubicTo(18.9f,3.4f,22.4f,8.3f,19,11.7f);pin.lineTo(11.9f,19);pin.cubicTo(6,24.8f,.3f,17.5f,5.4f,12.3f);pin.lineTo(13.4f,4.3f);c.drawPath(pin,p);break;
            case "compose_delete":
                path(c,2,12,8,5,21,5,21,19,8,19,2,12);path(c,11,9,17,15);path(c,17,9,11,15);break;
            case "send":path(c,3,4,22,12,3,20,6,12,3,4);path(c,6,12,22,12);break;
            case "chat":c.drawRoundRect(3,3,21,18,4,4,p);path(c,8,18,5,22,5,17);path(c,8,8,16,8);path(c,8,12,14,12);break;
            case "contacts":c.drawCircle(9,8,3.5f,p);c.drawArc(2,12,16,24,180,180,false,p);c.drawArc(14,3,21,11,-85,170,false,p);c.drawArc(14,12,24,24,220,140,false,p);break;
            case "profile":c.drawCircle(12,7,4,p);c.drawArc(3,13,21,26,180,180,false,p);break;
            case "attach":c.drawArc(6,2,18,22,-90,270,false,p);c.drawArc(9,5,15,19,-90,260,false,p);break;
            case "camera":c.drawRoundRect(2,6,22,20,3,3,p);path(c,7,6,9,3,15,3,17,6);c.drawCircle(12,13,4,p);break;
            case "image":c.drawRoundRect(3,3,21,21,3,3,p);c.drawCircle(8,8,2,p);path(c,4,18,10,12,14,16,18,10,21,14);break;
            case "file":path(c,5,2,14,2,20,8,20,22,5,22,5,2);path(c,14,2,14,8,20,8);path(c,8,13,17,13);path(c,8,17,17,17);break;
            case "audio":path(c,9,18,9,4,20,2,20,16);path(c,9,8,20,6);c.drawOval(3,16,9,21,p);c.drawOval(14,14,20,19,p);break;
            case "mic":c.drawRoundRect(8,2,16,15,4,4,p);c.drawArc(5,5,19,19,0,180,false,p);path(c,12,19,12,23);path(c,8,23,16,23);break;
            case "location":path(c,12,22,5,12);c.drawArc(4,2,20,18,155,230,false,p);path(c,19,12,12,22);c.drawCircle(12,10,3,p);break;
            case "qr":c.drawRect(3,3,9,9,p);c.drawRect(15,3,21,9,p);c.drawRect(3,15,9,21,p);path(c,15,14,15,18,18,18,18,21,21,21,21,15);path(c,12,12,12,9);path(c,12,21,12,18);break;
            case "link":c.drawRoundRect(2,7,13,16,4,4,p);c.drawRoundRect(11,7,22,16,4,4,p);path(c,8,12,16,12);break;
            case "refresh":c.drawArc(4,4,20,20,35,295,false,p);path(c,20,4,20,10,14,10);break;
            case "share":c.drawCircle(5,12,2.7f,p);c.drawCircle(19,5,2.7f,p);c.drawCircle(19,19,2.7f,p);path(c,7,11,16,6);path(c,7,13,16,18);break;
            case "edit":path(c,4,20,5,14,17,2,22,7,10,19,4,20);path(c,14,5,19,10);break;
            case "chevron":path(c,9,5,16,12,9,19);break;
            case "globe":c.drawCircle(12,12,9,p);c.drawOval(8,3,16,21,p);path(c,3,12,21,12);break;
            case "lock":c.drawRoundRect(4,10,20,22,3,3,p);c.drawArc(7,2,17,14,180,180,false,p);path(c,12,15,12,18);break;
            case "trash":path(c,3,6,21,6);path(c,5,6,7,22,17,22,19,6);path(c,9,6,9,3,15,3,15,6);path(c,10,10,10,18);path(c,14,10,14,18);break;
            case "info":c.drawCircle(12,12,9,p);path(c,12,11,12,17);c.drawPoint(12,7,p);break;
            case "play":p.setStyle(Paint.Style.FILL);Path tri=new Path();tri.moveTo(8,4);tri.lineTo(21,12);tri.lineTo(8,20);tri.close();c.drawPath(tri,p);p.setStyle(Paint.Style.STROKE);break;
            case "pause":path(c,9,5,9,19);path(c,16,5,16,19);break;
            case "stop":c.drawRoundRect(6,6,18,18,2,2,p);break;
            case "shield":path(c,12,2,21,6,20,14,16,19,12,22,8,19,4,14,3,6,12,2);path(c,8,12,11,15,16,9);break;
            case "phone":{
                Path ph=new Path();ph.moveTo(9.2f,2.8f);ph.lineTo(6.5f,2.8f);ph.cubicTo(4.8f,2.8f,3.5f,4.8f,4.2f,7.5f);ph.cubicTo(5.6f,12.5f,8.5f,16.2f,12,18.5f);ph.cubicTo(15.5f,20.8f,18.5f,21.5f,20.2f,20f);ph.lineTo(21.2f,17.5f);ph.cubicTo(21.5f,17,21.3f,16.3f,20.8f,16f);ph.lineTo(17.2f,14.2f);ph.cubicTo(16.7f,13.9f,16,14,15.6f,14.5f);ph.lineTo(14.5f,15.8f);ph.cubicTo(13,15,11.5f,13.8f,10.2f,12.2f);ph.lineTo(11.5f,10.8f);ph.cubicTo(11.9f,10.3f,11.8f,9.6f,11.3f,9.2f);ph.lineTo(9.2f,5f);ph.cubicTo(8.8f,4.5f,8.1f,4.3f,7.5f,4.6f);
                c.drawPath(ph,p);break;}
            case "videocam":{
                c.drawRoundRect(2.5f,6,15.5f,18,2.5f,2.5f,p);
                Path vp=new Path();vp.moveTo(15.5f,10);vp.lineTo(20.5f,6.5f);vp.cubicTo(21.2f,6,22,6.5f,22,7.3f);vp.lineTo(22,16.7f);vp.cubicTo(22,17.5f,21.2f,18,20.5f,17.5f);vp.lineTo(15.5f,14);
                c.drawPath(vp,p);break;}
            case "call_end":{
                Path ce=new Path();ce.moveTo(3,13.5f);ce.cubicTo(3,11.5f,5,9.5f,8.5f,8.5f);ce.lineTo(8.5f,11);ce.cubicTo(8.5f,11.5f,8,12,7.5f,12);ce.lineTo(5.5f,12);ce.cubicTo(5,12,4.5f,12.5f,4.5f,13);
                ce.moveTo(21,13.5f);ce.cubicTo(21,11.5f,19,9.5f,15.5f,8.5f);ce.lineTo(15.5f,11);ce.cubicTo(15.5f,11.5f,16,12,16.5f,12);ce.lineTo(18.5f,12);ce.cubicTo(19,12,19.5f,12.5f,19.5f,13);
                c.drawPath(ce,p);path(c,8.5f,8.5f,12,7.5f,15.5f,8.5f);
                p.setStyle(Paint.Style.FILL);c.drawCircle(12,16,1.6f,p);p.setStyle(Paint.Style.STROKE);break;}
            case "mic_off":{
                c.drawRoundRect(8.5f,2.5f,15.5f,14,3.5f,3.5f,p);
                c.drawArc(5,5.5f,19,19,10,160,false,p);path(c,12,19,12,22);path(c,8.5f,22,15.5f,22);
                path(c,4,20,20,4);break;}
            case "speaker":{
                Path sp=new Path();sp.moveTo(3,9);sp.lineTo(7,9);sp.lineTo(12,5);sp.lineTo(12,19);sp.lineTo(7,15);sp.lineTo(3,15);sp.close();c.drawPath(sp,p);
                c.drawArc(13,8,19,16,315,90,false,p);
                c.drawArc(12,5,22,19,320,80,false,p);break;}
            case "switch_camera":{
                c.drawRoundRect(2.5f,6,21.5f,20,2.5f,2.5f,p);path(c,8,6,9.5f,3,14.5f,3,16,6);
                c.drawCircle(12,13,3.5f,p);
                path(c,7,10,10,7);path(c,10,7,13,10);
                path(c,17,16,14,19);path(c,14,19,11,16);break;}
            case "arrow_down":path(c,12,5,12,19,7,14);path(c,12,19,17,14);break;
            case "timer":c.drawCircle(12,13,8.5f,p);path(c,12,13,12,8);path(c,12,13,16,13);path(c,10,3,14,3);path(c,19,6,21,8);break;
            case "shortcut":path(c,3,3,3,15,12,21,21,15,21,3,3,3);path(c,12,8,12,15);path(c,9,11,12,8,15,11);break;
        }c.restore();
    }
}
