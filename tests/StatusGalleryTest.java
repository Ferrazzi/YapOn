package com.ferra.directchat;
import java.util.*;

public final class StatusGalleryTest {
    private static int n;
    static void check(boolean b,String description){if(!b)throw new AssertionError(description);System.out.println("PASS "+description);n++;}
    static void reject(String f){try{TorCipher.validateFrame(f);throw new AssertionError(f);}catch(IllegalArgumentException expected){check(true,"invalid control rejected: "+f);}}
    public static void main(String[] args)throws Exception{
        String id=UUID.randomUUID().toString();
        String nonce=StatusWire.nonce();
        check(StatusWire.supports(nonce)&&nonce.length()==64,"signed handshake nonce supports v1.1 with 192 random bits");
        check(!nonce.equals(StatusWire.nonce()),"feature nonce retains randomness");
        check(!StatusWire.supports("0".repeat(64)),"legacy nonce does not enable new frames");
        check(!StatusWire.supports(nonce.substring(0,63)),"truncated feature marker rejected");
        String hidden=StatusWire.state(true,false,true);
        check(hidden.equals("S 1 0 0"),"online disabled never reveals foreground state");
        check(StatusWire.state(false,true,false).equals("S 0 1 0"),"background service is not online");
        check(StatusWire.state(true,true,true).equals("S 1 1 1"),"foreground with opt-in reports online");
        TorCipher.validateFrame(hidden);TorCipher.validateFrame("R "+id);TorCipher.validateFrame("Q "+id);check(true,"strict valid privacy and read frames");
        reject("S 1 0 1");reject("S 1 1 2");reject("R not-a-uuid");reject("Q "+id+" extra");
        check(StatusWire.canShareReceipt(true,true,true),"mutual read consent permits receipt");
        check(!StatusWire.canShareReceipt(false,true,true)&&!StatusWire.canShareReceipt(true,true,false)&&!StatusWire.canShareReceipt(true,false,true),"receipt blocked when either setting off or remote not negotiated");
        check(StatusWire.canQueueReceipt(true,false,false,false,false),"persist locally viewed message when disconnected");
        check(!StatusWire.canQueueReceipt(false,false,false,false,false),"privacy off prevents offline receipt queue");
        check(!StatusWire.canQueueReceipt(true,true,false,false,false),"legacy session never receives new receipts");
        check(!StatusWire.canQueueReceipt(true,true,true,true,false),"remote opt-out prevents receipt queue");
        check(StatusWire.canQueueReceipt(true,true,true,false,false),"modern session can queue while waiting for privacy state");
        check(StatusWire.online(true,true,true,1000,2000),"fresh opted-in foreground presence visible");
        check(!StatusWire.online(false,true,true,1000,2000)&&!StatusWire.online(true,false,true,1000,2000),"both sides must opt into online display");
        check(!StatusWire.online(true,true,true,1000,52000),"stale presence expires instead of returning false online");
        check(!StatusWire.online(true,true,false,1000,2000),"background not online");
        check(!StatusWire.visibleEnough(200,20,200,100,300),"partially hidden bubble is not read");
        check(StatusWire.visibleEnough(200,90,200,100,300),"visible bubble qualifies for read");
        check(StatusWire.visibleEnough(200,260,200,1000,300),"tall image can be read when most of viewport shows it");
        check(!StatusWire.visibleEnough(200,0,200,100,300),"offscreen message is not read");
        long now=1_800_000_000_000L;
        GalleryRecent g=new GalleryRecent(3,now);
        g.add(2,now-90_000,now/1000,0); // old photo copied into storage
        g.add(1,now-1_000,(now-30_000)/1000,0); // most recent real capture
        g.add(9,0,(now-3_000)/1000,0); // no EXIF use added
        g.add(8,now-4_000,0,0);
        g.add(12,Long.MAX_VALUE,0,0); // invalid future metadata
        check(g.ids().equals(Arrays.asList(1L,9L,8L)),"actual date sorting overrides provider order and respects bound");
        GalleryRecent tie=new GalleryRecent(2,now);tie.add(2,0,0,(now-1000)/1000);tie.add(7,0,0,(now-1000)/1000);tie.add(1,0,0,0);
        check(tie.ids().equals(Arrays.asList(7L,2L)),"modified date fallback and stable ID tie-breaker");
        System.out.println("STATUS/GALLERY ASSERTIONS: "+n);
    }
}
