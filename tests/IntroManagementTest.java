package com.ferra.directchat;
import java.util.UUID;

/** Lifecycle, deletion, replay and consent regressions for the presentation page. */
public final class IntroManagementTest {
    private static int n;
    interface Checked{void run()throws Exception;}
    static void pass(boolean b,String description){if(!b)throw new AssertionError(description);n++;System.out.println("PASS "+description);}
    static void reject(Checked x,String description)throws Exception{try{x.run();}catch(Exception e){pass(true,description);return;}throw new AssertionError(description);}
    static String id(){return UUID.randomUUID().toString();}
    static IntroBook.Entry record(IntroBook b,String id,String role,String state,long now,String a,String broker,String c){
        IntroBook.Entry e=new IntroBook.Entry(id,role,state,now);e.requester=a;e.broker=broker;e.subject=c;b.add(e);return e;
    }
    static void network( IntroBook b,String op,String id,String peer,boolean direct,boolean mesh,long now)throws Exception{
        IntroFlow.receive(b,IntroWire.parse(IntroWire.event(op,id,"")),peer,"","SELF","",direct,mesh,c->true,now);
    }
    static boolean has(IntroBook b,String peer,String id,String op){return b.out.containsKey(IntroBook.Out.key(peer,id,op));}
    static void test()throws Exception{
        long now=System.currentTimeMillis();String a="requester",broker="broker",c="subject",evil="other";
        IntroBook b=new IntroBook();
        IntroBook.Entry done=record(b,id(),IntroBook.REQUESTER,IntroBook.DONE,now,a,broker,c);
        done.request="sensitive request";done.grant="sensitive grant";done.commit="commit";done.salt="salt";
        IntroBook.Entry refused=record(b,id(),IntroBook.SUBJECT,IntroBook.REFUSED,now,a,broker,c);
        b.queue(broker,"N",refused.id,"");
        IntroBook.Entry todo=record(b,id(),IntroBook.BROKER,IntroBook.CHOOSE,now,a,broker,"");
        IntroBook.Entry wait=record(b,id(),IntroBook.BROKER,IntroBook.WAIT_A,now,a,broker,c);
        b.queue(a,"P",wait.id,"0".repeat(64));
        IntroBook.Entry sent=record(b,id(),IntroBook.BROKER,IntroBook.FORWARDED,now,a,broker,c);
        sent.grant="signed-blob";b.queue(a,"G",sent.id,"signed-blob");
        pass(!b.history(sent)&&b.pendingFor(sent,"G"),"forwarded but unacknowledged grant remains pending");
        pass(b.clearHistory(now)==2&&done.hidden&&refused.hidden&&!todo.hidden&&!wait.hidden&&!sent.hidden,"bulk deletion affects completed and refused entries only");
        pass(done.grant.isEmpty()&&done.request.isEmpty()&&done.salt.isEmpty()&&done.commit.isEmpty()&&done.subject.isEmpty(),"deletion removes sensitive payload and identity fields");
        pass(has(b,broker,refused.id,"N"),"clearing refused history keeps the refusal delivery queued");
        IntroBook restore=IntroBook.decode(b.encode());
        pass(restore.entries.get(done.id).hidden&&restore.entries.get(refused.id).hidden&&restore.entries.get(todo.id).action(),"hidden state persists while live requests remain after restart");
        reject(()->network(restore,"W",todo.id,a,true,false,now),"duplicate W cannot create a second pending record");
        restore.dismiss(restore.entries.get(todo.id),now);
        pass(restore.entries.get(todo.id).hidden&&has(restore,a,todo.id,"N"),"deleting pending action refuses and hides it");
        reject(()->network(restore,"W",todo.id,a,true,false,now),"hidden tombstone prevents a replayed request from becoming visible");
        restore.dismiss(restore.entries.get(wait.id),now);
        pass(!has(restore,a,wait.id,"P")&&has(restore,a,wait.id,"N"),"cancel replaces queued proposal with refusal");
        restore.ack(a,sent.id,"G");
        pass(restore.history(restore.entries.get(sent.id)),"grant becomes history after delivery ACK");
        restore.dismiss(restore.entries.get(sent.id),now);
        IntroBook.Entry relayed=restore.entries.get(sent.id);
        pass(relayed.hidden&&relayed.grant.isEmpty()&&relayed.requester.equals(a)&&relayed.subject.equals(c),"hidden broker keeps only revocation routing after delivery");
        reject(()->network(restore,"N",sent.id,evil,true,false,now),"unrelated peer cannot revoke a hidden broker entry");
        network(restore,"N",sent.id,c,true,false,now);
        pass(relayed.hidden&&relayed.state.equals(IntroBook.REFUSED)&&has(restore,a,sent.id,"N")&&relayed.subject.isEmpty(),"authorized subject revocation still relayed after broker history deletion");
        IntroBook grantBook=new IntroBook();
        IntroBook.Entry grant=record(grantBook,id(),IntroBook.SUBJECT,IntroBook.GRANTED,now,a,broker,c);
        grant.grant="signed-blob";grantBook.queue(broker,"G",grant.id,"signed-blob");
        grantBook.dismiss(grant,now);
        pass(grant.hidden&&grant.state.equals(IntroBook.REFUSED)&&grant.grant.isEmpty()&&!has(grantBook,broker,grant.id,"G")&&has(grantBook,broker,grant.id,"N"),"deleting active authorization revokes local grant and discards outgoing token");
        IntroBook bb=new IntroBook();
        IntroBook.Entry outstanding=record(bb,id(),IntroBook.BROKER,IntroBook.WAIT_C,now,a,broker,c);
        bb.queue(c,"Q",outstanding.id,"proof");
        reject(()->network(bb,"N",outstanding.id,evil,true,false,now),"unrelated authenticated peer cannot cancel active proposal");
        network(bb,"N",outstanding.id,a,true,false,now);
        pass(outstanding.state.equals(IntroBook.REFUSED)&&!has(bb,c,outstanding.id,"Q")&&has(bb,c,outstanding.id,"N"),"requester cancellation stops proof delivery and informs subject");
        IntroBook cc=new IntroBook();
        IntroBook.Entry subject=record(cc,id(),IntroBook.SUBJECT,IntroBook.OFFER_C,now,a,broker,c);
        reject(()->network(cc,"N",subject.id,broker,false,false,now),"cancellation on unapproved route rejected");
        network(cc,"N",subject.id,broker,true,false,now);
        pass(subject.state.equals(IntroBook.REFUSED)&&!subject.action(),"broker cancellation removes subject approval action");
        IntroBook meshBook=new IntroBook();
        IntroBook.Entry mesh=record(meshBook,id(),IntroBook.SUBJECT,IntroBook.GRANTED,now,a,a,c);mesh.direct=true;
        meshBook.queue(a,"G",mesh.id,"signed-blob");
        network(meshBook,"N",mesh.id,a,false,true,now);
        pass(mesh.state.equals(IntroBook.REFUSED)&&!has(meshBook,a,mesh.id,"G"),"group direct cancellation requires mutually accepted mesh route");
        IntroBook again=IntroBook.decode(restore.encode());
        pass(again.entries.get(sent.id).hidden&&has(again,a,sent.id,"N"),"cancellation delivery survives app restart after clearing history");
        pass(again.expire(now+IntroWire.TTL+IntroWire.CLOCK_SKEW+1)&&again.entries.isEmpty()&&again.out.isEmpty()&&again.seen.isEmpty(),"expiration removes replay markers and cancellation queue");
        IntroBook delayed=new IntroBook();
        IntroBook.Entry old=record(delayed,id(),IntroBook.REQUESTER,IntroBook.REFUSED,now-IntroWire.TTL+1000,a,broker,c);
        delayed.dismiss(old,now);
        pass(!delayed.expire(now+2000)&&delayed.entries.containsKey(old.id),"deletion renews a bounded replay marker against delayed peer retries");
        pass(delayed.expire(now+IntroWire.TTL+IntroWire.CLOCK_SKEW+1),"renewed marker expires automatically after deletion");
        IntroBook quota=new IntroBook();
        for(int i=0;i<IntroBook.CAPACITY;i++){IntroBook.Entry e=record(quota,id(),IntroBook.REQUESTER,IntroBook.REFUSED,now,a,broker,c);quota.dismiss(e,now);}
        IntroBook.Entry fresh=record(quota,id(),IntroBook.REQUESTER,IntroBook.WAIT_P,now,a,broker,"");
        pass(quota.entries.size()==IntroBook.CAPACITY+1&&!fresh.hidden&&IntroBook.decode(quota.encode()).entries.size()==IntroBook.CAPACITY+1,"deleted history does not consume the visible introduction quota");
    }
    public static void main(String[] args)throws Exception{test();System.out.println("INTRO MANAGEMENT ASSERTIONS: "+n);}
}
