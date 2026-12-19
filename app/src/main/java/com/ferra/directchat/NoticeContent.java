package com.ferra.directchat;
/** No sender or body in private notification fields, even if caller supplies both. */
final class NoticeContent {
    final String title,text,generic;final boolean preview;
    private NoticeContent(String title,String text,String generic,boolean preview){this.title=title;this.text=text;this.generic=generic;this.preview=preview;}
    static NoticeContent build(boolean full,int unread,String name,String body){
        String generic=unread>1?unread+" nuovi messaggi privati":"Nuovo messaggio privato";
        if(!full)return new NoticeContent("YapOn",generic,generic,false);
        String sender=name==null||name.trim().isEmpty()?"YapOn":name;
        String text=body==null||body.trim().isEmpty()?"Messaggio ricevuto":body;if(text.length()>4096)text=text.substring(0,4096);
        return new NoticeContent(sender,text,generic,true);
    }
    static String routeKey(String code,String id)throws Exception{return SignalCrypto.hex(SignalCrypto.sha(SignalCrypto.bytes(code+":"+id)));}
}
