package com.ferra.directchat;
/** Pure policy for the durable outgoing queue. Old unacknowledged sends are
 * intentionally ambiguous, since an acknowledgement may have been lost. */
final class OutboxPolicy {
    static boolean pendingSend(boolean outgoing,int revocation,boolean delivered,boolean declined){
        return outgoing&&revocation==DeleteWire.NONE&&!delivered&&!declined;
    }
    static boolean attemptedOnLoad(boolean outgoing,boolean hasMarker,boolean marker,boolean sent,boolean delivered){
        return outgoing&&(!hasMarker||marker||sent||delivered);
    }
    static boolean needsRemoteDelete(boolean group,boolean attempted,boolean sent,boolean delivered,int attemptedMembers){
        return group?attemptedMembers>0:attempted||sent||delivered;
    }
    static String suffix(int sends,int revocations){
        String s=sends==0?"":sends==1?" · 1 invio in coda":" · "+sends+" invii in coda";
        return s+(revocations==0?"":revocations==1?" · 1 cancellazione in attesa":" · "+revocations+" cancellazioni in attesa");
    }
}
