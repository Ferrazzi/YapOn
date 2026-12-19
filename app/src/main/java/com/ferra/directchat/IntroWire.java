package com.ferra.directchat;
import java.util.*;
import java.nio.charset.StandardCharsets;

/** Private, single-subject introductions. A broker never learns a reusable
 * invitation: the grant is signed and bound to the approved requester. */
final class IntroWire {
    static final long TTL=48L*60*60*1000,CLOCK_SKEW=5L*60*1000;
    static String pub(String code){return SignalCrypto.hex(SignalCrypto.parseCode(code));}
    static String code(String pub){return SignalCrypto.toCode(SignalCrypto.unhex(TorInvite.checkedPub(pub),32));}
    static String hash(String s)throws Exception{return SignalCrypto.hex(SignalCrypto.sha(SignalCrypto.bytes(s)));}
    static String hex64(String s){if(s==null||!s.matches("[0-9a-f]{64}"))throw new IllegalArgumentException("Invalid digest");return s;}
    static String salt(){return SignalCrypto.hex(SignalCrypto.random(32));}
    static String commitment(String id,String subjectPub,String salt)throws Exception{return hash("VEYLO15 intro subject "+FileWire.uuid(id)+" "+TorInvite.checkedPub(subjectPub)+" "+hex64(salt));}
    private static String sign(SignalCrypto key,String body)throws Exception{return body+":"+SignalCrypto.hex(key.sign(SignalCrypto.sha(SignalCrypto.bytes(body))));}
    private static void verify(String[] p,String pub)throws Exception{
        String body=String.join(":",Arrays.copyOf(p,p.length-1));
        if(!SignalCrypto.verify(SignalCrypto.unhex(p[p.length-1],64),SignalCrypto.sha(SignalCrypto.bytes(body)),SignalCrypto.unhex(pub,32)))throw new SecurityException("Introduction signature");
    }
    private static String name(String encoded){String n=Alias.name(FileWire.str(encoded));if(!FileWire.b64(n).equals(encoded))throw new IllegalArgumentException("Noncanonical name");return n;}
    private static long expiry(String value,long now){long t=Long.parseLong(value);if(!Long.toString(t).equals(value)||t<=now||t-now>TTL+CLOCK_SKEW)throw new IllegalArgumentException("Invitation expired or invalid");return t;}
    static final class Request {
        final String raw,id,pub,code,onion,name,broker,commit;final long expires;
        Request(String raw,String[] p,long now)throws Exception{
            this.raw=raw;id=FileWire.uuid(p[1]);pub=TorInvite.checkedPub(p[2]);code=code(pub);onion=OnionId.validate(p[3]);name=name(p[4]);broker=code(p[5]);commit=hex64(p[6]);expires=expiry(p[7],now);
            if(code.equals(broker))throw new IllegalArgumentException();verify(p,pub);
        }
    }
    static Request request(String id,SignalCrypto a,String onion,String name,String broker,String commitment,long now)throws Exception{
        String body="VR15:"+FileWire.uuid(id)+":"+a.hex+":"+OnionId.validate(onion)+":"+FileWire.b64(Alias.name(name))+":"+pub(broker)+":"+hex64(commitment)+":"+(now+TTL);
        return parseRequest(sign(a,body),now);
    }
    static Request parseRequest(String raw,long now)throws Exception{
        if(raw==null||raw.length()>1024)throw new IllegalArgumentException();String[] p=raw.split(":",-1);if(p.length!=9||!p[0].equals("VR15"))throw new IllegalArgumentException();return new Request(raw,p,now);
    }
    static final class Grant {
        final String raw,id,requestHash,pub,code,onion,name,salt,cap;final long expires;
        Grant(String raw,String[] p,Request req,long now)throws Exception{
            this.raw=raw;id=FileWire.uuid(p[1]);requestHash=hex64(p[2]);pub=TorInvite.checkedPub(p[3]);code=code(pub);onion=OnionId.validate(p[4]);name=name(p[5]);salt=hex64(p[6]);cap=hex64(p[7]);expires=expiry(p[8],now);
            if(!id.equals(req.id)||!requestHash.equals(hash(req.raw))||!commitment(id,pub,salt).equals(req.commit)||expires>req.expires||code.equals(req.code)||onion.equals(req.onion))throw new SecurityException("Grant scope");verify(p,pub);
        }
        boolean permits(Request req,String requester,String requesterOnion,String suppliedCap,long now){
            return now<expires&&now<req.expires&&req.id.equals(id)&&req.code.equals(requester)&&req.onion.equals(requesterOnion)&&TorInvite.sameCapability(cap,suppliedCap);
        }
    }
    static Grant grant(Request req,SignalCrypto subject,String onion,String name,String salt,long now)throws Exception{
        if(!commitment(req.id,subject.hex,salt).equals(req.commit)||req.expires<=now)throw new SecurityException("Wrong subject");
        String body="VI15:"+req.id+":"+hash(req.raw)+":"+subject.hex+":"+OnionId.validate(onion)+":"+FileWire.b64(Alias.name(name))+":"+hex64(salt)+":"+salt()+":"+req.expires;
        return parseGrant(sign(subject,body),req,now);
    }
    static Grant parseGrant(String raw,Request req,long now)throws Exception{
        if(raw==null||raw.length()>1200)throw new IllegalArgumentException();String[] p=raw.split(":",-1);if(p.length!=10||!p[0].equals("VI15"))throw new IllegalArgumentException();return new Grant(raw,p,req,now);
    }
    static boolean control(String s){return s!=null&&s.startsWith("V ");}
    static final class Event {
        final String op,id,body;
        Event(String op,String id,String body){this.op=op;this.id=id;this.body=body;}
        String frame(){return "V "+op+" "+id+(body.isEmpty()?"":" "+body);}
    }
    static Event parse(String data){
        if(!control(data)||data.length()>1800)throw new IllegalArgumentException("Intro frame");
        String[] p=data.split(" ",-1);if(p.length<3||p.length>4)throw new IllegalArgumentException();
        String op=p[1],id=FileWire.uuid(p[2]),body=p.length==4?p[3]:"";
        if(op.matches("[WN]")&&p.length==3)return new Event(op,id,"");
        if(op.equals("P")&&p.length==4){hex64(body);return new Event(op,id,body);}
        if(op.equals("K")&&p.length==4&&body.matches("[WPAQJGN]"))return new Event(op,id,body);
        if(op.matches("[AQJG]")&&p.length==4&&body.length()<=1650&&body.matches("[A-Za-z0-9_.:-]+"))return new Event(op,id,body);
        throw new IllegalArgumentException("Intro frame");
    }
    static String event(String op,String id,String body){return parse(new Event(op,id,body).frame()).frame();}
    static String proof(Request request,String salt){return request.raw+"."+hex64(salt);}
    static String[] splitProof(String body){int at=body.lastIndexOf('.');if(at<1)throw new IllegalArgumentException();return new String[]{body.substring(0,at),hex64(body.substring(at+1))};}
}
