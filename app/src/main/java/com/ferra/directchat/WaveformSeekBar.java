package com.ferra.directchat;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.widget.SeekBar;

/** Accessible standard SeekBar interaction with original waveform rendering. */
final class WaveformSeekBar extends SeekBar {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private final int active,rest;private float[] peaks;
    WaveformSeekBar(Context c,int active,int rest){
        super(c);this.active=active;this.rest=rest;setMax(1000);int p=(int)(7*getResources().getDisplayMetrics().density+.5f);setPadding(p,0,p,0);
        setProgressDrawable(new ColorDrawable(Color.TRANSPARENT));GradientDrawable thumb=new GradientDrawable();thumb.setShape(GradientDrawable.OVAL);thumb.setColor(active);thumb.setSize(p*2,p*2);setThumb(thumb);setSplitTrack(false);setContentDescription("Posizione di riproduzione");
    }
    void waveform(float[] p){peaks=p;invalidate();}
    @Override protected synchronized void onDraw(Canvas c){
        float left=getPaddingLeft(),right=getWidth()-getPaddingRight(),center=getHeight()/2f,width=Math.max(1,right-left),progress=getProgress()/1000f;
        paint.setStrokeCap(Paint.Cap.ROUND);
        if(peaks!=null&&peaks.length>0){
            float step=width/peaks.length;paint.setStrokeWidth(Math.max(1,step*.55f));float max=getHeight()*.36f;
            for(int i=0;i<peaks.length;i++){float x=left+(i+.5f)*step,h=Math.max(paint.getStrokeWidth()/2,max*peaks[i]);paint.setColor((i+.5f)/peaks.length<=progress?active:rest);c.drawLine(x,center-h,x,center+h,paint);}
        }else{paint.setStrokeWidth(3*getResources().getDisplayMetrics().density);paint.setColor(rest);c.drawLine(left,center,right,center,paint);paint.setColor(active);c.drawLine(left,center,left+width*progress,center,paint);}
        super.onDraw(c);
    }
}
