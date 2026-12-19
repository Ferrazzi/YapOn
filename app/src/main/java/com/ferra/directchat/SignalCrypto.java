package com.ferra.directchat;

import fr.acinq.secp256k1.Secp256k1;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.*;

/** Long-lived app identity and secp256k1 helpers. No network operations. */
final class SignalCrypto {
    
    static final SecureRandom RNG = new SecureRandom();
    static final Secp256k1 EC = Secp256k1.Companion.get();
    final byte[] secret, pub;
    final String hex, code;
    static byte[] random(int n) { byte[] b=new byte[n]; RNG.nextBytes(b); return b; }
    static byte[] generate() {
        byte[] key; do { key=random(32); } while(!EC.secKeyVerify(key)); return key;
    }
    SignalCrypto(byte[] key) {
        if (key.length!=32 || !EC.secKeyVerify(key)) throw new IllegalArgumentException("Chiave non valida");
        byte[] p=EC.pubkeyCreate(key);
        secret=(p[64]&1)==0?key.clone():EC.privKeyNegate(key);
        pub=Arrays.copyOfRange(p,1,33); hex=hex(pub); code=toCode(pub);
    }
    static String hex(byte[] b) { StringBuilder s=new StringBuilder(); for(byte v:b) s.append(String.format(Locale.ROOT,"%02x",v&255)); return s.toString(); }
    static byte[] unhex(String s,int n) {
        if(s.length()!=2*n || !s.matches("[0-9a-f]+")) throw new IllegalArgumentException("Hex non valido");
        byte[] b=new byte[n]; for(int i=0;i<n;i++) b[i]=(byte)Integer.parseInt(s.substring(i*2,i*2+2),16); return b;
    }
    static String toCode(byte[] p) { return String.format(Locale.ROOT,"%078d",new BigInteger(1,p)); }
    static byte[] parseCode(String s) {
        s=s.replaceAll("[\\s-]","");
        if(!s.matches("[0-9]{78}")) throw new IllegalArgumentException("Inserisci il codice di 78 cifre.");
        byte[] raw=new BigInteger(s).toByteArray(), result=new byte[32];
        int offset=raw.length>32 && raw[0]==0?1:0;
        if(raw.length-offset>32) throw new IllegalArgumentException("Codice non valido.");
        System.arraycopy(raw,offset,result,32-(raw.length-offset),raw.length-offset);
        EC.pubkeyParse(compressed(result)); return result;
    }
    static byte[] compressed(byte[] p) { if(p.length!=32)throw new IllegalArgumentException(); byte[] b=new byte[33]; b[0]=2;System.arraycopy(p,0,b,1,32);return b; }
    static byte[] sha(byte[] b) throws GeneralSecurityException { return MessageDigest.getInstance("SHA-256").digest(b); }
    static byte[] bytes(String s){return s.getBytes(StandardCharsets.UTF_8);}
    byte[] sign(byte[] hash){ return EC.signSchnorr(hash,secret,random(32)); }
    static boolean verify(byte[] sig,byte[] hash,byte[] p){return EC.verifySchnorr(sig,hash,p);}
}
