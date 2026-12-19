package com.ferra.directchat;

/** Legacy local aliases are not the authenticated profile. Never show them as such. */
final class ContactProfile {
    static String storedName(String code,String stored,boolean localAlias,boolean group){
        if(!localAlias||group)return stored;
        try{return "Contatto "+Alias.shortCode(code).substring(0,4);}
        catch(IllegalArgumentException e){return "Contatto";}
    }
    private ContactProfile(){}
}
