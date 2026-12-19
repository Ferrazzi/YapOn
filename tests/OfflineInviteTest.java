package com.ferra.directchat;
import java.io.*;
import java.util.*;
import java.nio.*;
public final class OfflineInviteTest {
    interface Checked{void run()throws Exception;}
    static int checks;
    static void pass(boolean b,String label){if(!b)throw new AssertionError(label);checks++;System.out.println("PASS "+label);}
    static void rejects(Checked c,String label)throws Exception{try{c.run();}catch(Exception e){pass(true,label);return;}throw new AssertionError(label);}
    public static void main(String[] args)throws Exception{
        SignalCrypto id=new SignalCrypto(SignalCrypto.generate());String onion=OnionId.fromPublic(SignalCrypto.random(32)),cap=SignalCrypto.hex(SignalCrypto.random(32));
        String raw=TorInvite.make(id,onion,cap),link=InviteLink.make(raw);
        pass(InviteLink.parse(link).pub.equals(id.hex)&&InviteLink.parse(link).onion.equals(onion)&&InviteLink.parse(link).cap.equals(cap),"deep link preserves signed destination, identity and capability");
        pass(InviteLink.parse(raw).code.equals(id.code),"original QR invite remains compatible");
        rejects(()->InviteLink.parse(link+"?data=abc"),"link query injection rejected");
        rejects(()->InviteLink.parse(link+"#fragment"),"link fragment rejected");
        rejects(()->InviteLink.parse(link.replace("invite/","invite@evil/")),"malicious authority rejected");
        rejects(()->InviteLink.parse(link+"="),"noncanonical base64 padding rejected");
        String modified=raw.replace(cap,SignalCrypto.hex(SignalCrypto.random(32)));String encoded=Base64.getUrlEncoder().withoutPadding().encodeToString(SignalCrypto.bytes(modified));
        rejects(()->InviteLink.parse(InviteLink.PREFIX+encoded),"tampered link signature rejected");
        rejects(()->InviteLink.parse(Alias.shortCode(id.code)),"short code cannot look up a stranger");
        pass(ShortCodeFormat.format("1234").equals("1234-"),"automatic separator after first four");
        pass(ShortCodeFormat.format("12345678").equals("1234-5678-"),"automatic separator after eight");
        pass(ShortCodeFormat.format("123456789012").equals("1234-5678-9012-"),"automatic separator after twelve");
        pass(ShortCodeFormat.format("0012345678901234").equals("0012-3456-7890-1234"),"sixteen digits and leading zeros retained");
        pass(ShortCodeFormat.format("0012-3456-7890-1234567").equals("0012-3456-7890-1234"),"paste is bounded");
        pass(ShortCodeFormat.cursor("1234-5678-",4)==5&&ShortCodeFormat.cursor("1234-5678-",8)==10,"cursor moves past separators");
        pass(OfflineGeo.x(0,10)==512&&Math.abs(OfflineGeo.y(0,10)-512)<1e-8,"Mercator maps equator and prime meridian");
        pass(OfflineGeo.tms(0,10)==1023&&OfflineGeo.tms(1023,10)==0,"TMS row inversion");
        pass(OfflineGeo.x(180,18)<(1<<18)&&OfflineGeo.y(-90,18)<(1<<18)&&OfflineGeo.y(90,18)>=0,"world edges bounded");
        pass(Math.abs(OfflineGeo.distance(0,0,0,.001)-111.195)<.1,"offline address distance in metres");
        LocationPacket p=new LocationPacket(45.123,-9.25,"Via di prova","© Cartografia",new byte[]{1,2,3});
        byte[] wire=p.encode();LocationPacket q=LocationPacket.decode(wire);
        pass(q.lat==p.lat&&q.lon==p.lon&&q.address.equals(p.address)&&q.credit.equals(p.credit)&&Arrays.equals(q.image,p.image),"location binary packet round trip");
        pass(LocationPacket.decode(new LocationPacket(0,0,"","",new byte[0]).encode()).image.length==0,"coordinates-only location when map unavailable");
        rejects(()->new LocationPacket(Double.NaN,0,"","",new byte[0]),"NaN coordinates rejected");
        rejects(()->new LocationPacket(91,0,"","",new byte[0]),"out-of-range latitude rejected");
        rejects(()->new LocationPacket(0,181,"","",new byte[0]),"out-of-range longitude rejected");
        rejects(()->new LocationPacket(0,0,"","",new byte[]{1}),"preview requires attribution");
        rejects(()->LocationPacket.decode(Arrays.copyOf(wire,wire.length-1)),"truncated image rejected");
        rejects(()->LocationPacket.decode(Arrays.copyOf(wire,wire.length+1)),"trailing data rejected");
        byte[] changed=wire.clone();changed[0]^=1;rejects(()->LocationPacket.decode(changed),"invalid magic rejected");
        rejects(()->LocationPacket.decode(new byte[LocationPacket.MAX+1]),"oversized location rejected before decoding");
        String msgid=UUID.randomUUID().toString(),hash="0".repeat(64);
        pass(FileWire.parse(FileWire.offer(msgid,"FILE","posizione.veylo",LocationPacket.MIME,wire.length,hash)).mime.equals(LocationPacket.MIME),"location uses existing encrypted attachment protocol");
        rejects(()->FileWire.parse(FileWire.offer(msgid,"FILE","posizione.veylo",LocationPacket.MIME,LocationPacket.MAX+1,hash)),"oversize location offer rejected");
        rejects(()->FileWire.parse(FileWire.offer(msgid,"AUDIO","posizione.veylo",LocationPacket.MIME,10,hash)),"location MIME/type mismatch rejected");
        Random random=new Random(1220);for(int i=0;i<2000;i++){byte[] junk=new byte[random.nextInt(300)];random.nextBytes(junk);try{LocationPacket.decode(junk);throw new AssertionError("Random accepted");}catch(IOException expected){}}
        pass(true,"2000 malformed packets rejected");
        System.out.println("OFFLINE INVITE ASSERTIONS: "+checks);
    }
}
