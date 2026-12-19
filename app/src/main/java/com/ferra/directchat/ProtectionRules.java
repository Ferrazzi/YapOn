package com.ferra.directchat;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/** Strict parsing and local indicators. No online lookup of any received content. */
final class ProtectionRules {
    static final int MAX_FEED=4*1024*1024,MAX_ENTRIES=60000;
    static final String EICAR="275a021bbfb6489e54d471899f7db9d1663fc695ec2fe2a2c4538aabf651fd0f";
    private static final Pattern LINK=Pattern.compile("(?i)(?:https?://|www\\.)[^\\s<>\\[\\]{}\"']{1,2048}");
    static Set<String> hashes(byte[] raw)throws IOException{
        if(raw.length==0||raw.length>MAX_FEED)throw new IOException();
        HashSet<String> out=new HashSet<>();
        for(String row:new String(raw,StandardCharsets.UTF_8).split("\\r?\\n")){
            String s=row.trim().toLowerCase(Locale.ROOT);
            if(s.isEmpty()||s.startsWith("#")||s.equals("sha256"))continue;
            if(!s.matches("[0-9a-f]{64}"))throw new IOException("Invalid hash feed");
            out.add(s);if(out.size()>MAX_ENTRIES)throw new IOException();
        }
        if(out.isEmpty())throw new IOException();return out;
    }
    static String domain(String s){
        try{
            s=s.trim();if(s.endsWith("."))s=s.substring(0,s.length()-1);
            String d=IDN.toASCII(s,IDN.USE_STD3_ASCII_RULES).toLowerCase(Locale.ROOT);
            if(d.length()>253||!d.contains(".")||d.matches("[0-9.]+"))return "";
            for(String part:d.split("\\."))if(part.length()<1||part.length()>63||!part.matches("[a-z0-9](?:[a-z0-9-]*[a-z0-9])?"))return "";
            return d;
        }catch(Exception e){return "";}
    }
    static Set<String> domains(byte[] raw)throws IOException{
        if(raw.length==0||raw.length>MAX_FEED)throw new IOException();
        HashSet<String> out=new HashSet<>();
        for(String row:new String(raw,StandardCharsets.UTF_8).split("\\r?\\n")){
            String s=row.trim();if(s.isEmpty()||s.startsWith("#"))continue;
            String[] fields=s.split(",",-1);if(fields.length!=2)throw new IOException("Invalid domain feed");
            String value=fields[1].trim().replace("\"","");
            if(value.equalsIgnoreCase("domain"))continue;
            String d=domain(value);if(d.isEmpty())throw new IOException("Invalid domain");
            out.add(d);if(out.size()>MAX_ENTRIES)throw new IOException();
        }
        if(out.isEmpty())throw new IOException();return out;
    }
    static boolean badHash(String hash,Set<String> known){return EICAR.equals(hash)||known.contains(hash);}
    static boolean badText(String text,Set<String> known){
        if(text==null||text.length()>32768)return false;
        Matcher m=LINK.matcher(text);while(m.find()){
            String value=m.group();if(value.regionMatches(true,0,"www.",0,4))value="https://"+value;
            try{
                URI u=new URI(value);String d=domain(u.getHost()==null?"":u.getHost());
                while(!d.isEmpty()&&d.contains(".")){if(known.contains(d))return true;d=d.substring(d.indexOf('.')+1);}
            }catch(Exception ignored){}
        }return false;
    }
}
