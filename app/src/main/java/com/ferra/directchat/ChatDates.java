package com.ferra.directchat;
import java.text.SimpleDateFormat;
import java.util.*;
final class ChatDates {
    static boolean sameDay(long a,long b,TimeZone zone){
        Calendar x=Calendar.getInstance(zone),y=Calendar.getInstance(zone);
        x.setTimeInMillis(a);y.setTimeInMillis(b);
        return x.get(Calendar.ERA)==y.get(Calendar.ERA)&&x.get(Calendar.YEAR)==y.get(Calendar.YEAR)&&x.get(Calendar.DAY_OF_YEAR)==y.get(Calendar.DAY_OF_YEAR);
    }
    static String label(long time,long now,TimeZone zone){
        if(sameDay(time,now,zone))return "Oggi";
        Calendar yesterday=Calendar.getInstance(zone);yesterday.setTimeInMillis(now);yesterday.add(Calendar.DAY_OF_YEAR,-1);
        if(sameDay(time,yesterday.getTimeInMillis(),zone))return "Ieri";
        SimpleDateFormat f=new SimpleDateFormat("d MMMM yyyy",Locale.ITALIAN);f.setTimeZone(zone);
        return f.format(new Date(time));
    }
}
