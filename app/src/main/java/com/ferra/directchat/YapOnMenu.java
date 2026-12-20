package com.ferra.directchat;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;

/** App-owned anchored action menu, including private-window protection. */
final class YapOnMenu {
    private static final class Entry {
        final String icon,title; final Runnable action; final boolean danger;
        Entry(String i,String t,Runnable a,boolean d){icon=i;title=t;action=a;danger=d;}
    }
    private final Activity host;
    private final boolean secure,dark;
    private final int surface,ink,muted,edge,accent,mint,danger,dangerBg;
    private final ArrayList<Entry> entries=new ArrayList<>();
    private Dialog dialog;

    YapOnMenu(Activity host,boolean secure){
        this.host=host;this.secure=secure;dark=VeyloDialogs.dark(host);
        surface=dark?0xff192936:Color.WHITE;ink=dark?0xffEAF2F5:0xff15243C;
        muted=dark?0xffA9BBC4:0xff52656D;edge=dark?0xff30424E:0xffE3E9EA;
        accent=dark?0xff48D2C7:0xff007D81;mint=dark?0xff25464B:0xffE3F5F1;
        danger=dark?0xffFF9390:0xffB32631;dangerBg=dark?0xff48343D:0xffFCEBED;
    }
    YapOnMenu add(String icon,String title,Runnable run){entries.add(new Entry(icon,title,run,false));return this;}
    YapOnMenu sub(String icon,String title,Runnable run){entries.add(new Entry(icon,title+"  ▸",run,false));return this;}
    YapOnMenu danger(String icon,String title,Runnable run){entries.add(new Entry(icon,title,run,true));return this;}
    YapOnMenu divider(){if(!entries.isEmpty()&&entries.get(entries.size()-1)!=null)entries.add(null);return this;}
    void dismiss(){Dialog d=dialog;dialog=null;if(d!=null&&d.isShowing())d.dismiss();}
    private int dp(float x){return Math.round(x*host.getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    private LinearLayout item(Entry entry){
        LinearLayout row=new LinearLayout(host){
            @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info){
                super.onInitializeAccessibilityNodeInfo(info);info.setClassName("android.widget.Button");
            }
        };
        row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(52));row.setPadding(dp(9),dp(8),dp(11),dp(8));
        Glyph icon=new Glyph(host,entry.icon,entry.danger?danger:accent);
        icon.setBackground(shape(entry.danger?dangerBg:mint,11));icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(icon,new LinearLayout.LayoutParams(dp(36),dp(36)));
        TextView title=new TextView(host);title.setText(entry.title);title.setTextSize(15);
        title.setTextColor(entry.danger?danger:ink);title.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams textParams=new LinearLayout.LayoutParams(0,-2,1);textParams.setMarginStart(dp(12));row.addView(title,textParams);
        int highlight=entry.danger?(dark?0x33FF9390:0x20B32631):(dark?0x3348D2C7:0x18007D81);
        GradientDrawable idle=shape(Color.TRANSPARENT,12);
        android.graphics.drawable.StateListDrawable background=new android.graphics.drawable.StateListDrawable();
        background.addState(new int[]{android.R.attr.state_focused},shape(highlight,12));background.addState(new int[]{},idle);
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(highlight),background,shape(Color.WHITE,12)));
        row.setContentDescription(entry.title);row.setFocusable(true);row.setFilterTouchesWhenObscured(true);
        row.setOnClickListener(v->{if(dialog==null||!dialog.isShowing()||host.isFinishing()||host.isDestroyed())return;dismiss();entry.action.run();});
        return row;
    }
    void show(View anchor){
        if(entries.isEmpty()||anchor==null||!anchor.isAttachedToWindow()||host.isFinishing()||host.isDestroyed())return;
        dismiss();
        Rect visible=new Rect();anchor.getWindowVisibleDisplayFrame(visible);
        int[] anchorScreen=new int[2];anchor.getLocationOnScreen(anchorScreen);
        final Rect trigger=new Rect(anchorScreen[0],anchorScreen[1],anchorScreen[0]+anchor.getWidth(),anchorScreen[1]+anchor.getHeight());
        final boolean rtl=anchor.getLayoutDirection()==View.LAYOUT_DIRECTION_RTL;
        Dialog d=new Dialog(host,dark?R.style.YapOnMenuDark:R.style.YapOnMenuLight);dialog=d;
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);d.setCancelable(true);d.setCanceledOnTouchOutside(true);
        Window w=d.getWindow();if(w==null){dialog=null;return;}
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        if(secure)w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        // Keep the existing composer/IME untouched while an action menu is displayed.
        w.addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_UNCHANGED|WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
        FrameLayout layer=new FrameLayout(host);layer.setClipChildren(false);layer.setClipToPadding(false);
        layer.setBackgroundColor(dark?0x17000000:0x0C132C34);
        layer.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        layer.setOnClickListener(v->dismiss());
        FrameLayout card=new FrameLayout(host);
        GradientDrawable outline=shape(surface,18);outline.setStroke(dp(1),edge);card.setBackground(outline);
        card.setElevation(dp(9));card.setClipToOutline(true);card.setClickable(true);card.setVisibility(View.INVISIBLE);
        LinearLayout rows=new LinearLayout(host);rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(dp(6),dp(6),dp(6),dp(6));
        for(Entry entry:entries){
            if(entry==null){
                View line=new View(host);line.setBackgroundColor(edge);
                LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(1));p.setMargins(dp(10),dp(5),dp(10),dp(5));rows.addView(line,p);
            }else rows.addView(item(entry),new LinearLayout.LayoutParams(-1,-2));
        }
        ScrollView scroll=new ScrollView(host);scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);scroll.addView(rows,new ScrollView.LayoutParams(-1,-2));
        card.addView(scroll,new FrameLayout.LayoutParams(-1,-1));layer.addView(card,new FrameLayout.LayoutParams(1,1));
        layer.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,orr,ob)->{
            if(dialog!=d||r<=l||b<=t)return;
            int[] loc=new int[2];layer.getLocationOnScreen(loc);
            // Intersect the actual overlay with the activity's visible frame captured before opening.
            int vl=Math.max(0,visible.left-loc[0]),vt=Math.max(0,visible.top-loc[1]);
            int vr=Math.min(layer.getWidth(),visible.right-loc[0]),vb=Math.min(layer.getHeight(),visible.bottom-loc[1]);
            if(vr<=vl||vb<=vt){vl=0;vt=0;vr=layer.getWidth();vb=layer.getHeight();}
            int width=Math.max(1,Math.min(dp(304),vr-vl-2*dp(12)));
            rows.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
            MenuPlacement p=MenuPlacement.place(vl,vt,vr,vb,trigger.left-loc[0],trigger.top-loc[1],
                    trigger.right-loc[0],trigger.bottom-loc[1],width,rows.getMeasuredHeight(),dp(12),dp(6),dp(112),rtl);
            FrameLayout.LayoutParams current=(FrameLayout.LayoutParams)card.getLayoutParams();
            if(current.width!=p.width||current.height!=p.height||current.leftMargin!=p.left||current.topMargin!=p.top){
                FrameLayout.LayoutParams pos=new FrameLayout.LayoutParams(p.width,p.height,Gravity.TOP|Gravity.LEFT);
                pos.leftMargin=p.left;pos.topMargin=p.top;card.setLayoutParams(pos);
            }
            card.setVisibility(View.VISIBLE);
        });
        d.setContentView(layer,new ViewGroup.LayoutParams(-1,-1));
        View.OnAttachStateChangeListener anchorLife=new View.OnAttachStateChangeListener(){
            @Override public void onViewAttachedToWindow(View v){}
            @Override public void onViewDetachedFromWindow(View v){if(dialog==d)dismiss();}
        };
        anchor.addOnAttachStateChangeListener(anchorLife);
        d.setOnDismissListener(x->{anchor.removeOnAttachStateChangeListener(anchorLife);if(dialog==d)dialog=null;});
        d.show();w.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT);
    }
}
