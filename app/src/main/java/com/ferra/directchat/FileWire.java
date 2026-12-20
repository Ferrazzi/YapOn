package com.ferra.directchat;
import java.util.*;
import java.nio.charset.StandardCharsets;
/** Strict wire grammar. All F frames are direct-only. */
final class FileWire {
    static final int MAX_FRAME=11600,AVATAR_LIMIT=256*1024,PHOTO_LIMIT=BlobStore.MAX,AUDIO_LIMIT=BlobStore.MAX;
    final String op,id,kind,name,mime,hash,group;final long size;final int index;final byte[] data;
    private FileWire(String op,String id,String kind,String name,String mime,String hash,long size,int index,byte[] data){this(op,id,kind,name,mime,hash,size,index,data,"");}
    private FileWire(String op,String id,String kind,String name,String mime,String hash,long size,int index,byte[] data,String group){this.group=group;this.op=op;this.id=id;this.kind=kind;this.name=name;this.mime=mime;this.hash=hash;this.size=size;this.index=index;this.data=data;}
    static String uuid(String s){if(s==null||!s.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))throw new IllegalArgumentException("ID non valido");return s;}
    static int limit(String kind){switch(kind){case "AVATAR":return AVATAR_LIMIT;case "PHOTO":return PHOTO_LIMIT;case "AUDIO":return AUDIO_LIMIT;case "FILE":return BlobStore.MAX;default:throw new IllegalArgumentException("Tipo non valido");}}
    static String safeName(String v){
        if(v==null)v="allegato";v=v.replaceAll("[\\p{Cntrl}\\p{Cf}\\\\/:*?\"<>|]","_").trim();
        if(v.equals(".")||v.equals("..")||v.isEmpty())v="allegato";if(v.length()>100)v=v.substring(0,100);return v;
    }
    static String safeMime(String v){if(v==null||!v.matches("[a-zA-Z0-9!#$&^_.+-]{1,60}/[a-zA-Z0-9!#$&^_.+-]{1,70}"))return "application/octet-stream";return v.toLowerCase(Locale.ROOT);}
    static String b64(String str){return Base64.getUrlEncoder().withoutPadding().encodeToString(SignalCrypto.bytes(str));}
    static String str(String encoded){return new String(Base64.getUrlDecoder().decode(encoded),StandardCharsets.UTF_8);}
    static String offer(String id,String kind,String name,String mime,long size,String hash){return "F O "+uuid(id)+" "+kind+" "+size+" "+hash+" "+b64(safeName(name))+" "+b64(safeMime(mime));}
    static String groupOffer(String id,String kind,String name,String mime,long size,String hash,String group){return offer(id,kind,name,mime,size,hash)+" "+uuid(group);}
    static String data(String id,int index,byte[] data){return "F D "+uuid(id)+" "+index+" "+Base64.getUrlEncoder().withoutPadding().encodeToString(data);}
    static String req(String id,int next){return "F R "+uuid(id)+" "+next;}
    static String end(String id){return "F E "+uuid(id);}
    static String result(String id,boolean ok){return "F "+(ok?"K ":"N ")+uuid(id);}
    static int count(long size){return (int)((size+BlobStore.CHUNK-1)/BlobStore.CHUNK);}
    static FileWire parse(String s){
        if(s==null||s.length()>MAX_FRAME||!s.startsWith("F "))throw new IllegalArgumentException("Frame non valido");
        String[] p=s.split(" ",-1);if(p.length<3)throw new IllegalArgumentException();String id=uuid(p[2]),op=p[1];
        if(op.equals("O")&&(p.length==8||p.length==9)){
            String kind=p[3];long size=Long.parseLong(p[4]);
            if(size<1||size>limit(kind)||!p[5].matches("[0-9a-f]{64}")||p[6].length()>600||p[7].length()>200)throw new IllegalArgumentException();
            String name=safeName(str(p[6])),mime=safeMime(str(p[7]));if(LocationPacket.MIME.equals(mime)&&(!"FILE".equals(kind)||size>LocationPacket.MAX))throw new IllegalArgumentException();if(("AVATAR".equals(kind)||"PHOTO".equals(kind))&&!"image/jpeg".equals(mime))throw new IllegalArgumentException();
            String group=p.length==9?uuid(p[8]):"";if(!group.isEmpty()&&kind.equals("AVATAR"))throw new IllegalArgumentException();return new FileWire(op,id,kind,name,mime,p[5],size,0,null,group);
        }
        if(op.equals("D")&&p.length==5){
            int index=Integer.parseInt(p[3]);if(index<0||index>=count(BlobStore.MAX)||p[4].length()>10924||!p[4].matches("[A-Za-z0-9_-]+"))throw new IllegalArgumentException();
            byte[] data=Base64.getUrlDecoder().decode(p[4]);if(data.length<1||data.length>BlobStore.CHUNK)throw new IllegalArgumentException();
            return new FileWire(op,id,"","","","",0,index,data);
        }
        if(op.equals("R")&&p.length==4){int index=Integer.parseInt(p[3]);if(index<0||index>count(BlobStore.MAX))throw new IllegalArgumentException();return new FileWire(op,id,"","","","",0,index,null);}
        if((op.equals("E")||op.equals("K")||op.equals("N"))&&p.length==3)return new FileWire(op,id,"","","","",0,0,null);
        throw new IllegalArgumentException("Frame non valido");
    }
}
