package com.ferra.directchat;
import java.io.*;
import java.util.Locale;
/** Authenticated by the existing attachment transport; no remotely loaded references. */
final class LocationPacket {
    static final String MIME="application/vnd.veylo.location";
    static final int MAX_IMAGE=384*1024,MAX=MAX_IMAGE+4096,WIDTH=480,HEIGHT=288;
    private static final int MAGIC=0x564c4f31;
    final double lat,lon;final String address,credit;final byte[] image;
    LocationPacket(double lat,double lon,String address,String credit,byte[] image){
        if(!Double.isFinite(lat)||!Double.isFinite(lon)||Math.abs(lat)>90||Math.abs(lon)>180||image==null||image.length>MAX_IMAGE)throw new IllegalArgumentException();
        this.lat=lat;this.lon=lon;this.address=clean(address,240);this.credit=clean(credit,300);this.image=image;
        if(image.length>0&&this.credit.isEmpty())throw new IllegalArgumentException("Attribuzione mancante");
    }
    static String clean(String s,int max){if(s==null)return "";s=s.replaceAll("[\\p{Cntrl}\\p{Cf}]"," ").trim();return s.length()>max?s.substring(0,max):s;}
    byte[] encode()throws IOException{ByteArrayOutputStream buf=new ByteArrayOutputStream();try(DataOutputStream out=new DataOutputStream(buf)){out.writeInt(MAGIC);out.writeDouble(lat);out.writeDouble(lon);out.writeUTF(address);out.writeUTF(credit);out.writeInt(image.length);out.write(image);}return buf.toByteArray();}
    static LocationPacket decode(byte[] raw)throws IOException{
        if(raw==null||raw.length>MAX)throw new IOException("Posizione non valida");
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(raw))){
            if(in.readInt()!=MAGIC)throw new IOException("Formato posizione");
            double lat=in.readDouble(),lon=in.readDouble();String address=in.readUTF(),credit=in.readUTF();
            int size=in.readInt();if(address.length()>240||credit.length()>300||size<0||size>MAX_IMAGE||size!=in.available())throw new IOException("Dimensione posizione");
            byte[] image=new byte[size];in.readFully(image);return new LocationPacket(lat,lon,address,credit,image);
        }catch(IllegalArgumentException e){throw new IOException("Posizione non valida",e);}
    }
    String coordinates(){return String.format(Locale.ROOT,"%.6f, %.6f",lat,lon);}
}
