package com.ferra.directchat;
import java.io.*;
public final class SetupWizardTest {
    static int checks;
    static void pass(boolean b,String description){if(!b)throw new AssertionError(description);checks++;System.out.println("PASS "+description);}
    public static void main(String[] args)throws Exception{
        pass(SetupWizard.required(false,""),"first install requires wizard");
        pass(!SetupWizard.required(true,"Existing user"),"previous version profile skips mandatory wizard");
        pass(SetupWizard.required(true,""),"incomplete profile still requires wizard");
        SetupWizard w=SetupWizard.decode(null);
        pass(w.step==0&&w.name.isEmpty(),"fresh install begins on profile");
        pass(w.antivirus&&!w.strict&&w.tor&&w.screenPrivate,"recommended protection defaults");
        pass(!w.notificationPreview&&!w.online&&!w.readReceipts&&!w.shareAvatar,"private defaults");
        try{w.next();throw new AssertionError("blank name accepted");}catch(IllegalArgumentException ex){pass(w.step==0,"invalid name cannot advance");}
        w.name="  Roby  ";pass(w.next()&&w.name.equals("Roby")&&w.step==1,"name normalized and validated");
        w.strict=true;w.antivirus(false);pass(!w.antivirus&&!w.strict,"switching AV off disables strict mode");
        w.antivirus(true);w.strict=true;w.notificationPreview=true;w.readReceipts=true;w.online=true;w.screenPrivate=false;w.shareAvatar=true;w.tor=false;
        w.next();w.next();w.next();
        pass(w.step==4&&!w.next()&&w.step==4,"finish page cannot overflow");
        SetupWizard restored=SetupWizard.decode(w.encode());
        pass(restored.step==4&&restored.name.equals("Roby"),"draft restores step and identity");
        pass(restored.antivirus&&restored.strict&&restored.notificationPreview&&restored.readReceipts&&restored.online&&!restored.screenPrivate&&restored.shareAvatar&&!restored.tor,"all draft preferences roundtrip");
        pass(restored.back()&&restored.step==3&&restored.back()&&restored.step==2,"back navigation keeps choices");
        restored.back();restored.back();pass(!restored.back()&&restored.step==0,"first page back does not underflow");
        SetupWizard typed=SetupWizard.decode(null);typed.name="Half typed";pass(SetupWizard.decode(typed.encode()).name.equals("Half typed"),"name draft survives recreation");
        try{SetupWizard.decode(new byte[]{4,0,0});throw new AssertionError();}catch(IOException e){pass(true,"unknown draft version rejected");}
        try{byte[] b=w.encode();b[1]=5;SetupWizard.decode(b);throw new AssertionError();}catch(IOException e){pass(true,"invalid page rejected");}
        try{byte[] b=java.util.Arrays.copyOf(w.encode(),w.encode().length+1);SetupWizard.decode(b);throw new AssertionError();}catch(IOException e){pass(true,"trailing data rejected");}
        w.name="";byte[] invalid=w.encode();pass(SetupWizard.decode(invalid).step==0,"invalid persisted name returns to profile");
        try{w.validate();throw new AssertionError();}catch(IllegalArgumentException ex){pass(true,"finish rejects blank name");}
        w.name="Roby";w.antivirus=false;w.strict=true;w.validate();pass(!w.strict,"final validation normalizes strict/AV dependency");
        pass(SetupWizard.decode(new byte[0]).step==0,"cleared encrypted draft starts fresh");
        System.out.println("SETUP ASSERTIONS: "+checks);
    }
}
