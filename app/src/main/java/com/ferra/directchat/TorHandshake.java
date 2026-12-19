package com.ferra.directchat;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
/** Mutual identity authentication; no data is accepted before challenge and encrypted proof. */
final class TorHandshake {
    static final int VIRTUAL_PORT=9832;
    static final class Peer{
        final String onion,pub,code,eph,cap,name;final boolean statusV11,deleteV13,groupV14,groupV15,reactionV16,activityV28;
        Peer(String onion,String pub,String eph,String cap,String name){this(onion,pub,eph,cap,name,false);}
        Peer(String onion,String pub,String eph,String cap,String name,boolean statusV11){this(onion,pub,eph,cap,name,statusV11,false);}
        Peer(String onion,String pub,String eph,String cap,String name,boolean statusV11,boolean deleteV13){this(onion,pub,eph,cap,name,statusV11,deleteV13,false);}
        Peer(String onion,String pub,String eph,String cap,String name,boolean statusV11,boolean deleteV13,boolean groupV14){this(onion,pub,eph,cap,name,statusV11,deleteV13,groupV14,false);}
        Peer(String onion,String pub,String eph,String cap,String name,boolean statusV11,boolean deleteV13,boolean groupV14,boolean groupV15){this(onion,pub,eph,cap,name,statusV11,deleteV13,groupV14,groupV15,false);}
        Peer(String onion,String pub,String eph,String cap,String name,boolean statusV11,boolean deleteV13,boolean groupV14,boolean groupV15,boolean reactionV16){this(onion,pub,eph,cap,name,statusV11,deleteV13,groupV14,groupV15,reactionV16,false);}
        Peer(String onion,String pub,String eph,String cap,String name,boolean statusV11,boolean deleteV13,boolean groupV14,boolean groupV15,boolean reactionV16,boolean activityV28){this.activityV28=activityV28;this.reactionV16=reactionV16;this.groupV15=groupV15;this.statusV11=statusV11;this.deleteV13=deleteV13;this.groupV14=groupV14;this.onion=OnionId.validate(onion);this.pub=TorInvite.checkedPub(pub);this.code=SignalCrypto.toCode(SignalCrypto.unhex(pub,32));this.eph=TorInvite.checkedPub(eph);this.cap=TorInvite.checkedCap(cap);this.name=name;}
        Peer named(String n){return new Peer(onion,pub,eph,cap,Alias.name(n),statusV11,deleteV13,groupV14,groupV15,reactionV16,activityV28);}
    }
    interface Admission{boolean approve(Peer peer)throws Exception;}
    static final class Result {final Peer peer;final TorCipher cipher;Result(Peer p,TorCipher c){peer=p;cipher=c;}}
    static void write(DataOutputStream out,byte[] data,int max)throws IOException{if(data.length<1||data.length>max)throw new IOException("Frame size");out.writeInt(data.length);out.write(data);out.flush();}
    static byte[] read(DataInputStream in,int max)throws IOException{int n=in.readInt();if(n<1||n>max)throw new IOException("Frame size");byte[] b=new byte[n];in.readFully(b);return b;}
    private static void plain(DataOutputStream out,String s)throws IOException{write(out,SignalCrypto.bytes(s),2048);}
    private static String plain(DataInputStream in)throws IOException{return new String(read(in,2048),StandardCharsets.US_ASCII);}
    private static String signature(SignalCrypto id,String s)throws Exception{return SignalCrypto.hex(id.sign(SignalCrypto.sha(SignalCrypto.bytes(s))));}
    private static void verify(String body,String sig,String pub)throws Exception{if(!SignalCrypto.verify(SignalCrypto.unhex(sig,64),SignalCrypto.sha(SignalCrypto.bytes(body)),SignalCrypto.unhex(pub,32)))throw new GeneralSecurityException("Firma handshake");}
    private static String prefix(String[] p,int n){return String.join(" ",Arrays.copyOf(p,n));}
    private static byte[] digest(String a,String b)throws Exception{return SignalCrypto.sha(SignalCrypto.bytes("DC6 transcript\n"+a+"\n"+b));}
    static void encrypted(DataOutputStream out,TorCipher c,String s)throws Exception{write(out,c.seal(s),16000);}
    static String encrypted(DataInputStream in,TorCipher c)throws Exception{return c.open(read(in,16000));}
    static Result client(DataInputStream in,DataOutputStream out,SignalCrypto id,String onion,String name,TorInvite to)throws Exception{
        if(id.hex.equals(to.pub)||onion.equals(to.onion))throw new SecurityException();
        SignalCrypto eph=new SignalCrypto(SignalCrypto.generate());TorCipher box=null;boolean success=false;
        try{
            String h="DC6H "+id.hex+" "+OnionId.validate(onion)+" "+eph.hex+" "+to.pub+" "+to.onion+" "+to.cap+" "+ActivityWire.nonce(eph.hex);h+=" "+signature(id,h);plain(out,h);
            String reply=plain(in);String[] p=reply.split(" ",-1);if(p.length!=7||!p[0].equals("DC6R")||!p[1].equals(to.pub)||!p[2].equals(to.onion)||!p[4].equals(SignalCrypto.hex(SignalCrypto.sha(SignalCrypto.bytes(h))))||!p[5].matches("[0-9a-f]{64}"))throw new SecurityException("Risposta diversa dall'invito");
            Peer peer=new Peer(p[2],p[1],p[3],"-","",StatusWire.supports(p[5]),DeleteWire.supports(p[5]),GroupWire.supports(p[5]),GroupWire.supportsV15(p[5]),ReactionWire.supports(p[5]),ActivityWire.supports(p[5],p[3]));verify(prefix(p,6),p[6],peer.pub);box=new TorCipher(eph,peer.eph,digest(h,reply),true);
            encrypted(out,box,"I "+FileWire.b64(Alias.name(name)));String remote=encrypted(in,box);if(!remote.startsWith("I "))throw new SecurityException("Richiesta non accettata");peer=peer.named(FileWire.str(remote.substring(2)));success=true;return new Result(peer,box);
        }finally{Arrays.fill(eph.secret,(byte)0);if(!success&&box!=null)box.close();}
    }
    static Result server(DataInputStream in,DataOutputStream out,SignalCrypto id,String onion,String name,Admission allow)throws Exception{
        SignalCrypto eph=null;TorCipher box=null;boolean success=false;
        try{
            String h=plain(in);String[] p=h.split(" ",-1);if(p.length!=9||!p[0].equals("DC6H")||!p[4].equals(id.hex)||!p[5].equals(onion)||!p[7].matches("[0-9a-f]{64}"))throw new SecurityException("Destinazione handshake");
            Peer peer=new Peer(p[2],p[1],p[3],p[6],"",StatusWire.supports(p[7]),DeleteWire.supports(p[7]),GroupWire.supports(p[7]),GroupWire.supportsV15(p[7]),ReactionWire.supports(p[7]),ActivityWire.supports(p[7],p[3]));if(peer.pub.equals(id.hex)||peer.onion.equals(onion))throw new SecurityException();verify(prefix(p,8),p[8],peer.pub);
            eph=new SignalCrypto(SignalCrypto.generate());String r="DC6R "+id.hex+" "+onion+" "+eph.hex+" "+SignalCrypto.hex(SignalCrypto.sha(SignalCrypto.bytes(h)))+" "+ActivityWire.nonce(eph.hex);r+=" "+signature(id,r);plain(out,r);
            box=new TorCipher(eph,peer.eph,digest(h,r),false);String identify=encrypted(in,box);if(!identify.startsWith("I "))throw new SecurityException("Prova chiave mancante");peer=peer.named(FileWire.str(identify.substring(2)));
            if(!allow.approve(peer)){encrypted(out,box,"X");throw new SecurityException("Richiesta rifiutata");}
            encrypted(out,box,"I "+FileWire.b64(Alias.name(name)));success=true;return new Result(peer,box);
        }finally{if(eph!=null)Arrays.fill(eph.secret,(byte)0);if(!success&&box!=null)box.close();}
    }
}
