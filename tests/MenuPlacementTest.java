package com.ferra.directchat;
import java.util.Random;
final class MenuPlacementTest {
    private static int n;
    private static void pass(boolean ok,String name){if(!ok)throw new AssertionError(name);n++;System.out.println("PASS "+name);}
    private static MenuPlacement layout(int w,int h,int al,int at,int ar,int ab,int pw,int ph,boolean rtl){
        return MenuPlacement.place(0,0,w,h,al,at,ar,ab,pw,ph,12,6,112,rtl);
    }
    private static boolean inside(MenuPlacement p,int w,int h){
        return p.left>=12&&p.top>=12&&p.width>0&&p.height>0&&p.left+p.width<=w-12&&p.top+p.height<=h-12;
    }
    public static void main(String[] args){
        MenuPlacement p=layout(440,840,392,12,435,60,304,300,false);
        pass(inside(p,440,840)&&p.left==124&&p.top==66&&p.width==304&&p.height==300,"home menu aligns end below toolbar with screen margin");
        p=layout(440,840,20,740,420,810,304,264,false);
        pass(inside(p,440,840)&&p.top+p.height==734,"contact menu opens above a lower row");
        p=layout(360,280,310,5,355,50,304,440,false);
        pass(inside(p,360,280)&&p.height==212,"short landscape uses scrollable bounded height");
        p=layout(200,460,160,20,195,66,304,240,false);
        pass(inside(p,200,460)&&p.width==176,"narrow screen reduces width");
        p=layout(440,840,5,12,48,60,304,300,true);
        pass(inside(p,440,840)&&p.left==12,"RTL menu aligns start and stays inset");
        p=layout(360,220,10,35,350,185,304,280,false);
        pass(inside(p,360,220)&&p.height==196,"overlap fallback makes cramped menu usable");
        p=MenuPlacement.place(20,30,400,700,360,50,395,100,304,330,12,6,112,false);
        pass(p.left>=32&&p.top>=42&&p.left+p.width<=388&&p.top+p.height<=688,"non-zero safe insets preserved");
        Random rnd=new Random(23);
        boolean good=true;
        for(int i=0;i<10000;i++){
            int w=80+rnd.nextInt(1600),h=72+rnd.nextInt(1600),al=rnd.nextInt(w),at=rnd.nextInt(h);
            int ar=Math.min(w,al+1+rnd.nextInt(300)),ab=Math.min(h,at+1+rnd.nextInt(200));
            p=layout(w,h,al,at,ar,ab,40+rnd.nextInt(900),40+rnd.nextInt(1300),rnd.nextBoolean());
            if(!inside(p,w,h)){good=false;break;}
        }
        pass(good,"10000 random window, anchor and scaled menu sizes remain inside the safe frame");
        System.out.println("MENU PLACEMENT ASSERTIONS: "+n);
    }
}
