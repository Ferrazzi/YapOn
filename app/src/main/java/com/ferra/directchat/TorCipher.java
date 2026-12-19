package com.ferra.directchat;
import javax.crypto.*;
import javax.crypto.spec.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
/** Additional application AEAD over authenticated onion stream, fresh keys per session.
 * TCP preserves order; strictly monotonic sequence numbers reject all replays within session. */
final class TorCipher {
    private byte[] tx,rx,transcript;private long txSeq,rxSeq;private final byte txDirection,rxDirection;private boolean closed;
    TorCipher(SignalCrypto eph,String other,byte[] transcript,boolean initiator)throws Exception{
        if(transcript.length!=32)throw new IllegalArgumentException();this.transcript=transcript.clone();txDirection=(byte)(initiator?1:2);rxDirection=(byte)(initiator?2:1);
        byte[] shared=SignalCrypto.EC.ecdh(eph.secret,SignalCrypto.compressed(SignalCrypto.unhex(TorInvite.checkedPub(other),32)));
        Mac m=Mac.getInstance("HmacSHA256");m.init(new SecretKeySpec(transcript,"HmacSHA256"));byte[] prk=m.doFinal(shared);Arrays.fill(shared,(byte)0);
        try{tx=derive(prk,txDirection);rx=derive(prk,rxDirection);}finally{Arrays.fill(prk,(byte)0);}
    }
    private static byte[] derive(byte[] prk,byte direction)throws Exception{Mac m=Mac.getInstance("HmacSHA256");m.init(new SecretKeySpec(prk,"HmacSHA256"));return m.doFinal(SignalCrypto.bytes("DirectChat6-Onion-AEAD-"+direction+"\u0001"));}
    private byte[] nonce(long seq){return ByteBuffer.allocate(12).putInt(0).putLong(seq).array();}
    private byte[] aad(byte direction,long seq){return ByteBuffer.allocate(41).put(transcript).put(direction).putLong(seq).array();}
    static void validateFrame(String text){
        if(text==null||text.length()>FileWire.MAX_FRAME)throw new IllegalArgumentException("Frame");
        if(ActivityWire.control(text)){ActivityWire.validate(text);return;}
        if(ReactionWire.control(text)){ReactionWire.parse(text);return;}
        if(IntroWire.control(text)){IntroWire.parse(text);return;}
        if(GroupWire.isControl(text)){GroupWire.validate(text);return;}
        if(DeleteWire.isControl(text)){DeleteWire.validate(text);return;}
        if(StatusWire.isControl(text)){StatusWire.validate(text);return;}
        if(text.startsWith("F ")){FileWire.parse(text);return;}
        if(text.equals("P")||text.equals("G")||text.equals("X"))return;
        if(text.startsWith("I ")&&text.length()<=300){Alias.name(FileWire.str(text.substring(2)));return;}
        if(text.startsWith("A ")&&text.length()==38){FileWire.uuid(text.substring(2));return;}
        if(text.startsWith("M ")&&text.length()>=40&&text.charAt(38)==' '){FileWire.uuid(text.substring(2,38));String m=text.substring(39);if(!m.trim().isEmpty()&&SignalCrypto.bytes(m).length<=4096)return;}
        throw new IllegalArgumentException("Frame non valido");
    }
    synchronized byte[] seal(String frame)throws Exception{
        if(closed||txSeq>=Long.MAX_VALUE-1)throw new GeneralSecurityException();validateFrame(frame);
        long seq=txSeq;Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(tx,"AES"),new GCMParameterSpec(128,nonce(seq)));c.updateAAD(aad(txDirection,seq));byte[] enc=c.doFinal(SignalCrypto.bytes(frame));
        txSeq++;return ByteBuffer.allocate(8+enc.length).putLong(seq).put(enc).array();
    }
    synchronized String open(byte[] packet)throws Exception{
        if(closed||packet.length<25||packet.length>16000||rxSeq>=Long.MAX_VALUE-1)throw new GeneralSecurityException();
        ByteBuffer b=ByteBuffer.wrap(packet);long seq=b.getLong();if(seq!=rxSeq)throw new GeneralSecurityException("Sequenza non valida");byte[] enc=new byte[b.remaining()];b.get(enc);
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,new SecretKeySpec(rx,"AES"),new GCMParameterSpec(128,nonce(seq)));c.updateAAD(aad(rxDirection,seq));String frame=new String(c.doFinal(enc),StandardCharsets.UTF_8);validateFrame(frame);rxSeq++;return frame;
    }
    synchronized void close(){closed=true;if(tx!=null)Arrays.fill(tx,(byte)0);if(rx!=null)Arrays.fill(rx,(byte)0);Arrays.fill(transcript,(byte)0);}
}
