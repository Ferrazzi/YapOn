package com.ferra.directchat;
import java.util.UUID;
public final class ComposerPolicyTest {
    private static int n;
    private static void pass(boolean b,String description){if(!b)throw new AssertionError(description);System.out.println("PASS "+description);n++;}
    public static void main(String[] args){
        pass(ComposerPolicy.primary("",false,false)==ComposerPolicy.Mode.AUDIO,"empty composer shows microphone");
        pass(ComposerPolicy.primary("",true,false)==ComposerPolicy.Mode.VIDEO,"video selection replaces microphone");
        pass(ComposerPolicy.primary("  \n ",true,false)==ComposerPolicy.Mode.VIDEO,"whitespace never enables send");
        pass(ComposerPolicy.primary("Ciao",false,false)==ComposerPolicy.Mode.SEND,"typing replaces microphone with send");
        pass(ComposerPolicy.primary("Ciao",true,false)==ComposerPolicy.Mode.SEND,"typing replaces video with send");
        pass(ComposerPolicy.primary("❤️",true,false)==ComposerPolicy.Mode.SEND,"emoji counts as a message");
        pass(ComposerPolicy.primary("",true,false)==ComposerPolicy.Mode.VIDEO,"clear draft restores selected video mode");
        pass(ComposerPolicy.primary("draft",true,true)==ComposerPolicy.Mode.RECORDING,"recording overrides draft and video mode");
        pass(ComposerPolicy.attachment(ComposerPolicy.Mode.AUDIO)&&ComposerPolicy.attachment(ComposerPolicy.Mode.VIDEO),"attachment visible in empty modes");
        pass(!ComposerPolicy.attachment(ComposerPolicy.Mode.SEND)&&!ComposerPolicy.attachment(ComposerPolicy.Mode.RECORDING),"attachment collapses for send and recording");
        pass(ComposerPolicy.glyph(ComposerPolicy.Mode.SEND).equals(ComposerPolicy.glyph(ComposerPolicy.Mode.RECORDING)),"recording has explicit send action");
        String id=UUID.randomUUID().toString();
        pass(ComposerPolicy.safeCaptureName(id+".jpg"),"private photo capture preserved");
        pass(ComposerPolicy.safeCaptureName(id+".mp4")&&ComposerPolicy.videoCaptureName(id+".mp4"),"private video capture allowed");
        pass(!ComposerPolicy.videoCaptureName(id+".jpg"),"photo cannot masquerade as video capture");
        pass(!ComposerPolicy.safeCaptureName("../"+id+".mp4"),"camera path traversal blocked");
        pass(!ComposerPolicy.safeCaptureName(id+".mp4.exe"),"arbitrary executable output rejected");
        pass(!ComposerPolicy.safeCaptureName(id+".txt"),"non-media camera path rejected");
        pass(!ComposerPolicy.safeCaptureName("a".repeat(36)+".mp4"),"malformed UUID rejected");
        pass(!ComposerPolicy.safeCaptureName(null),"missing capture name rejected");
        System.out.println("COMPOSER ASSERTIONS: "+n);
    }
}
