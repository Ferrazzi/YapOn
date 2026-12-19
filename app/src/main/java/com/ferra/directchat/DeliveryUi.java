package com.ferra.directchat;

/** Presentation only: never changes delivery, retries, or receipt semantics. */
final class DeliveryUi {
    enum State { PAUSED, NO_NETWORK, STARTING, UNAVAILABLE, QUEUED, PREPARING, SENDING, CONFIRMING }
    static String unavailable(String name,boolean group){
        return group?"Destinatari non disponibili":name+" non è disponibile";
    }
    static String header(State state,String name,boolean group){
        switch(state){
            case PAUSED:return "Connessione sospesa";
            case NO_NETWORK:return "Internet non disponibile";
            case STARTING:return "Connessione in corso";
            case UNAVAILABLE:return unavailable(name,group);
            default:return "Chat privata";
        }
    }
    static String message(State state,String name,boolean group,long retrySeconds){
        switch(state){
            case PAUSED:return "Invio in coda · connessione sospesa";
            case NO_NETWORK:return "Invio in coda · Internet non disponibile";
            case STARTING:return "Invio in coda · connessione in corso";
            case UNAVAILABLE:return unavailable(name,group)+"\nInvio in coda · "+(retrySeconds>0?"riprovo tra "+retrySeconds+" s":"riprovo automaticamente");
            case PREPARING:return "Preparazione allegato…";
            case SENDING:return "Invio in corso…";
            case CONFIRMING:return "In attesa di conferma";
            default:return "Invio in coda";
        }
    }
    static boolean showProgress(State state){return state==State.SENDING||state==State.CONFIRMING;}
    static long secondsUntilRetry(long last,long delay,long now){
        if(last<0)return 0;
        long remaining=last+delay-now;
        return remaining<=0?0:1+(remaining-1)/1000;
    }
    private DeliveryUi(){}
}
