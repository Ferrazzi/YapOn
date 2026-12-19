package com.ferra.directchat;

/** Pixel-only layout math for an anchored menu, independently testable without Android. */
final class MenuPlacement {
    final int left,top,width,height;
    private MenuPlacement(int l,int t,int w,int h){left=l;top=t;width=w;height=h;}
    static MenuPlacement place(int left,int top,int right,int bottom,int anchorLeft,int anchorTop,int anchorRight,int anchorBottom,
                               int preferredWidth,int preferredHeight,int margin,int gap,int minUsefulHeight,boolean rtl){
        int l=left+margin,r=Math.max(l+1,right-margin),t=top+margin,b=Math.max(t+1,bottom-margin);
        int width=Math.max(1,Math.min(preferredWidth,r-l)),naturalHeight=Math.max(1,Math.min(preferredHeight,b-t));
        int x=clamp(rtl?anchorLeft:anchorRight-width,l,r-width);
        int belowStart=clamp(anchorBottom+gap,t,b),aboveEnd=clamp(anchorTop-gap,t,b);
        int below=b-belowStart,above=aboveEnd-t;
        if(below>=naturalHeight)return new MenuPlacement(x,belowStart,width,naturalHeight);
        if(above>=naturalHeight)return new MenuPlacement(x,aboveEnd-naturalHeight,width,naturalHeight);
        if(Math.max(above,below)>=Math.min(minUsefulHeight,naturalHeight)){
            if(below>=above)return new MenuPlacement(x,belowStart,width,below);
            return new MenuPlacement(x,aboveEnd-above,width,above);
        }
        // A large row, the IME, or a very small window may leave no usable space beside the anchor.
        // Overlap the anchor rather than showing an unusable one-line menu.
        int y=clamp(anchorBottom+gap,t,b-naturalHeight);
        return new MenuPlacement(x,y,width,naturalHeight);
    }
    private static int clamp(int x,int a,int b){return Math.max(a,Math.min(x,b));}
}
