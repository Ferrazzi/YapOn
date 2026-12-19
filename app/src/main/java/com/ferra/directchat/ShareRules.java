package com.ferra.directchat;

import java.util.*;
import java.nio.charset.StandardCharsets;

/** Untrusted inbound Sharesheet data must not acquire internal attachment semantics. */
final class ShareRules {
    static final int MAX_FILES=20,MAX_TEXT=32768,FRAME_TEXT=4096;
    static boolean allowedUri(String scheme,String authority,String own){
        return "content".equals(scheme)&&authority!=null&&!authority.isEmpty()&&authority.indexOf('@')<0
            &&!authority.equalsIgnoreCase(own)&&!authority.toLowerCase(Locale.ROOT).startsWith(own.toLowerCase(Locale.ROOT)+".");
    }
    static List<String> splitText(String raw){
        ArrayList<String> chunks=new ArrayList<>();if(raw==null||raw.isEmpty()||raw.trim().isEmpty())return chunks;
        if(raw.length()>MAX_TEXT||raw.getBytes(StandardCharsets.UTF_8).length>MAX_TEXT)throw new IllegalArgumentException("Testo troppo lungo");
        int start=0,bytes=0;
        for(int i=0;i<raw.length();){
            int cp=raw.codePointAt(i),len=Character.charCount(cp);
            if(cp>=0xd800&&cp<=0xdfff)throw new IllegalArgumentException("Testo non valido");
            int n=cp<=0x7f?1:cp<=0x7ff?2:cp<=0xffff?3:4;
            if(bytes+n>FRAME_TEXT){chunks.add(raw.substring(start,i));start=i;bytes=0;}
            bytes+=n;i+=len;
        }
        if(start<raw.length())chunks.add(raw.substring(start));for(String part:chunks)if(part.trim().isEmpty())throw new IllegalArgumentException("Segmento di testo vuoto");return chunks;
    }
    static String mime(String type){
        String m=FileWire.safeMime(type);return LocationPacket.MIME.equals(m)?"application/octet-stream":m;
    }
    static String kind(String mime){
        String m=mime(mime);
        if(m.equals("image/jpeg")||m.equals("image/png")||m.equals("image/webp")||m.equals("image/heic")||m.equals("image/heif")||m.equals("image/bmp"))return "PHOTO";
        return m.startsWith("audio/")?"AUDIO":"FILE";
    }
    static boolean capacity(int existing,int text,int attachments){return existing>=0&&text>=0&&text<=MAX_TEXT/FRAME_TEXT+1&&attachments>=0&&attachments<=MAX_FILES&&text+attachments>0&&(long)existing+text+attachments<=2000;}
    static final class Attachment {
        final String kind,name,mime;final BlobStore.Meta meta;
        Attachment(String kind,String name,String mime,BlobStore.Meta meta){
            if(meta==null||!("PHOTO".equals(kind)||"AUDIO".equals(kind)||"FILE".equals(kind))||meta.size>FileWire.limit(kind)||LocationPacket.MIME.equals(mime)||"PHOTO".equals(kind)&&!"image/jpeg".equals(mime))throw new IllegalArgumentException();
            this.kind=kind;this.name=FileWire.safeName(name);this.mime=mime(mime);this.meta=meta;
        }
    }
}
