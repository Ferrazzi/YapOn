package com.ferra.directchat;
/** Requests and acknowledgements are authenticated in the same peer session.
 * The signed capability marker keeps old releases from seeing new frames. */
final class DeleteWire {
    static final String FEATURE="5645594c4f313100"+"564c3133"; // VEYLO11\0 + VL13
    static String nonce(){return FEATURE+SignalCrypto.hex(SignalCrypto.random(20));}
    static boolean supports(String nonce){return nonce!=null&&nonce.matches("[0-9a-f]{64}")&&nonce.startsWith(FEATURE);}
    static boolean isControl(String frame){return frame!=null&&(frame.startsWith("D ")||frame.startsWith("H "));}
    static void validate(String frame){if(!isControl(frame)||frame.length()!=38)throw new IllegalArgumentException("Invalid deletion frame");FileWire.uuid(frame.substring(2));}
    static String request(String id){return "D "+FileWire.uuid(id);}
    static String ack(String id){return "H "+FileWire.uuid(id);}
    /** A peer may revoke its own message, not one authored by the local device. */
    static boolean permits(boolean existing,boolean outgoing){return !existing||!outgoing;}
    static final int MAX_REVOKED=4000;
    static final int NONE=0, PENDING=1, CONFIRMED=2, UNSUPPORTED=3;
}
