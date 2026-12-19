package com.ferra.directchat;
import java.math.BigInteger;
import java.util.Locale;
final class Alias {
    static String shortCode(String full){
        try {
            byte[] pk=SignalCrypto.parseCode(full);
            BigInteger n=new BigInteger(1,SignalCrypto.sha(pk)).mod(BigInteger.TEN.pow(16));
            String digits=String.format(Locale.ROOT,"%016d",n);
            return digits.substring(0,4)+"-"+digits.substring(4,8)+"-"+digits.substring(8,12)+"-"+digits.substring(12,16);
        }catch(Exception e){throw new IllegalArgumentException("Codice non valido",e);}
    }
    static String name(String input){
        String s=input.trim();
        if(s.isEmpty()||s.length()>60||SignalCrypto.bytes(s).length>180||s.codePoints().anyMatch(c->Character.isISOControl(c)||Character.getType(c)==Character.FORMAT))
            throw new IllegalArgumentException("Inserisci un nome valido (1–60 caratteri)");
        return s;
    }
}
