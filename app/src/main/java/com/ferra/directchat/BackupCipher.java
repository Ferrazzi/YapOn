package com.ferra.directchat;

import java.io.*;
import java.nio.ByteBuffer;
import java.security.*;
import java.util.Arrays;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

/** Streaming authenticated container. Each compressed block and the terminal
 * record are independently authenticated, in order, for this archive only. */
final class BackupCipher {
    private static final byte[] MAGIC={'Y','A','P','B','K','3','2',1};
    private static final int BLOCK=65536;
    private static final SecureRandom RNG=new SecureRandom();
    private static byte[] random(int n){byte[] b=new byte[n];RNG.nextBytes(b);return b;}
    private static byte[] aad(byte[] header,long seq,int len){
        return ByteBuffer.allocate(header.length+12).put(header).putLong(seq).putInt(len).array();
    }
    static final class Writer extends OutputStream {
        private final DataOutputStream out;private final SecretKey key;
        private final byte[] header=ByteBuffer.allocate(MAGIC.length+16).put(MAGIC).put(random(16)).array();
        private final byte[] buf=new byte[BLOCK];private int used;private long seq;private boolean closed;
        Writer(OutputStream destination,SecretKey k)throws IOException{out=new DataOutputStream(destination);key=k;out.write(header);}
        private void record(int n)throws IOException{
            try{
                Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
                // Android Keystore generates a fresh unpredictable IV itself.
                c.init(Cipher.ENCRYPT_MODE,key);byte[] iv=c.getIV();if(iv.length!=12)throw new GeneralSecurityException();
                c.updateAAD(aad(header,seq++,n));byte[] encrypted=c.doFinal(buf,0,n);
                out.writeInt(n);out.write(iv);out.write(encrypted);
            }catch(GeneralSecurityException ex){throw new IOException("Cifratura backup non riuscita",ex);}
        }
        @Override public void write(int a)throws IOException{byte[] one={(byte)a};write(one,0,1);}
        @Override public void write(byte[] b,int off,int n)throws IOException{
            if(closed)throw new IOException("Archivio chiuso");
            while(n>0){int k=Math.min(n,BLOCK-used);System.arraycopy(b,off,buf,used,k);used+=k;off+=k;n-=k;if(used==BLOCK){record(used);used=0;}}
        }
        @Override public void close()throws IOException{
            if(closed)return;closed=true;try{if(used>0)record(used);record(0);out.flush();}finally{Arrays.fill(buf,(byte)0);out.close();}
        }
    }
    static final class Reader extends InputStream {
        private final DataInputStream in;private final SecretKey key;private final byte[] header=new byte[MAGIC.length+16];
        private byte[] buf=new byte[0];private int pos;private long seq;private boolean end;
        Reader(InputStream source,SecretKey k)throws IOException{in=new DataInputStream(source);key=k;in.readFully(header);if(!Arrays.equals(MAGIC,Arrays.copyOf(header,MAGIC.length)))throw new IOException("Formato backup non valido");}
        private boolean next()throws IOException{
            if(pos<buf.length)return true;if(end)return false;
            Arrays.fill(buf,(byte)0);int n=in.readInt();if(n<0||n>BLOCK)throw new IOException("Blocco non valido");
            byte[] iv=new byte[12],encrypted=new byte[n+16];in.readFully(iv);in.readFully(encrypted);
            try{Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,iv));c.updateAAD(aad(header,seq++,n));buf=c.doFinal(encrypted);}
            catch(GeneralSecurityException ex){throw new IOException("Backup alterato o appartenente a un'altra installazione",ex);}
            pos=0;if(n==0){if(in.read()!=-1)throw new IOException("Dati dopo la fine del backup");end=true;return false;}return true;
        }
        @Override public int read()throws IOException{return next()?buf[pos++]&255:-1;}
        @Override public int read(byte[] b,int off,int n)throws IOException{if(n==0)return 0;if(!next())return -1;int k=Math.min(n,buf.length-pos);System.arraycopy(buf,pos,b,off,k);pos+=k;return k;}
        void verifyEnd()throws IOException{if(read()!=-1)throw new IOException("Dati compressi residui");if(!end)throw new IOException("Backup incompleto");}
        @Override public void close()throws IOException{Arrays.fill(buf,(byte)0);in.close();}
    }
}
