package com.ferra.directchat;

/** Capability marker is signed as part of the existing handshake nonce.
 * 192 random bits remain. Old peers accept the nonce and continue using 1.0 frames.
 * A new frame is emitted ONLY if both peers advertise support. */
final class StatusWire {
    private static final String FEATURE="5645594c4f313100"; // VEYLO11\0 in hex
    static String nonce(){return FEATURE+SignalCrypto.hex(SignalCrypto.random(24));}
    static boolean supports(String nonce){return nonce!=null&&nonce.matches("[0-9a-f]{64}")&&nonce.startsWith(FEATURE);}
    static String state(boolean receipts,boolean presence,boolean foreground){return "S "+(receipts?"1":"0")+" "+(presence?"1":"0")+" "+(presence&&foreground?"1":"0");}
    static boolean isControl(String text){return text!=null&&(text.startsWith("S ")||text.startsWith("R ")||text.startsWith("Q "));}
    static void validate(String text){
        if(text.startsWith("S ")){if(!text.matches("S [01] [01] [01]")||(text.charAt(4)=='0'&&text.charAt(6)=='1'))throw new IllegalArgumentException("Invalid privacy state");return;}
        if((text.startsWith("R ")||text.startsWith("Q "))&&text.length()==38){FileWire.uuid(text.substring(2));return;}
        throw new IllegalArgumentException("Invalid status frame");
    }
    static boolean visibleEnough(int visibleWidth,int visibleHeight,int bubbleWidth,int bubbleHeight,int viewportHeight){
        return bubbleWidth>0&&bubbleHeight>0&&viewportHeight>0&&visibleWidth>=bubbleWidth*.60&&visibleHeight>=Math.min(bubbleHeight,viewportHeight)*.60;
    }
    static boolean canQueueReceipt(boolean local,boolean connected,boolean supports,boolean remoteKnown,boolean remoteAllows){
        return local&&(!connected||(supports&&(!remoteKnown||remoteAllows)));
    }
    static boolean canShareReceipt(boolean local,boolean remoteKnown,boolean remote){return local&&remoteKnown&&remote;}
    static boolean online(boolean local,boolean remoteOptIn,boolean remoteOpen,long updated,long now){return local&&remoteOptIn&&remoteOpen&&updated>=0&&now>=updated&&now-updated<=50000;}
}
