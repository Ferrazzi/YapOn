package com.ferra.directchat;

import java.io.*;

/** Versioned, bounded draft for the first-run wizard. Stored only through Vault. */
final class SetupWizard {
    static final int PAGES=5,VERSION=3;
    static final String KEY="setup_draft_v1";
    String name="";
    int step=0;
    boolean antivirus=true,strict=false,notificationPreview=false,readReceipts=false,online=false,
            screenPrivate=true,shareAvatar=false,tor=true,activity=false,autoStart=true;

    static boolean required(boolean confirmed,String name){return !confirmed||name==null||name.isEmpty();}
    boolean next(){
        if(step==PAGES-1)return false;
        if(step==0)name=Alias.name(name);
        step++;return true;
    }
    boolean back(){if(step==0)return false;step--;return true;}
    void antivirus(boolean value){antivirus=value;if(!value)strict=false;}
    void validate(){name=Alias.name(name);if(!antivirus)strict=false;}
    byte[] encode()throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(bytes)){
            out.writeByte(VERSION);out.writeByte(step);
            out.writeUTF(name.length()>60?name.substring(0,60):name);
            int flags=(antivirus?1:0)|(strict?2:0)|(notificationPreview?4:0)|(readReceipts?8:0)|
                    (online?16:0)|(screenPrivate?32:0)|(shareAvatar?64:0)|(tor?128:0);
            out.writeByte(flags);out.writeByte(activity?1:0);out.writeByte(autoStart?1:0);
        }
        return bytes.toByteArray();
    }
    static SetupWizard decode(byte[] raw)throws IOException{
        SetupWizard w=new SetupWizard();if(raw==null||raw.length==0)return w;
        if(raw.length>256)throw new IOException("Invalid setup draft");
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(raw))){
            int version=in.readUnsignedByte();if(version<1||version>VERSION)throw new IOException("Invalid setup version");
            w.step=in.readUnsignedByte();if(w.step>=PAGES)throw new IOException("Invalid setup step");
            w.name=in.readUTF();if(w.name.length()>60)throw new IOException("Invalid setup name");
            int flags=in.readUnsignedByte();if(version>=2){int flag=in.readUnsignedByte();if(flag>1)throw new IOException("Invalid activity preference");w.activity=flag==1;}if(version>=3){int flag=in.readUnsignedByte();if(flag>1)throw new IOException("Invalid startup preference");w.autoStart=flag==1;}if(in.read()!=-1)throw new IOException("Invalid setup data");
            w.antivirus=(flags&1)!=0;w.strict=w.antivirus&&(flags&2)!=0;w.notificationPreview=(flags&4)!=0;
            w.readReceipts=(flags&8)!=0;w.online=(flags&16)!=0;w.screenPrivate=(flags&32)!=0;
            w.shareAvatar=(flags&64)!=0;w.tor=(flags&128)!=0;
            if(w.step>0)try{w.name=Alias.name(w.name);}catch(IllegalArgumentException ex){w.step=0;}
            return w;
        }
    }
}
