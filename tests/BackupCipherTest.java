package com.ferra.directchat;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

public class BackupCipherTest {
    private static int checks;
    private static void check(boolean b,String label){if(!b)throw new AssertionError(label);checks++;System.out.println("PASS "+label);}
    private static byte[] encode(byte[] bytes,SecretKey k)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(GZIPOutputStream gzip=new GZIPOutputStream(new BackupCipher.Writer(out,k),65536)){gzip.write(bytes);}
        return out.toByteArray();
    }
    private static byte[] decode(byte[] bytes,SecretKey k)throws Exception{
        try(BackupCipher.Reader cipher=new BackupCipher.Reader(new ByteArrayInputStream(bytes),k);
            GZIPInputStream gzip=new GZIPInputStream(cipher,65536)){
            ByteArrayOutputStream data=new ByteArrayOutputStream();byte[] b=new byte[4096];int n;
            while((n=gzip.read(b))!=-1)data.write(b,0,n);
            cipher.verifyEnd();return data.toByteArray();
        }
    }
    private static boolean rejects(byte[] bytes,SecretKey k){try{decode(bytes,k);return false;}catch(Exception expected){return true;}}
    public static void main(String[] args)throws Exception{
        byte[] key=new byte[32],wrong=new byte[32];new java.security.SecureRandom().nextBytes(key);wrong[0]=1;
        SecretKey k=new SecretKeySpec(key,"AES"),other=new SecretKeySpec(wrong,"AES");
        byte[] data=new byte[700000];new Random(32).nextBytes(data);
        byte[] a=encode(data,k),b=encode(data,k);
        check(Arrays.equals(data,decode(a,k)),"multi-block compressed encrypted roundtrip");
        check(!Arrays.equals(a,b),"randomized archive");
        check(rejects(a,other),"wrong key rejected");
        byte[] corrupted=a.clone();corrupted[100]^=1;check(rejects(corrupted,k),"ciphertext tampering rejected");
        corrupted=a.clone();corrupted[12]^=1;check(rejects(corrupted,k),"archive header tampering rejected");
        check(rejects(Arrays.copyOf(a,a.length-1),k),"truncated final record rejected");
        check(rejects(Arrays.copyOf(a,a.length-32),k),"missing final record rejected");
        check(rejects(Arrays.copyOf(a,a.length+1),k),"trailing bytes rejected");
        // Swap two equally sized full records. The authenticated sequence must reject.
        int first=24,record=4+12+65536+16;
        corrupted=a.clone();System.arraycopy(a,first+record,corrupted,first,record);System.arraycopy(a,first,corrupted,first+record,record);
        check(rejects(corrupted,k),"reordered records rejected");
        byte[] compressible=new byte[1024*1024];byte[] small=encode(compressible,k);
        check(small.length<4000&&Arrays.equals(compressible,decode(small,k)),"compression before encryption");
        check(Arrays.equals(new byte[0],decode(encode(new byte[0],k),k)),"empty compressed payload");
        TimeZone z=TimeZone.getTimeZone("Europe/Rome");Calendar c=Calendar.getInstance(z);c.clear();c.set(2027,0,1,1,0);long now=c.getTimeInMillis();
        c.set(2026,11,31,23,0);long yesterday=c.getTimeInMillis();check(ChatDates.label(yesterday,now,z).equals("Ieri"),"yesterday across year");
        check(ChatDates.label(now,now,z).equals("Oggi"),"today");
        c.set(2026,11,19,12,0);check(ChatDates.label(c.getTimeInMillis(),now,z).equals("19 dicembre 2026"),"full Italian date");
        check(!ChatDates.sameDay(yesterday,now,z),"local midnight separator");
        System.out.println("TOTAL "+checks+" PASS");
    }
}
