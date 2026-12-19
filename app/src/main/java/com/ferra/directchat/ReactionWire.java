package com.ferra.directchat;
import java.util.*;

/** Authenticated reaction updates/receipts, separately negotiated from older wire features. */
final class ReactionWire {
    static final String FEATURE=GroupWire.FEATURE15+"564c3136";
    static final String[] EMOJI={"","👍","❤️","😂","😮","😢","🙏","👏","🔥","😍","🤔","🙌","🎉","😎","💯","👎","😊"};
    static String nonce(){return FEATURE+SignalCrypto.hex(SignalCrypto.random(8));}
    static boolean supports(String n){return GroupWire.supportsV15(n)&&n.startsWith(FEATURE);}
    static boolean control(String s){return s!=null&&s.startsWith("J ");}
    static boolean valid(int i){return i>=0&&i<EMOJI.length;}
    static final class State {
        final long revision;final int emoji;
        State(long revision,int emoji){if(revision<1||!valid(emoji))throw new IllegalArgumentException();this.revision=revision;this.emoji=emoji;}
        boolean newerThan(State old){return old==null||revision>old.revision;}
    }
    static final class Packet{
        final boolean ack;final String group,author,id;final State state;
        Packet(boolean ack,String group,String author,String id,long revision,int emoji){
            this.ack=ack;this.group=group;this.author=author;this.id=FileWire.uuid(id);state=new State(revision,emoji);
            if(group.equals("-")){if(!author.equals("-"))throw new IllegalArgumentException();}
            else{FileWire.uuid(group);SignalCrypto.parseCode(author);}
        }
        String frame(){return "J "+(ack?"A":"S")+" "+group+" "+author+" "+id+" "+state.revision+" "+state.emoji;}
        Packet receipt(){return new Packet(true,group,author,id,state.revision,state.emoji);}
    }
    static Packet parse(String s){
        if(s==null||s.length()>220)throw new IllegalArgumentException();
        String[] p=s.split(" ",-1);
        if(p.length!=7||!p[0].equals("J")||!(p[1].equals("S")||p[1].equals("A"))||!p[5].matches("[1-9][0-9]{0,18}")||!p[6].matches("[0-9]{1,2}"))throw new IllegalArgumentException();
        Packet r=new Packet(p[1].equals("A"),p[2],p[3],p[4],Long.parseLong(p[5]),Integer.parseInt(p[6]));
        if(!r.frame().equals(s))throw new IllegalArgumentException();return r;
    }
}
