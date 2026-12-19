package com.ferra.directchat;

/** Local, monotonic scheduling only. No external directory, push or mailbox. */
final class BackgroundDelivery {
    static final long PROBE_INTERVAL=120_000L,GLOBAL_PROBE_GAP=25_000L;
    static final long BOOTSTRAP_WATCHDOG=180_000L,PUBLISH_WATCHDOG=300_000L;
    private long lastProbe=-GLOBAL_PROBE_GAP;
    private long badSince=-1;private int badKind, recoveries;
    boolean canProbe(long now,long lastAttempt,int failures,boolean hasDial,boolean hasRoom){
        if(hasDial||!hasRoom||now-lastProbe<GLOBAL_PROBE_GAP)return false;
        long interval=Math.min(480_000L,PROBE_INTERVAL<<Math.min(2,Math.max(0,failures-1)));
        return lastAttempt<0||now-lastAttempt>=interval;
    }
    void probed(long now){lastProbe=now;}
    /** A new network / explicit start clears elapsed outage time, never consent. */
    void newNetwork(){badSince=-1;badKind=0;recoveries=0;}
    void restarted(){badSince=-1;badKind=0;}
    boolean shouldRecover(long now,boolean online,boolean ready,boolean published,boolean busy){
        if(!online){badSince=-1;badKind=0;return false;}
        int kind=!ready?1:!published?2:0;
        if(kind==0){newNetwork();return false;}
        if(kind!=badKind||badSince<0){badKind=kind;badSince=now;}
        if(busy)return false;
        long delay=(kind==1?BOOTSTRAP_WATCHDOG:PUBLISH_WATCHDOG)<<Math.min(2,recoveries);
        if(now-badSince<delay)return false;
        recoveries=Math.min(2,recoveries+1);badSince=now;return true;
    }
}
