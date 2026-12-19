package com.ferra.directchat;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
/** Tor v3 addresses: 32-byte Ed25519 public key, two checksum bytes, version 3. */
final class OnionId {
    private static final String B32="abcdefghijklmnopqrstuvwxyz234567";
    static String host(String id){return validate(id)+".onion";}
    static String validate(String id){
        if(id==null||!id.matches("[a-z2-7]{56}"))throw new IllegalArgumentException("Indirizzo Onion v3 non valido");
        byte[] raw=decode(id);if(raw.length!=35||raw[34]!=3)throw new IllegalArgumentException("Versione Onion non valida");
        byte[] ck=checksum(Arrays.copyOf(raw,32));
        if(raw[32]!=ck[0]||raw[33]!=ck[1])throw new IllegalArgumentException("Checksum Onion non valido");return id;
    }
    static String fromPublic(byte[] pub){if(pub.length!=32)throw new IllegalArgumentException();byte[] raw=Arrays.copyOf(pub,35),ck=checksum(pub);raw[32]=ck[0];raw[33]=ck[1];raw[34]=3;return encode(raw);}
    private static byte[] checksum(byte[] pub){byte[] prefix=".onion checksum".getBytes(StandardCharsets.US_ASCII);byte[] b=new byte[prefix.length+33];System.arraycopy(prefix,0,b,0,prefix.length);System.arraycopy(pub,0,b,prefix.length,32);b[b.length-1]=3;return sha3(b);}
    static byte[] decode(String s){byte[] r=new byte[s.length()*5/8];int bits=0,v=0,i=0;for(char c:s.toCharArray()){int x=B32.indexOf(c);if(x<0)throw new IllegalArgumentException();v=(v<<5)|x;bits+=5;if(bits>=8){bits-=8;r[i++]=(byte)(v>>bits);}}return r;}
    static String encode(byte[] bytes){int bits=0,v=0;StringBuilder s=new StringBuilder();for(byte b:bytes){v=(v<<8)|(b&255);bits+=8;while(bits>=5){bits-=5;s.append(B32.charAt((v>>bits)&31));}}if(bits>0)s.append(B32.charAt((v<<(5-bits))&31));return s.toString();}
    // FIPS 202 SHA3-256, portable fallback on older Android providers.
    static byte[] sha3(byte[] data){try{return MessageDigest.getInstance("SHA3-256").digest(data);}catch(GeneralSecurityException e){return sha3Portable(data);}}
    static byte[] sha3Portable(byte[] data){
        long[] a=new long[25];int rate=136,off=0;
        while(data.length-off>=rate){for(int i=0;i<rate;i++)a[i/8]^=(long)(data[off+i]&255)<<(8*(i%8));permute(a);off+=rate;}
        int remain=data.length-off;for(int i=0;i<remain;i++)a[i/8]^=(long)(data[off+i]&255)<<(8*(i%8));a[remain/8]^=6L<<(8*(remain%8));a[(rate-1)/8]^=0x80L<<(8*((rate-1)%8));permute(a);
        byte[] result=new byte[32];for(int i=0;i<32;i++)result[i]=(byte)(a[i/8]>>(8*(i%8)));return result;
    }
    private static final long[] RC={0x1L,0x8082L,0x800000000000808aL,0x8000000080008000L,0x808bL,0x80000001L,0x8000000080008081L,0x8000000000008009L,0x8aL,0x88L,0x80008009L,0x8000000aL,0x8000808bL,0x800000000000008bL,0x8000000000008089L,0x8000000000008003L,0x8000000000008002L,0x8000000000000080L,0x800aL,0x800000008000000aL,0x8000000080008081L,0x8000000000008080L,0x80000001L,0x8000000080008008L};
    private static final int[] ROT={0,1,62,28,27,36,44,6,55,20,3,10,43,25,39,41,45,15,21,8,18,2,61,56,14};
    private static void permute(long[] a){long[] c=new long[5],d=new long[5],b=new long[25];for(long rc:RC){for(int x=0;x<5;x++)c[x]=a[x]^a[x+5]^a[x+10]^a[x+15]^a[x+20];for(int x=0;x<5;x++)d[x]=c[(x+4)%5]^Long.rotateLeft(c[(x+1)%5],1);for(int y=0;y<5;y++)for(int x=0;x<5;x++)a[x+5*y]^=d[x];for(int y=0;y<5;y++)for(int x=0;x<5;x++)b[y+5*((2*x+3*y)%5)]=Long.rotateLeft(a[x+5*y],ROT[x+5*y]);for(int y=0;y<5;y++)for(int x=0;x<5;x++)a[x+5*y]=b[x+5*y]^((~b[(x+1)%5+5*y])&b[(x+2)%5+5*y]);a[0]^=rc;}}
}
