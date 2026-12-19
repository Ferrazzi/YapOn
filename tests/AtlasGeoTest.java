package com.ferra.directchat;
public final class AtlasGeoTest {
    static int checks;
    static void pass(boolean b,String description){if(!b)throw new AssertionError(description);checks++;System.out.println("PASS "+description);}
    public static void main(String[] args){
        AtlasGeo.Frame f=new AtlasGeo.Frame(45.46,9.19,80,480,288);
        pass(Math.abs(f.x(9.19)-240)<.001&&Math.abs(f.y(45.46)-144)<.001,"GPS marker at exact projected center");
        pass(f.x(9.2)>f.x(9.19)&&f.y(45.47)<f.y(45.46),"east right, north up");
        pass(f.minLat<45.46&&f.maxLat>45.46&&f.minLon<9.19&&f.maxLon>9.19,"query bounds include GPS");
        AtlasGeo.Frame east=new AtlasGeo.Frame(0,179.9,100,480,288);
        pass(east.longitudeWindows().length==2,"east antimeridian split");
        pass(east.x(-179.9)>east.x(179.9)&&east.x(-179.9)<480,"wrapped point is visible next to east dateline");
        AtlasGeo.Frame west=new AtlasGeo.Frame(0,-179.9,100,480,288);
        pass(west.longitudeWindows().length==2,"west antimeridian split");
        pass(west.x(179.9)<west.x(-179.9)&&west.x(179.9)>0,"wrapped point visible next to west dateline");
        AtlasGeo.Frame polar=new AtlasGeo.Frame(90,180,8000,480,288);
        pass(polar.maxLat==90&&polar.minLat>=-90&&polar.longitudeWindows().length==1,"polar frame finite and bounded");
        pass(AtlasGeo.segmentDistanceMeters(45,9,45,8.999,45,9.001)<.01,"nearby road projection to segment");
        pass(AtlasGeo.segmentDistanceMeters(45,9,45.001,8.999,45.001,9.001)>100,"distant road not falsely near");
        pass(AtlasGeo.segmentDistanceMeters(0,179.95,0,179.9,0,-179.9)<.001,"road crossing dateline");
        try{new AtlasGeo.Frame(Double.NaN,9,80,480,288);throw new AssertionError("nonfinite accepted");}catch(IllegalArgumentException ex){pass(true,"nonfinite coordinates rejected");}
        System.out.println("ATLAS GEOMETRY ASSERTIONS: "+checks);
    }
}
