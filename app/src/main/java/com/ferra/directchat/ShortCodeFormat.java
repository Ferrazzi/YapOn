package com.ferra.directchat;
final class ShortCodeFormat {
    static String digits(String s){return s.replaceAll("[^0-9]","");}
    static String format(String input){
        String d=digits(input);if(d.length()>16)d=d.substring(0,16);
        StringBuilder b=new StringBuilder();for(int i=0;i<d.length();i++){b.append(d.charAt(i));if((i+1)%4==0&&i<15)b.append('-');}return b.toString();
    }
    static int cursor(String formatted,int digits){
        if(digits<=0)return 0;int n=0;
        for(int i=0;i<formatted.length();i++)if(formatted.charAt(i)!='-'&&++n==digits)return i+1<formatted.length()&&formatted.charAt(i+1)=='-'?i+2:i+1;
        return formatted.length();
    }
}
