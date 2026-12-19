package com.ferra.directchat;
import java.util.*;
final class CardCodec {
    final String kind,title,detail;final double lat,lon;
    private CardCodec(String k,String t,String d,double lat,double lon){kind=k;title=t;detail=d;this.lat=lat;this.lon=lon;}
    static String contact(String name,String phone){
        String n=FileWire.safeName(name);String p=phone.trim();
        if(!p.matches("[+0-9 ()-]{1,40}"))throw new IllegalArgumentException("Numero non valido");
        return "DC5:C:"+FileWire.b64(n)+":"+FileWire.b64(p);
    }
    static String location(double lat,double lon){if(!Double.isFinite(lat)||!Double.isFinite(lon)||Math.abs(lat)>90||Math.abs(lon)>180)throw new IllegalArgumentException();return String.format(Locale.ROOT,"DC5:L:%.6f:%.6f",lat,lon);}
    static CardCodec parse(String s){
        try{
            if(s==null||s.length()>1024||!s.startsWith("DC5:"))return null;String[] p=s.split(":",-1);if(p.length!=4)return null;
            if(p[1].equals("C")){String n=FileWire.safeName(FileWire.str(p[2])),ph=FileWire.str(p[3]);if(!ph.matches("[+0-9 ()-]{1,40}"))return null;return new CardCodec("CONTACT",n,ph,0,0);}
            if(p[1].equals("L")){double lat=Double.parseDouble(p[2]),lon=Double.parseDouble(p[3]);location(lat,lon);return new CardCodec("LOCATION","Posizione",String.format(Locale.ROOT,"%.6f, %.6f",lat,lon),lat,lon);}
        }catch(Exception ignored){}
        return null;
    }
}
