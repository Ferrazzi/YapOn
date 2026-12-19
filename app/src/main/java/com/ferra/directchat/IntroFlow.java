package com.ferra.directchat;
import java.util.function.Predicate;
/** Pure deterministic receive-side state machine, called only after the
 * transport authenticates the sending peer. Caller commits before ACK. */
final class IntroFlow {
    static void receive(IntroBook book,IntroWire.Event event,String peer,String peerOnion,String self,String selfPub,boolean direct,boolean mesh,Predicate<String> privateContact,long now)throws Exception{
        String id=event.id;
                IntroBook.Entry e=book.entries.get(id);
                if(e!=null&&e.hidden&&!event.op.equals("N"))throw new SecurityException();
                switch(event.op){
                    case "W":
                        if(!direct||e!=null)throw new SecurityException();
                        e=new IntroBook.Entry(id,IntroBook.BROKER,IntroBook.CHOOSE,now);e.broker=self;e.requester=peer;book.add(e);break;
                    case "P":
                        if(!direct)throw new SecurityException();
                        if(e==null){e=new IntroBook.Entry(id,IntroBook.REQUESTER,IntroBook.WAIT_P,now);e.broker=peer;e.requester=self;book.add(e);}
                        if(!e.role.equals(IntroBook.REQUESTER)||!e.state.equals(IntroBook.WAIT_P)||!e.broker.equals(peer))throw new SecurityException();
                        e.commit=event.body;e.state=IntroBook.OFFER_A;break;
                    case "A":
                        if(!direct||e==null||!e.role.equals(IntroBook.BROKER)||!e.state.equals(IntroBook.WAIT_A)||!e.requester.equals(peer)||!privateContact.test(e.subject))throw new SecurityException();
                        IntroWire.Request req=IntroWire.parseRequest(event.body,now);
                        if(!req.id.equals(id)||!req.code.equals(peer)||!req.onion.equals(peerOnion)||!req.broker.equals(self)||!req.commit.equals(e.commit))throw new SecurityException();
                        e.request=req.raw;e.state=IntroBook.WAIT_C;book.queue(e.subject,"Q",id,IntroWire.proof(req,e.salt));break;
                    case "Q":case "J":
                        if(e!=null||event.op.equals("Q")&&!direct||event.op.equals("J")&&!mesh)throw new SecurityException();
                        String[] proof=IntroWire.splitProof(event.body);IntroWire.Request r=IntroWire.parseRequest(proof[0],now);boolean meshRequest=event.op.equals("J");
                        if(!r.id.equals(id)||!r.broker.equals(meshRequest?self:peer)||r.code.equals(self)||!meshRequest&&r.code.equals(peer)||meshRequest&&(!r.code.equals(peer)||!r.onion.equals(peerOnion))||!IntroWire.commitment(id,selfPub,proof[1]).equals(r.commit))throw new SecurityException();
                        e=new IntroBook.Entry(id,IntroBook.SUBJECT,IntroBook.OFFER_C,now);e.direct=meshRequest;e.broker=peer;e.requester=r.code;e.subject=self;e.request=r.raw;e.commit=r.commit;e.salt=proof[1];book.add(e);break;
                    case "G":
                        if(e==null)throw new SecurityException();
                        IntroWire.Request pending=IntroWire.parseRequest(e.request,now);IntroWire.Grant grant=IntroWire.parseGrant(event.body,pending,now);
                        if(!grant.id.equals(id))throw new SecurityException();
                        if(e.role.equals(IntroBook.BROKER)&&e.state.equals(IntroBook.WAIT_C)&&direct&&peer.equals(e.subject)&&grant.code.equals(peer)&&grant.onion.equals(peerOnion)){
                            e.grant=grant.raw;e.state=IntroBook.FORWARDED;book.queue(e.requester,"G",id,e.grant);
                        }else if(e.role.equals(IntroBook.REQUESTER)&&e.state.equals(IntroBook.WAIT_GRANT)&&peer.equals(e.broker)&&pending.code.equals(self)&&(!e.direct||grant.code.equals(peer)&&grant.onion.equals(peerOnion))){
                            e.subject=grant.code;e.grant=grant.raw;e.state=IntroBook.READY;
                        }else throw new SecurityException();break;
                    case "N":
                        if(e==null||!direct&&!(e.direct&&mesh))throw new SecurityException();
                        book.remoteRefused(e,peer,direct);break;
                    default:throw new SecurityException();
                }
        book.remember(peer,event);
    }
}
