package com.ferra.directchat;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
/** A local deep link carries the original signed capability, never a lookup request. */
final class InviteLink {
    static final String PREFIX="veylo://invite/";
    static String make(String raw)throws Exception{
        TorInvite.parse(raw);return PREFIX+Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.US_ASCII));
    }
    static TorInvite parse(String input)throws Exception{
        if(input==null||input.length()>2048)throw new IllegalArgumentException();
        String s=input.trim();if(s.startsWith(PREFIX)){
            String encoded=s.substring(PREFIX.length());
            if(!encoded.matches("[A-Za-z0-9_-]{1,1400}"))throw new IllegalArgumentException();
            byte[] data=Base64.getUrlDecoder().decode(encoded);
            if(!Base64.getUrlEncoder().withoutPadding().encodeToString(data).equals(encoded))throw new IllegalArgumentException();
            s=new String(data,StandardCharsets.US_ASCII);
        }
        return TorInvite.parse(s);
    }
}
