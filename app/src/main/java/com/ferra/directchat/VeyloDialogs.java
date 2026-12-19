package com.ferra.directchat;

import android.app.*;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.view.*;
import android.widget.*;

/** Shared theme for app-owned dialogs; Android system pickers retain their own theme. */
final class VeyloDialogs {
    static boolean dark(Activity a){return (a.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;}
    static AlertDialog.Builder builder(Activity a,boolean secure){
        boolean dark=dark(a);
        return new AlertDialog.Builder(a,dark?R.style.VeyloDialogDark:R.style.VeyloDialogLight){
            @Override public AlertDialog create(){
                AlertDialog d=super.create();
                if(secure&&d.getWindow()!=null)d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
                d.setOnShowListener(x->{
                    Window w=d.getWindow();if(w==null)return;
                    float density=a.getResources().getDisplayMetrics().density;
                    GradientDrawable bg=new GradientDrawable();bg.setColor(dark?0xff192936:Color.WHITE);bg.setCornerRadius(22*density);
                    w.setBackgroundDrawable(new InsetDrawable(bg,(int)(16*density),(int)(8*density),(int)(16*density),(int)(8*density)));
                    for(int which:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEGATIVE,AlertDialog.BUTTON_NEUTRAL}){
                        Button b=d.getButton(which);if(b==null)continue;b.setAllCaps(false);b.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{dark?0xff61717B:0xff9AA9AD,dark?0xff48D2C7:0xff007D81}));b.setFilterTouchesWhenObscured(true);
                    }
                    adjust(w.getDecorView(),dark);
                });
                return d;
            }
        };
    }
    private static void adjust(View v,boolean dark){
        if(v instanceof EditText){EditText e=(EditText)v;e.setTextColor(dark?0xffEAF2F5:0xff15243C);e.setHintTextColor(dark?0xffA9BBC4:0xff52656D);e.setBackgroundTintList(ColorStateList.valueOf(dark?0xff48D2C7:0xff007D81));}
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)adjust(g.getChildAt(i),dark);}
    }
}
