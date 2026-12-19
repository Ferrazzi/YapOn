package com.ferra.directchat;
import java.util.Arrays;

public final class BootPolicyTest {
    private static int n;
    private static void pass(boolean b,String description){if(!b)throw new AssertionError(description);System.out.println("PASS "+description);n++;}
    public static void main(String[] args)throws Exception{
        pass(BootPolicy.accepts(BootPolicy.BOOT),"normal boot accepted");
        pass(BootPolicy.accepts(BootPolicy.UPDATED),"own app update accepted");
        pass(!BootPolicy.accepts("android.intent.action.LOCKED_BOOT_COMPLETED"),"direct boot rejected to preserve credential-encrypted storage");
        pass(!BootPolicy.accepts("android.intent.action.USER_PRESENT")&&!BootPolicy.accepts(null)&&!BootPolicy.accepts("com.fake.START"),"arbitrary restart broadcasts rejected");
        pass(BootPolicy.mayStart(true,true,"Roby",true,true),"configured, unlocked, enabled profile restarts automatically");
        pass(!BootPolicy.mayStart(false,true,"Roby",true,true),"before first device unlock no automatic startup");
        pass(!BootPolicy.mayStart(true,false,"Roby",true,true),"unfinished setup never connects");
        pass(!BootPolicy.mayStart(true,true,"",true,true)&&!BootPolicy.mayStart(true,true,null,true,true),"missing profile prevents automatic startup");
        pass(!BootPolicy.mayStart(true,true,"Roby",false,true),"Tor suspension persists across reboot");
        pass(!BootPolicy.mayStart(true,true,"Roby",true,false),"user disabled startup preference respected");
        pass(BootPolicy.mayContinue(true,"Roby",true,false,false,false),"manual startup still works with autostart disabled");
        pass(BootPolicy.mayContinue(true,"Roby",true,false,true,true),"duplicate boot event does not stop manually running service");
        pass(!BootPolicy.mayContinue(true,"Roby",true,false,true,false),"unattended disabled service never connects");
        pass(!BootPolicy.mayContinue(true,"Roby",false,true,false,true),"manual suspension prevails over running state");
        SetupWizard w=SetupWizard.decode(null);
        pass(w.autoStart,"setup startup enabled by default subject to Tor consent");
        w.name="Roby";w.activity=true;w.autoStart=false;
        SetupWizard saved=SetupWizard.decode(w.encode());
        pass(!saved.autoStart&&saved.activity,"startup preference stored independently of activity indicator");
        byte[] raw=w.encode();raw[0]=2;SetupWizard v2=SetupWizard.decode(Arrays.copyOf(raw,raw.length-1));
        pass(v2.autoStart&&v2.activity&&v2.name.equals(w.name),"v2 setup drafts migrate preserving existing privacy choices");
        raw[0]=1;SetupWizard v1=SetupWizard.decode(Arrays.copyOf(raw,raw.length-2));
        pass(v1.autoStart&&!v1.activity,"v1 draft remains compatible and indicators off");
        try{byte[] broken=w.encode();broken[broken.length-1]=2;SetupWizard.decode(broken);throw new AssertionError();}catch(java.io.IOException expected){pass(true,"malformed startup flag rejected");}
        System.out.println("BOOT ASSERTIONS: "+n);
    }
}
