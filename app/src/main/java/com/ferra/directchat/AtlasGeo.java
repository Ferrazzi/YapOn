package com.ferra.directchat;

/** Local equirectangular preview projection, with antimeridian-safe windows.
 * Position pin remains at the measured GPS coordinates; scale is approximate. */
final class AtlasGeo {
    static final double KM_LAT=111.195;
    static double wrap(double lon){double x=(lon+180)%360;if(x<0)x+=360;return x-180;}
    static double deltaLon(double from,double to){return wrap(to-from);}
    static final class Frame {
        final double lat,lon,widthKm,kmPerPixel,lonKm,minLat,maxLat,minLon,maxLon;
        final int width,height;
        Frame(double lat,double lon,double widthKm,int width,int height){
            if(!Double.isFinite(lat)||!Double.isFinite(lon)||Math.abs(lat)>90||Math.abs(lon)>180||widthKm<=0||width<=0||height<=0)throw new IllegalArgumentException();
            this.lat=lat;this.lon=wrap(lon);this.widthKm=widthKm;this.width=width;this.height=height;
            kmPerPixel=widthKm/width;lonKm=KM_LAT*Math.max(.12,Math.cos(Math.toRadians(lat)));
            double dy=kmPerPixel*height/2/KM_LAT,dx=widthKm/2/lonKm;
            minLat=Math.max(-90,lat-dy);maxLat=Math.min(90,lat+dy);
            minLon=this.lon-Math.min(180,dx);maxLon=this.lon+Math.min(180,dx);
        }
        float x(double longitude){return (float)(width*.5+deltaLon(lon,longitude)*lonKm/kmPerPixel);}
        float xShift(double longitude,double shift){return (float)(width*.5+(longitude+shift-lon)*lonKm/kmPerPixel);}
        float y(double latitude){return (float)(height*.5+(lat-latitude)*KM_LAT/kmPerPixel);}
        double shift(double min,double max){double mid=(min+max)*.5;return Math.rint((lon-mid)/360)*360;}
        double[][] longitudeWindows(){
            if(maxLon-minLon>=359.999999)return new double[][]{{-180,180}};
            if(minLon<-180)return new double[][]{{-180,maxLon},{minLon+360,180}};
            if(maxLon>180)return new double[][]{{minLon,180},{-180,maxLon-360}};
            return new double[][]{{minLon,maxLon}};
        }
    }
    static double segmentDistanceMeters(double lat,double lon,double aLat,double aLon,double bLat,double bLon){
        double scale=KM_LAT*Math.max(.001,Math.cos(Math.toRadians(lat)));
        double x=deltaLon(lon,aLon)*scale,y=(aLat-lat)*KM_LAT,xx=deltaLon(lon,bLon)*scale,yy=(bLat-lat)*KM_LAT;
        double dx=xx-x,dy=yy-y,d2=dx*dx+dy*dy,t=d2==0?0:Math.max(0,Math.min(1,-(x*dx+y*dy)/d2));
        return 1000*Math.hypot(x+t*dx,y+t*dy);
    }
}
