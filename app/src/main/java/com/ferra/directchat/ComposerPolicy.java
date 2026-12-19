package com.ferra.directchat;

/** Pure interaction policy: blank text never sends; changing media mode does
 * not modify the draft; recording has explicit send/cancel actions. */
final class ComposerPolicy {
    enum Mode { AUDIO, VIDEO, SEND, RECORDING }
    static boolean hasText(CharSequence text){return text!=null&&!text.toString().trim().isEmpty();}
    static Mode primary(CharSequence text,boolean video,boolean recording){
        return recording?Mode.RECORDING:hasText(text)?Mode.SEND:video?Mode.VIDEO:Mode.AUDIO;
    }
    static boolean attachment(Mode mode){return mode==Mode.AUDIO||mode==Mode.VIDEO;}
    static String glyph(Mode mode){switch(mode){case SEND:case RECORDING:return "compose_send";case VIDEO:return "compose_video";default:return "compose_mic";}}
    static boolean safeCaptureName(String name){return name!=null&&name.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.(jpg|mp4)");}
    static boolean videoCaptureName(String name){return safeCaptureName(name)&&name.endsWith(".mp4");}
}
