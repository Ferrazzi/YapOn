package com.ferra.directchat;
import java.util.*;

/** Optional real-time metadata. No history, acknowledgements, file names or draft text. */
final class ActivityWire {
    // A domain-separated digest of the freshly generated ephemeral public
    // key occupies the old 64-bit random tail. Legacy prefixes stay intact,
    // a legacy random nonce matches only with probability 2^-64, and the
    // signature authenticates capability and ephemeral key together.
    static String nonce(String eph)throws java.security.GeneralSecurityException{return ReactionWire.FEATURE+SignalCrypto.hex(SignalCrypto.sha(SignalCrypto.bytes("YapOn/2.8/activity/"+eph))).substring(0,16);}
    static boolean supports(String n,String eph){
        if(!ReactionWire.supports(n)||eph==null||!eph.matches("[0-9a-f]{64}"))return false;
        try{return nonce(eph).equals(n);}catch(java.security.GeneralSecurityException e){return false;}
    }
    static final int NONE=0,TYPING=1,RECORDING=2,ATTACHMENT=3;
    static final long TYPING_TTL=6000,REMOTE_TTL=10000,HEARTBEAT=3000,QUEUE_TTL=4000;
    static boolean control(String s){return s!=null&&s.startsWith("Y ");}
    static String permission(boolean enabled){return "Y P "+(enabled?"1":"0");}
    static String activity(String scope,int kind){
        if(!scope.equals("-"))FileWire.uuid(scope);
        if(kind<NONE||kind>ATTACHMENT)throw new IllegalArgumentException();
        return "Y A "+scope+" "+kind;
    }
    static void validate(String s){
        if("Y P 0".equals(s)||"Y P 1".equals(s))return;
        if(s==null||s.length()>43)throw new IllegalArgumentException();
        String[] a=s.split(" ",-1);
        if(a.length!=4||!a[0].equals("Y")||!a[1].equals("A")||!a[3].matches("[0-3]")||!activity(a[2],Integer.parseInt(a[3])).equals(s))throw new IllegalArgumentException();
    }
    static String scope(String s){return s.split(" ",-1)[2];}
    static int kind(String s){return s.charAt(s.length()-1)-'0';}
    static boolean fresh(long start,long now,long ttl){return start>=0&&now>=start&&now-start<ttl;}
    static boolean allowed(boolean local,boolean peer,boolean authenticated){return local&&peer&&authenticated;}
    static final class Pulse {
        final int kind; final long at;
        Pulse(int k,long t){kind=k;at=t;}
        boolean active(long now){return kind!=NONE&&fresh(at,now,REMOTE_TTL);}
        boolean due(int k,long now){return kind!=k||!fresh(at,now,HEARTBEAT);}
    }
    /** Coalesced, expiring traffic separate from durable messages. Only the latest
     * per scope survives a busy writer. Permission is sent before pulses. */
    static final class Queue {
        private final LinkedHashMap<String,Pulse> entries=new LinkedHashMap<>();
        private String preference;
        synchronized void permission(boolean enabled){preference=ActivityWire.permission(enabled);if(!enabled)entries.clear();}
        synchronized void put(String scope,int kind,long now){if(entries.size()>=8&&!entries.containsKey(scope))entries.remove(entries.keySet().iterator().next());entries.put(scope,new Pulse(kind,now));}
        synchronized String poll(long now){
            if(preference!=null){String result=preference;preference=null;return result;}
            Iterator<Map.Entry<String,Pulse>> i=entries.entrySet().iterator();
            while(i.hasNext()){Map.Entry<String,Pulse> e=i.next();i.remove();if(fresh(e.getValue().at,now,QUEUE_TTL))return activity(e.getKey(),e.getValue().kind);}
            return null;
        }
        synchronized void clear(){entries.clear();}
        synchronized void discard(String scope){entries.remove(scope);}
    }
}
