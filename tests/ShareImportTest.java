package com.ferra.directchat;
import java.util.*;
import java.nio.charset.StandardCharsets;

public final class ShareImportTest {
    static int checks;
    static void check(boolean b,String name){if(!b)throw new AssertionError(name);checks++;System.out.println("PASS "+name);}
    static void reject(Runnable r,String name){try{r.run();throw new AssertionError(name);}catch(IllegalArgumentException e){check(true,name);}}
    public static void main(String[] args)throws Exception{
        String pkg="com.ferra.directchat";
        check(ShareRules.allowedUri("content","com.android.providers.media",pkg),"external content authority");
        for(String scheme:new String[]{"file","https","http","intent","data"})check(!ShareRules.allowedUri(scheme,"external",pkg),"reject "+scheme);
        check(!ShareRules.allowedUri("content",pkg,pkg),"reject own authority");
        check(!ShareRules.allowedUri("content",pkg+".clipboard",pkg),"reject private clipboard");
        check(!ShareRules.allowedUri("content",pkg.toUpperCase(Locale.ROOT)+".capture",pkg),"reject case variants");
        check(!ShareRules.allowedUri("content","10@external",pkg),"reject cross-user URI");
        check(!ShareRules.allowedUri("content",null,pkg),"reject missing authority");
        String text="https://example.test/abc\nCiao 👋";
        check(ShareRules.splitText(text).equals(Collections.singletonList(text)),"link and Unicode preserved");
        String longText="a".repeat(4095)+"🙂"+"é".repeat(4000);
        List<String> split=ShareRules.splitText(longText);
        check(String.join("",split).equals(longText),"split preserves all codepoints");
        check(split.stream().allMatch(s->s.getBytes(StandardCharsets.UTF_8).length<=4096),"wire UTF-8 limit per frame");
        check(ShareRules.splitText(null).isEmpty()&&ShareRules.splitText("  ").isEmpty(),"empty text");
        reject(()->ShareRules.splitText("é".repeat(16385)),"oversized UTF-8 rejected");
        reject(()->ShareRules.splitText("\ud800"),"unpaired surrogate rejected");
        check(ShareRules.splitText("x".repeat(32768)).size()==8,"maximum text");
        check(ShareRules.kind("IMAGE/JPEG").equals("PHOTO"),"photo classification");
        check(ShareRules.kind("audio/mp4").equals("AUDIO"),"audio classification");
        for(String mime:new String[]{"video/mp4","application/pdf","text/vcard","image/svg+xml","image/gif"})check(ShareRules.kind(mime).equals("FILE"),"file "+mime);
        check(ShareRules.mime(LocationPacket.MIME).equals("application/octet-stream"),"external cannot masquerade as internal location packet");
        check(ShareRules.mime("x/y;z").equals("application/octet-stream"),"invalid MIME normalized");
        check(ShareRules.capacity(1979,1,20),"batch fits conversation");
        check(!ShareRules.capacity(1980,1,20),"batch over capacity");
        check(!ShareRules.capacity(0,0,21),"too many attachments");
        check(!ShareRules.capacity(0,0,0),"empty share rejected");
        String uuid=UUID.randomUUID().toString(),hash="a".repeat(64);
        BlobStore.Meta meta=new BlobStore.Meta(uuid,10,hash);
        ShareRules.Attachment a=new ShareRules.Attachment("PHOTO","../foo.jpg","image/jpeg",meta);
        check(!a.name.contains("/"),"attachment name sanitized");
        reject(()->new ShareRules.Attachment("AVATAR","foo","image/jpeg",meta),"no avatar injection");
        reject(()->new ShareRules.Attachment("PHOTO","foo","image/png",meta),"photo must be normalized jpeg");
        reject(()->new ShareRules.Attachment("FILE","foo",LocationPacket.MIME,meta),"location injection rejected");
        System.out.println("PASS: "+checks+" share assertions");
    }
}
