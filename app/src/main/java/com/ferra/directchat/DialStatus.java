package com.ferra.directchat;
import java.io.*;
import java.net.*;
import java.security.*;

/** Local diagnostics only. No raw addresses, payloads, exception messages or logs. */
final class DialStatus {
    static final int MAX_DIALS=2, SOCKS_TIMEOUT=125000, AUTH_TIMEOUT=60000, DEADLINE=190000;
    enum Phase { ROUTE, AUTH }
    static String phase(Phase phase){return phase==Phase.AUTH?"Verifica identità cifrata":"Ricerca percorso Onion";}
    static final class Reply extends IOException {
        final int code;
        Reply(int code){super("SOCKS "+Integer.toHexString(code));this.code=code;}
    }
    static String failure(Phase phase,Throwable error){
        if(error instanceof Reply){
            switch(((Reply)error).code){
                case 0xF0:return "Servizio Onion non trovato (F0). Il destinatario potrebbe essere offline o non ancora pubblicato.";
                case 0xF1:return "Descrittore Onion non valido (F1).";
                case 0xF2:return "Introduzione Onion non riuscita (F2). Il servizio potrebbe essersi disconnesso.";
                case 0xF3:return "Collegamento Tor al servizio non riuscito (F3).";
                case 0xF4:case 0xF5:return "Autorizzazione Onion mancante o non valida (F4/F5).";
                case 0xF6:return "Indirizzo Onion non valido (F6). Verifica l’invito.";
                case 0xF7:return "Tempo esaurito nelle introduzioni Onion (F7).";
                case 0x04:return "Servizio Onion non raggiungibile (04).";
                case 0x05:return "Collegamento Onion rifiutato (05).";
                case 0x06:return "Tempo esaurito nel collegamento Onion (06).";
                default:return "Tor non ha stabilito il collegamento (SOCKS "+Integer.toHexString(((Reply)error).code).toUpperCase(java.util.Locale.ROOT)+").";
            }
        }
        if(error instanceof SocketTimeoutException)return phase==Phase.AUTH?"Tempo esaurito nella verifica del contatto.":"Tempo esaurito nella ricerca del percorso Onion.";
        if(error instanceof GeneralSecurityException||error instanceof SecurityException||error instanceof IllegalArgumentException)return phase==Phase.AUTH?"Verifica dell’identità o autorizzazione non riuscita.":"Invito o indirizzo Onion non valido.";
        if(error instanceof ConnectException)return "Proxy Tor locale non raggiungibile.";
        if(error instanceof EOFException)return phase==Phase.AUTH?"Il destinatario ha chiuso il collegamento prima della verifica.":"Il collegamento Onion è stato chiuso.";
        return phase==Phase.AUTH?"Connessione chiusa durante la verifica.":"Connessione Tor interrotta.";
    }
    static long retryDelay(int failures,boolean urgent){
        int shift=Math.min(3,Math.max(0,failures-1));
        return Math.min(120000L,(urgent?10000L:20000L)<<shift);
    }
    private DialStatus(){}
}
