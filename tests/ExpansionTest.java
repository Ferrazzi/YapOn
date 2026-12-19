package com.ferra.directchat;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.nio.charset.StandardCharsets;

public final class ExpansionTest {
    static int checks;
    interface Checked{void run()throws Exception;}
    static void pass(boolean b,String description){if(!b)throw new AssertionError(description);checks++;System.out.println("PASS "+description);}
    static void reject(Checked x,String description)throws Exception{try{x.run();}catch(Exception e){pass(true,description);return;}throw new AssertionError(description);}
    static SignalCrypto key()throws Exception{return new SignalCrypto(SignalCrypto.generate());}
    static String onion(){return OnionId.fromPublic(SignalCrypto.random(32));}
    static void receive(IntroBook book,String frame,SignalCrypto peer,String peerOnion,SignalCrypto self,boolean direct,boolean mesh,long now)throws Exception{
        IntroFlow.receive(book,IntroWire.parse(frame),peer.code,peerOnion,self.code,self.hex,direct,mesh,code->true,now);
    }
    static String out(IntroBook b,String peer,String id,String op){IntroBook.Out o=b.out.get(IntroBook.Out.key(peer,id,op));if(o==null)throw new AssertionError("Missing outbox "+op);return o.frame;}
    static void group()throws Exception{
        SignalCrypto owner=key();String ownerOnion=onion();ArrayList<GroupWire.Member> list=new ArrayList<>();ArrayList<SignalCrypto> keys=new ArrayList<>();
        list.add(new GroupWire.Member(owner.hex,ownerOnion,"Owner"));keys.add(owner);
        for(int i=1;i<300;i++){SignalCrypto k=key();keys.add(k);list.add(new GroupWire.Member(k.hex,onion(),"Member "+i));}
        GroupWire.Roster legacy=GroupWire.make(owner,"Legacy",list.subList(0,8));
        pass(!legacy.extended&&GroupWire.parse(legacy.encoded).members.size()==8,"VG14 roster retained");
        GroupWire.Roster large=GroupWire.make(owner,"Trecento",list);
        pass(large.extended&&GroupWire.parse(large.encoded).members.size()==300,"300-member roster signed and parsed beyond byte count");
        GroupWire.Parts roster=new GroupWire.Parts("B",large.id,large.encoded);GroupWire.Assembly assembly=new GroupWire.Assembly();String restored=null;
        pass(roster.total>1,"large roster split across several bounded frames");
        for(int i=0;i<roster.total;i++){String frame=roster.frame(i);TorCipher.validateFrame(frame);restored=assembly.add(GroupWire.Part.parse(frame));if(i<roster.total-1&&restored!=null)throw new AssertionError("Partial accepted");}
        pass(large.encoded.equals(restored)&&GroupWire.parse(restored).hash.equals(large.hash),"paged roster complete digest and signature verified");
        pass(assembly.add(GroupWire.Part.parse(roster.frame(1)))==null,"out-of-order part does not create partial group");
        for(int i=0;i<roster.total-1;i++)assembly.add(GroupWire.Part.parse(roster.frame(i)));
        String end=roster.frame(roster.total-1);String tampered=end.substring(0,end.length()-1)+(end.endsWith("A")?"B":"A");reject(()->assembly.add(GroupWire.Part.parse(tampered)),"tampered final page rejected");
        reject(()->GroupWire.Part.parse("U B "+large.id+" "+roster.hash+" 0 999999999 A"),"oversized part count rejected");
        reject(()->GroupWire.Part.parse("U B "+large.id+" "+roster.hash+" 0 2 A"),"short nonterminal part rejected");
        Map<String,String> decisions=new HashMap<>();
        for(int i=0;i<keys.size();i++){SignalCrypto k=keys.get(i);decisions.put(k.code,GroupWire.decision(large,k,i%4==0?GroupWire.DECLINED:GroupWire.ACTIVE));}
        String bundle=GroupWire.bundle(decisions);GroupWire.Parts pages=new GroupWire.Parts("C",large.id,bundle);GroupWire.Assembly sync=new GroupWire.Assembly();String result=null;
        for(int i=0;i<pages.total;i++){TorCipher.validateFrame(pages.frame(i));result=sync.add(GroupWire.Part.parse(pages.frame(i)));}
        pass(bundle.equals(result)&&GroupWire.unpack(result).size()==300,"300 signed decisions pass paged synchronization");
        int verified=0;for(String d:GroupWire.unpack(result))if(large.contains(GroupWire.validateDecision(large,d)))verified++;
        pass(verified==300,"every received large-roster decision verified");
        pass(GroupWire.allowed(large,keys.get(1).code,keys.get(299).code,GroupWire.ACTIVE,GroupWire.ACTIVE),"member beyond index 255 can exchange group data");
        Set<String> highIndices=new HashSet<>(Arrays.asList(keys.get(1).code,keys.get(256).code,keys.get(299).code));
        String bits=GroupWire.memberBits(large,highIndices);Set<String> restoredBits=new HashSet<>();GroupWire.readMemberBits(large,bits,restoredBits);pass(highIndices.equals(restoredBits)&&bits.length()<60,"compact receipt bitmap preserves members above index 255");
        String all=GroupWire.memberBits(large,large.members.keySet());Set<String> allRestored=new HashSet<>();GroupWire.readMemberBits(large,all,allRestored);pass(allRestored.size()==300&&all.length()<60,"300 delivery receipts stored in fewer than 60 encoded bytes");
        byte[] invalid=new byte[38];invalid[37]=(byte)0x80;String invalidBits=Base64.getUrlEncoder().withoutPadding().encodeToString(invalid);reject(()->GroupWire.readMemberBits(large,invalidBits,new HashSet<>()),"receipt bitmap rejects index outside roster");

        reject(()->GroupWire.invite(large),"large roster cannot accidentally use legacy invitation frame");
        reject(()->TorCipher.validateFrame("U S "+large.id+" "+bundle),"large bundle cannot overflow legacy single frame");
        pass(GroupWire.supportsV15(GroupWire.nonce())&&GroupWire.supports(GroupWire.nonce())&&!GroupWire.supportsV15(DeleteWire.FEATURE+"564c3134"+SignalCrypto.hex(SignalCrypto.random(16))),"1.5 feature negotiation preserves 1.4 marker");
        // actual previous handshake on a loopback socket, not just marker comparison
        SignalCrypto b=keys.get(1);String ob=list.get(1).onion;ExecutorService executor=Executors.newSingleThreadExecutor();
        try(ServerSocket server=new ServerSocket(0,1,SocksOnion.LOOPBACK)){
            Future<Boolean> f=executor.submit(()->{try(Socket socket=server.accept()){socket.setSoTimeout(5000);DataInputStream in=new DataInputStream(socket.getInputStream());DataOutputStream out=new DataOutputStream(socket.getOutputStream());V14Handshake.Result r=V14Handshake.server(in,out,b,ob,"Old",p->true);try{return r.peer.groupV14&&TorHandshake.encrypted(in,r.cipher).equals(GroupWire.invite(legacy));}finally{r.cipher.close();}}});
            try(Socket socket=new Socket(SocksOnion.LOOPBACK,server.getLocalPort())){
                socket.setSoTimeout(5000);DataInputStream in=new DataInputStream(socket.getInputStream());DataOutputStream out=new DataOutputStream(socket.getOutputStream());TorHandshake.Result r=TorHandshake.client(in,out,owner,ownerOnion,"New",new TorInvite(ob,b.hex,"-"));
                try{pass(r.peer.groupV14&&!r.peer.groupV15,"actual 1.4 server detected and extended protocol disabled");TorHandshake.encrypted(out,r.cipher,GroupWire.invite(legacy));pass(f.get(5,TimeUnit.SECONDS),"1.4 peer still receives legacy signed group");}finally{r.cipher.close();}
            }
        }finally{executor.shutdownNow();}
    }
    static void introductions()throws Exception{
        SignalCrypto a=key(),b=key(),c=key(),evil=key();String oa=onion(),ob=onion(),oc=onion(),oe=onion();long now=System.currentTimeMillis();String id=UUID.randomUUID().toString();
        IntroBook A=new IntroBook(),B=new IntroBook(),C=new IntroBook();
        IntroBook.Entry ae=new IntroBook.Entry(id,IntroBook.REQUESTER,IntroBook.WAIT_P,now);ae.broker=b.code;ae.requester=a.code;A.add(ae);A.queue(b.code,"W",id,"");
        receive(B,out(A,b.code,id,"W"),a,oa,b,true,false,now);IntroBook.Entry be=B.entries.get(id);
        pass(be.state.equals(IntroBook.CHOOSE)&&B.out.isEmpty(),"asking a friend does not enumerate or expose contacts");
        String salt=IntroWire.salt(),commit=IntroWire.commitment(id,c.hex,salt);be.subject=c.code;be.salt=salt;be.commit=commit;be.state=IntroBook.WAIT_A;B.queue(a.code,"P",id,commit);
        String proposal=out(B,a.code,id,"P");pass(!proposal.contains(c.hex)&&!proposal.contains(oc)&&!proposal.contains(salt),"proposal hides subject identity before consent");
        receive(A,proposal,b,ob,a,true,false,now);pass(ae.state.equals(IntroBook.OFFER_A)&&ae.subject.isEmpty(),"requester must explicitly approve opaque proposal");
        IntroWire.Request req=IntroWire.request(id,a,oa,"Requester",b.code,commit,now);ae.request=req.raw;ae.state=IntroBook.WAIT_GRANT;A.queue(b.code,"A",id,req.raw);
        reject(()->receive(B,out(A,b.code,id,"A"),evil,oe,b,true,false,now),"unrelated sender cannot approve requester proposal");
        receive(B,out(A,b.code,id,"A"),a,oa,b,true,false,now);
        pass(be.state.equals(IntroBook.WAIT_C),"broker forwards only after receiving signed requester approval");
        String forwarded=out(B,c.code,id,"Q");
        reject(()->receive(new IntroBook(),forwarded,b,ob,evil,true,false,now),"broker cannot re-use approval with another subject");
        reject(()->receive(new IntroBook(),forwarded,evil,oe,c,true,false,now),"other intermediary cannot replay broker proposal");
        receive(C,forwarded,b,ob,c,true,false,now);IntroBook.Entry ce=C.entries.get(id);
        pass(ce.state.equals(IntroBook.OFFER_C)&&ce.grant.isEmpty()&&C.out.isEmpty(),"subject must explicitly approve before grant exists");
        IntroWire.Grant grant=IntroWire.grant(req,c,oc,"Subject",salt,now);ce.grant=grant.raw;ce.state=IntroBook.GRANTED;C.queue(b.code,"G",id,grant.raw);
        pass(grant.permits(req,a.code,oa,grant.cap,now),"targeted grant permits exact approved requester and onion");
        pass(!grant.permits(req,b.code,ob,grant.cap,now),"intermediary cannot redeem grant");
        pass(!grant.permits(req,evil.code,oe,grant.cap,now)&&!grant.permits(req,a.code,oe,grant.cap,now),"stolen grant and changed onion rejected");
        pass(!grant.permits(req,a.code,oa,IntroWire.salt(),now),"wrong capability rejected");
        pass(!grant.permits(req,a.code,oa,grant.cap,req.expires),"expired grant rejected");
        reject(()->IntroWire.grant(req,evil,oe,"Wrong",salt,now),"wrong subject cannot sign a usable grant");
        String bad=grant.raw.substring(0,grant.raw.length()-1)+(grant.raw.endsWith("a")?"b":"a");reject(()->IntroWire.parseGrant(bad,req,now),"altered grant signature rejected");
        IntroWire.Request other=IntroWire.request(UUID.randomUUID().toString(),a,oa,"Requester",b.code,commit,now);reject(()->IntroWire.parseGrant(grant.raw,other,now),"grant cannot be reused with another request");
        receive(B,out(C,b.code,id,"G"),c,oc,b,true,false,now);pass(be.state.equals(IntroBook.FORWARDED),"approved grant forwarded by broker");
        receive(A,out(B,a.code,id,"G"),b,ob,a,true,false,now);pass(ae.state.equals(IntroBook.READY)&&ae.subject.equals(c.code),"requester learns subject only after signed approval");
        IntroBook persisted=IntroBook.decode(A.encode());
        pass(persisted.entries.get(id).state.equals(IntroBook.READY)&&persisted.out.size()==A.out.size(),"encrypted snapshot data model preserves pending state and outbox after restart");
        IntroWire.Event gEvent=IntroWire.parse(out(B,a.code,id,"G"));
        pass(persisted.seen(b.code,gEvent).equals(IntroWire.hash(gEvent.frame())),"persisted idempotency record identifies exact retransmission");
        persisted.ack(b.code,id,"A");pass(!persisted.out.containsKey(IntroBook.Out.key(b.code,id,"A"))&&persisted.out.containsKey(IntroBook.Out.key(b.code,id,"W")),"delivery acknowledgement removes only matching frame");
        receive(B,IntroWire.event("N",id,""),c,oc,b,true,false,now);pass(be.state.equals(IntroBook.REFUSED)&&!B.out.containsKey(IntroBook.Out.key(a.code,id,"G")),"subject revocation prevents further grant forwarding");
        receive(A,out(B,a.code,id,"N"),b,ob,a,true,false,now);pass(ae.state.equals(IntroBook.REFUSED),"requester informed of revocation before adding");
        pass(persisted.expire(now+IntroWire.TTL+IntroWire.CLOCK_SKEW+1)&&persisted.entries.isEmpty()&&persisted.out.isEmpty()&&persisted.seen.isEmpty(),"expired presentation, outbox and replay cache removed together");
        // Direct request between group members with no private relationship.
        String gid=UUID.randomUUID().toString(),gs=IntroWire.salt();IntroWire.Request mesh=IntroWire.request(gid,a,oa,"Requester",c.code,IntroWire.commitment(gid,c.hex,gs),now);
        String j=IntroWire.event("J",gid,IntroWire.proof(mesh,gs));
        reject(()->receive(new IntroBook(),j,a,oa,c,false,false,now),"group-only request requires mutually accepted group route");
        IntroBook groupC=new IntroBook();receive(groupC,j,a,oa,c,false,true,now);pass(groupC.entries.get(gid).direct&&groupC.entries.get(gid).state.equals(IntroBook.OFFER_C),"group request requires subject approval, no private contact added");
        reject(()->receive(new IntroBook(),proposal,b,ob,a,false,true,now),"group-only route cannot broker introductions");
        for(String frame:new String[]{proposal,forwarded,out(C,b.code,id,"G"),j,IntroWire.event("K",id,"G")})TorCipher.validateFrame(frame);
        pass(true,"all introduction frames fit authenticated transport grammar");
        reject(()->TorCipher.validateFrame("V K "+id+" INVALID"),"malformed introduction acknowledgement rejected");
        reject(()->IntroWire.parseRequest(req.raw,req.expires),"expired signed request rejected");
    }
    public static void main(String[] args)throws Exception{group();introductions();System.out.println("EXPANSION ASSERTIONS: "+checks);}
}
