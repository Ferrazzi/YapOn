package com.ferra.directchat;
import java.io.*;
import java.util.*;

/** One atomic encrypted snapshot is saved by the runtime. Entries include
 * pending transfers, idempotency records and one-time targeted grants. */
final class IntroBook {
    static final int CAPACITY=128, MAX_RECORDS=512;
    static final String BROKER="B",REQUESTER="A",SUBJECT="C";
    static final String CHOOSE="CHOOSE",WAIT_P="WAIT_P",OFFER_A="OFFER_A",WAIT_A="WAIT_A",WAIT_C="WAIT_C",OFFER_C="OFFER_C",WAIT_GRANT="WAIT_GRANT",READY="READY",GRANTED="GRANTED",FORWARDED="FORWARDED",DONE="DONE",REFUSED="REFUSED";
    static final class Entry {
        final String id,role;long created;String state,broker="",requester="",subject="",commit="",salt="",request="",grant="";
        boolean direct,hidden;
        Entry(String id,String role,String state,long created){this.id=FileWire.uuid(id);this.role=role;this.state=state;this.created=created;}
        boolean expired(long now){return now-created>IntroWire.TTL+IntroWire.CLOCK_SKEW||created>now+IntroWire.CLOCK_SKEW;}
        boolean action(){return !hidden&&(state.equals(CHOOSE)||state.equals(OFFER_A)||state.equals(OFFER_C)||state.equals(READY));}
    }
    static final class Out {
        final String peer,frame,id,op;
        Out(String peer,String frame){this.peer=peer;IntroWire.Event e=IntroWire.parse(frame);this.frame=frame;this.id=e.id;this.op=e.op;}
        String key(){return key(peer,id,op);}
        static String key(String peer,String id,String op){return peer+"|"+id+"|"+op;}
    }
    final LinkedHashMap<String,Entry> entries=new LinkedHashMap<>();
    final LinkedHashMap<String,Out> out=new LinkedHashMap<>();
    final LinkedHashMap<String,String> seen=new LinkedHashMap<>();
    void add(Entry e){
        int visible=0;for(Entry x:entries.values())if(!x.hidden)visible++;
        if(entries.size()>=MAX_RECORDS||(!e.hidden&&visible>=CAPACITY)||entries.containsKey(e.id))throw new IllegalStateException("Intro quota");
        entries.put(e.id,e);
    }
    boolean history(Entry e){return e.state.equals(DONE)||e.state.equals(REFUSED)||e.state.equals(FORWARDED)&&!out.containsKey(Out.key(e.requester,e.id,"G"));}
    boolean pendingFor(Entry e,String op){for(Out o:out.values())if(o.id.equals(e.id)&&o.op.equals(op))return true;return false;}
    void stopOutgoing(String id){out.values().removeIf(o->o.id.equals(id)&&!o.op.equals("N"));}
    private void notifyCancel(String peer,Entry e){if(!peer.isEmpty())queue(peer,"N",e.id,"");}
    /** Cancel local work, revoke unused local grants, notify affected peers when possible.
     * DONE is never revoked. FORWARDED with ACK is historical, not an unused local grant. */
    void refuse(Entry e){
        if(e.state.equals(DONE)||e.state.equals(REFUSED))return;
        stopOutgoing(e.id);
        if(e.role.equals(BROKER)){
            notifyCancel(e.requester,e);
            if(e.state.equals(WAIT_C)||e.state.equals(FORWARDED))notifyCancel(e.subject,e);
        }else notifyCancel(e.broker,e);
        e.state=REFUSED;
        e.request=e.grant=e.commit=e.salt="";
    }
    /** Keep only a replay marker and any outstanding cancellation, not the invitation.
     * A broker whose grant was delivered keeps minimal relay routing until expiry, so
     * a subject can still revoke the grant after the broker clears their history. */
    void dismiss(Entry e,long now){
        if(e.hidden)return;
        if(!history(e))refuse(e);
        stopOutgoing(e.id);
        e.hidden=true;e.created=now;e.request=e.grant=e.commit=e.salt="";
        if(!e.state.equals(FORWARDED)){e.broker=e.requester=e.subject="";}
    }
    int clearHistory(long now){
        int n=0;for(Entry e:entries.values())if(!e.hidden&&history(e)){dismiss(e,now);n++;}return n;
    }
    /** Authenticated and role-bound cancellation; no new wire opcode. */
    void remoteRefused(Entry e,String peer,boolean direct){
        if(e==null||e.state.equals(DONE)||e.state.equals(REFUSED))throw new SecurityException();
        if(e.role.equals(BROKER)&&direct){
            if(peer.equals(e.requester)&&(e.state.equals(CHOOSE)||e.state.equals(WAIT_A)||e.state.equals(WAIT_C)||e.state.equals(FORWARDED))){
                stopOutgoing(e.id);
                if(e.state.equals(WAIT_C)||e.state.equals(FORWARDED))notifyCancel(e.subject,e);
            }else if(peer.equals(e.subject)&&(e.state.equals(WAIT_C)||e.state.equals(FORWARDED))){
                stopOutgoing(e.id);notifyCancel(e.requester,e);
            }else throw new SecurityException();
        }else if(e.role.equals(REQUESTER)&&peer.equals(e.broker)&&(e.state.equals(WAIT_P)||e.state.equals(OFFER_A)||e.state.equals(WAIT_GRANT)||e.state.equals(READY)))stopOutgoing(e.id);
        else if(e.role.equals(SUBJECT)&&peer.equals(e.broker)&&(e.state.equals(OFFER_C)||e.state.equals(GRANTED)))stopOutgoing(e.id);
        else throw new SecurityException();
        e.state=REFUSED;e.request=e.grant=e.commit=e.salt="";
        if(e.hidden)e.broker=e.requester=e.subject="";
    }
    void queue(String peer,String op,String id,String body){Out o=new Out(peer,IntroWire.event(op,id,body));out.put(o.key(),o);}
    void ack(String peer,String id,String op){out.remove(Out.key(peer,id,op));}
    String seen(String peer,IntroWire.Event e){return seen.get(Out.key(peer,e.id,e.op));}
    void remember(String peer,IntroWire.Event e)throws Exception{seen.put(Out.key(peer,e.id,e.op),IntroWire.hash(e.frame()));}
    boolean pending(String peer){for(Out o:out.values())if(o.peer.equals(peer))return true;return false;}
    boolean expire(long now){boolean change=entries.values().removeIf(e->e.expired(now));if(change){out.values().removeIf(o->!entries.containsKey(o.id));seen.keySet().removeIf(k->{String[] p=k.split("\\|");return p.length!=3||!entries.containsKey(p[1]);});}return change;}
    byte[] encode()throws Exception{
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        try(DataOutputStream d=new DataOutputStream(buf)){
            d.writeUTF("VEYLO15IN1");d.writeInt(entries.size());for(Entry e:entries.values()){
                d.writeUTF(e.id);d.writeUTF(e.role);d.writeLong(e.created);d.writeUTF(e.hidden?"H:"+e.state:e.state);d.writeUTF(e.broker);d.writeUTF(e.requester);d.writeUTF(e.subject);d.writeUTF(e.commit);d.writeUTF(e.salt);d.writeUTF(e.request);d.writeUTF(e.grant);d.writeBoolean(e.direct);
            }
            d.writeInt(out.size());for(Out o:out.values()){d.writeUTF(o.peer);d.writeUTF(o.frame);}
            d.writeInt(seen.size());for(Map.Entry<String,String> e:seen.entrySet()){d.writeUTF(e.getKey());d.writeUTF(e.getValue());}
        }return buf.toByteArray();
    }
    static IntroBook decode(byte[] raw)throws Exception{
        IntroBook b=new IntroBook();if(raw==null)return b;if(raw.length>2*1024*1024)throw new IOException("Intro store quota");
        try(DataInputStream d=new DataInputStream(new ByteArrayInputStream(raw))){
            if(!d.readUTF().equals("VEYLO15IN1"))throw new IOException();int n=count(d,MAX_RECORDS);
            for(int i=0;i<n;i++){String id=d.readUTF(),role=d.readUTF();long time=d.readLong();String state=d.readUTF();boolean hidden=state.startsWith("H:");if(hidden)state=state.substring(2);Entry e=new Entry(id,role,state,time);e.hidden=hidden;e.broker=d.readUTF();e.requester=d.readUTF();e.subject=d.readUTF();e.commit=d.readUTF();e.salt=d.readUTF();e.request=d.readUTF();e.grant=d.readUTF();e.direct=d.readBoolean();b.add(e);}
            n=count(d,MAX_RECORDS*8);for(int i=0;i<n;i++){Out o=new Out(d.readUTF(),d.readUTF());if(!b.entries.containsKey(o.id))throw new IOException();b.out.put(o.key(),o);}
            n=count(d,MAX_RECORDS*8);for(int i=0;i<n;i++)b.seen.put(d.readUTF(),IntroWire.hex64(d.readUTF()));
            if(d.available()!=0)throw new IOException();
        }return b;
    }
    private static int count(DataInputStream d,int max)throws Exception{int n=d.readInt();if(n<0||n>max)throw new IOException();return n;}
}
