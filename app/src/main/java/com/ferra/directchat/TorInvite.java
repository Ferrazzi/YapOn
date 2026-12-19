package com.ferra.directchat;
import java.util.*;
/** Private capability invitations; public fingerprints are not lookup identifiers. */
final class TorInvite {
    final String onion,pub,code,cap;
    TorInvite(String onion,String pub,String cap){this.onion=OnionId.validate(onion);this.pub=checkedPub(pub);this.code=SignalCrypto.toCode(SignalCrypto.unhex(pub,32));this.cap=checkedCap(cap);}
    static String checkedPub(String pub){SignalCrypto.EC.pubkeyParse(SignalCrypto.compressed(SignalCrypto.unhex(pub,32)));return pub;}
    static String checkedCap(String cap){if(cap==null||(!cap.equals("-")&&!cap.matches("[0-9a-f]{64}")))throw new IllegalArgumentException("Invito non valido");return cap;}
    static String make(SignalCrypto id,String onion,String cap)throws Exception{
        if(cap.equals("-"))throw new IllegalArgumentException();TorInvite i=new TorInvite(onion,id.hex,cap);String body="DC6:"+i.onion+":"+i.pub+":"+i.cap;return body+":"+SignalCrypto.hex(id.sign(SignalCrypto.sha(SignalCrypto.bytes(body))));
    }
    static TorInvite parse(String raw)throws Exception{
        if(raw==null||raw.length()>1024)throw new IllegalArgumentException("Invito non valido");String s=raw.trim();String[] p=s.split(":",-1);
        if(p.length!=5||!p[0].equals("DC6")||p[3].equals("-"))throw new IllegalArgumentException("Inserisci un invito completo DirectChat 0.6");
        TorInvite i=new TorInvite(p[1],p[2],p[3]);String body=String.join(":",Arrays.copyOf(p,4));
        if(!SignalCrypto.verify(SignalCrypto.unhex(p[4],64),SignalCrypto.sha(SignalCrypto.bytes(body)),SignalCrypto.unhex(i.pub,32)))throw new SecurityException("Firma invito non valida");return i;
    }
    static boolean sameCapability(String a,String b){if(a==null||b==null||a.length()!=64||b.length()!=64)return false;return java.security.MessageDigest.isEqual(SignalCrypto.bytes(a),SignalCrypto.bytes(b));}
}
