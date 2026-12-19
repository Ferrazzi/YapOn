package com.ferra.directchat;
import java.util.Arrays;
import java.util.List;
public final class GallerySelectionTest {
    private static int n;
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);n++;System.out.println("PASS "+name);}
    public static void main(String[] args){
        GallerySelection<String> s=new GallerySelection<>(10);
        check(s.isEmpty()&&s.size()==0,"initial selection empty");
        check(s.toggle("a")&&s.toggle("b")&&s.toggle("c"),"three intentional selections");
        check(s.snapshot().equals(Arrays.asList("a","b","c")),"selection order");
        check(s.ordinal("a")==1&&s.ordinal("c")==3&&s.ordinal("z")==0,"badge ordinal");
        check(s.toggle("b")&&!s.contains("b")&&s.ordinal("c")==2,"deselect removes and renumbers");
        check(s.toggle("b")&&s.ordinal("b")==3,"reselection appended");
        for(int i=0;i<7;i++)s.toggle("item"+i);
        check(s.size()==10&&!s.toggle("overflow"),"bounded to ten images");
        check(!s.toggle(null)&&s.size()==10,"null rejected without mutation");
        List<String> snapshot=s.snapshot();s.clear();
        check(s.isEmpty()&&snapshot.size()==10,"explicit-send snapshot independent of clearing");
        snapshot.clear();check(s.isEmpty(),"no alias to mutable internal selection");
        System.out.println("GALLERY ASSERTIONS: "+n);
    }
}
