package com.ferra.directchat;
/** Web Mercator raster tile convention; MBTiles uses inverted (TMS) Y. */
final class OfflineGeo{
    static double x(double lon,int z){return (Math.max(-180,Math.min(179.999999999,lon))+180)/360*(1<<z);}
    static double y(double lat,int z){double r=Math.toRadians(Math.max(-85.05112878,Math.min(85.05112878,lat)));return Math.max(0,Math.min((1<<z)-1e-8,(1-Math.log(Math.tan(r)+1/Math.cos(r))/Math.PI)/2*(1<<z)));}
    static int tms(int xyz,int z){return (1<<z)-1-xyz;}
    static double distance(double lat,double lon,double lat2,double lon2){double a=Math.sin(Math.toRadians(lat2-lat)/2),b=Math.sin(Math.toRadians(lon2-lon)/2);double h=a*a+Math.cos(Math.toRadians(lat))*Math.cos(Math.toRadians(lat2))*b*b;return 6371000*2*Math.asin(Math.sqrt(Math.max(0,Math.min(1,h))));}
}
