package com.ferra.directchat;
public final class OutboxPolicyTest {
    static int checks;
    static void pass(boolean b,String description){if(!b)throw new AssertionError(description);checks++;System.out.println("PASS "+description);}
    public static void main(String[] args){
        pass(OutboxPolicy.pendingSend(true,DeleteWire.NONE,false,false),"unsent outgoing message appears in outbox");
        pass(!OutboxPolicy.pendingSend(false,DeleteWire.NONE,false,false),"received message never appears in outbox");
        pass(!OutboxPolicy.pendingSend(true,DeleteWire.NONE,true,false),"delivered message cannot be cancelled as queued");
        pass(!OutboxPolicy.pendingSend(true,DeleteWire.NONE,false,true),"failed or declined message is not automatically queued");
        pass(!OutboxPolicy.pendingSend(true,DeleteWire.PENDING,false,false),"deletion tombstone counted separately");
        pass(!OutboxPolicy.attemptedOnLoad(true,true,false,false,false),"new never-attempted send remains known after restart");
        pass(OutboxPolicy.attemptedOnLoad(true,false,false,false,false),"legacy pending send conservatively considered possibly transmitted");
        pass(OutboxPolicy.attemptedOnLoad(true,true,true,false,false),"pre-enqueue attempt marker survives process death");
        pass(OutboxPolicy.attemptedOnLoad(true,true,false,true,false)&&OutboxPolicy.attemptedOnLoad(true,true,false,false,true),"sent and delivered always imply possible transmission");
        pass(!OutboxPolicy.needsRemoteDelete(false,false,false,false,0),"never-transmitted direct message is eliminated locally without remote request");
        pass(OutboxPolicy.needsRemoteDelete(false,true,false,false,0),"attempted message may require remote deletion even without acknowledgement");
        pass(OutboxPolicy.needsRemoteDelete(false,false,true,false,0)&&OutboxPolicy.needsRemoteDelete(false,false,false,true,0),"sent/delivered direct messages cannot be silently considered unsent");
        pass(!OutboxPolicy.needsRemoteDelete(true,false,false,false,0),"never-attempted group send needs no revocation");
        pass(OutboxPolicy.needsRemoteDelete(true,false,false,false,1),"partially attempted group send needs remote deletion");
        pass(OutboxPolicy.suffix(0,0).isEmpty(),"empty outbox removes notification count");
        pass(OutboxPolicy.suffix(2,2).equals(" · 2 invii in coda · 2 cancellazioni in attesa"),"send and revocation counters are distinct");
        pass(OutboxPolicy.suffix(0,1).equals(" · 1 cancellazione in attesa"),"notification acknowledges deletion request without claiming an outgoing message");
        pass(OutboxPolicy.suffix(1,0).equals(" · 1 invio in coda"),"single pending send counter");
        System.out.println("OUTBOX ASSERTIONS: "+checks);
    }
}
