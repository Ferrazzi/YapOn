package com.ferra.directchat;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** Packaged vector cartography. No HTTP, DNS, geocoder, telemetry or network provider.
 * APK assets are expanded into a verified read-only database automatically on first use. */
final class BuiltinAtlas {
    static final String WORLD="world.sqlite.gz",DETAIL="detail.sqlite.gz";
    static final String WORLD_CREDIT="Natural Earth · GeoNames (CC BY 4.0)";
    static final long MAX_ASSET=512L*1024*1024;
    private static final int W=LocationPacket.WIDTH,H=LocationPacket.HEIGHT;
    static final class Result {
        final Bitmap image;final String credit,address;final boolean detailed;final double widthKm;
        Result(Bitmap b,String c,String a,boolean detailed,double km){image=b;credit=c;address=a;this.detailed=detailed;widthKm=km;}
    }
    private static final class Entry{final String name,hash;final long size;Entry(String n,long s,String h){name=n;size=s;hash=h;}}
    private static List<Entry> manifest(Context c)throws IOException{
        ArrayList<Entry> entries=new ArrayList<>();
        try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getAssets().open("atlas/manifest.txt"),StandardCharsets.UTF_8))){
            String line;while((line=r.readLine())!=null){
                String[] x=line.split(";",-1);if(x.length!=3||!(x[0].equals(WORLD)||x[0].equals(DETAIL))||!x[2].matches("[0-9a-f]{64}"))throw new IOException("Manifest atlas");
                long size=Long.parseLong(x[1]);if(size<1024||size>MAX_ASSET||entries.size()>=2)throw new IOException("Atlas size");entries.add(new Entry(x[0],size,x[2]));
            }
        }catch(NumberFormatException e){throw new IOException(e);}
        return entries;
    }
    static boolean hasDetail(Context c){try{for(Entry e:manifest(c))if(e.name.equals(DETAIL))return true;}catch(Exception ignored){}return false;}
    static String coverage(Context c){return hasDetail(c)?"Mondo: panoramica regionale · estratto stradale OSM aggiuntivo":"Mondo: confini, centri abitati e strade principali (scala regionale)";}
    static String size(Context c){try{long n=0;for(Entry e:manifest(c))n+=e.size;return String.format(Locale.ITALIAN,"%.0f MB cartografia locale",n/1048576d);}catch(Exception e){return "Cartografia integrata";}}
    private static synchronized File ensure(Context c,String name)throws Exception{
        Entry item=null;for(Entry e:manifest(c))if(e.name.equals(name)){item=e;break;}
        if(item==null)return null;
        File dir=new File(c.getNoBackupFilesDir(),"atlas19");if(!dir.exists()&&!dir.mkdirs())throw new IOException("Atlas directory");
        File target=new File(dir,name.substring(0,name.length()-3)+"-"+item.hash.substring(0,12));
        if(target.isFile()&&target.length()==item.size)return target;
        File temp=File.createTempFile("atlas-",".tmp",dir);
        try{
            MessageDigest hash=MessageDigest.getInstance("SHA-256");byte[] b=new byte[65536];long size=0;
            try(InputStream in=new GZIPInputStream(c.getAssets().open("atlas/"+name),65536);FileOutputStream out=new FileOutputStream(temp)){
                int n;while((n=in.read(b))!=-1){if(n==0)continue;size+=n;if(size>item.size)throw new IOException("Atlas invalid size");out.write(b,0,n);hash.update(b,0,n);}out.getFD().sync();
            }
            if(size!=item.size||!SignalCrypto.hex(hash.digest()).equals(item.hash))throw new IOException("Atlas invalid checksum");
            if(!temp.renameTo(target))throw new IOException("Atlas install");
            File[] files=dir.listFiles();if(files!=null)for(File f:files)if(!f.equals(target)&&f.getName().startsWith(name.substring(0,name.length()-3)+"-"))f.delete();
            return target;
        }finally{temp.delete();}
    }
    private static SQLiteDatabase open(Context c,String asset)throws Exception{
        File db=ensure(c,asset);if(db==null)return null;
        SQLiteDatabase result=SQLiteDatabase.openDatabase(db.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY|SQLiteDatabase.NO_LOCALIZED_COLLATORS);
        try{result.execSQL("PRAGMA query_only=ON");return result;}catch(RuntimeException e){result.close();throw e;}
    }
    private static String meta(SQLiteDatabase db,String key){try(Cursor cur=db.rawQuery("SELECT value FROM meta WHERE key=?",new String[]{key})){return cur.moveToFirst()?cur.getString(0):"";}}
    private static boolean detailContains(SQLiteDatabase db,double lat,double lon){if(db==null)return false;try{return lat>=Double.parseDouble(meta(db,"miny"))&&lat<=Double.parseDouble(meta(db,"maxy"))&&lon>=Double.parseDouble(meta(db,"minx"))&&lon<=Double.parseDouble(meta(db,"maxx"));}catch(Exception e){return false;}}
    private static String[] args(AtlasGeo.Frame f){
        double[][] windows=f.longitudeWindows();
        ArrayList<String> a=new ArrayList<>();a.add(Double.toString(f.minLat));a.add(Double.toString(f.maxLat));
        for(double[] win:windows){a.add(Double.toString(win[0]));a.add(Double.toString(win[1]));}
        return a.toArray(new String[0]);
    }
    private static String longitudeWhere(AtlasGeo.Frame f,String min,String max){
        String test="("+max+">=? AND "+min+"<=?)";return f.longitudeWindows().length==1?test:"("+test+" OR "+test+")";
    }
    private static Cursor features(SQLiteDatabase db,AtlasGeo.Frame f,String layerSql,int limit){
        String cond="b.maxy>=? AND b.miny<=? AND "+longitudeWhere(f,"b.minx","b.maxx");
        try{return db.rawQuery("SELECT f.layer,f.rank,f.name,f.points,f.minx,f.maxx FROM bounds b JOIN feature f ON f.id=b.id WHERE "+cond+" AND "+layerSql+" ORDER BY f.rank DESC LIMIT "+limit,args(f));}
        catch(RuntimeException e){
            return db.rawQuery("SELECT layer,rank,name,points,minx,maxx FROM feature WHERE maxy>=? AND miny<=? AND "+longitudeWhere(f,"minx","maxx")+" AND "+layerSql.replace("f.","")+" ORDER BY rank DESC LIMIT "+limit,args(f));
        }
    }
    private static Path decode(byte[] bytes,AtlasGeo.Frame f,double shift,boolean closed)throws IOException{
        if(bytes==null||bytes.length<12||bytes.length>3000000)throw new IOException("geometry size");
        Path path=new Path();path.setFillType(Path.FillType.EVEN_ODD);
        try(DataInputStream d=new DataInputStream(new ByteArrayInputStream(bytes))){
            int rings=d.readInt();if(rings<1||rings>20000)throw new IOException("rings");
            for(int r=0;r<rings;r++){int n=d.readInt();if(n<2||n>d.available()/8)throw new IOException("points");for(int i=0;i<n;i++){
                double lon=d.readInt()/100000d,lat=d.readInt()/100000d;
                float x=f.xShift(lon,shift),y=f.y(lat);if(i==0)path.moveTo(x,y);else path.lineTo(x,y);
            }if(closed)path.close();}
            if(d.available()!=0)throw new IOException("Geometry trailing");
        }
        return path;
    }
    private static void polygons(SQLiteDatabase db,Canvas c,AtlasGeo.Frame f,int layer,int fill,int border)throws Exception{
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        try(Cursor cur=features(db,f,"f.layer="+layer,8000)){
            while(cur.moveToNext()){
                byte[] blob=cur.getBlob(3);Path p=decode(blob,f,f.shift(cur.getDouble(4),cur.getDouble(5)),true);
                paint.setStyle(Paint.Style.FILL);paint.setColor(fill);c.drawPath(p,paint);
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(.65f);paint.setColor(border);c.drawPath(p,paint);
            }
        }
    }
    private static final class RoadLabel{final String name;final float x,y;RoadLabel(String n,float a,float b){name=n;x=a;y=b;}}
    private static void roads(SQLiteDatabase db,Canvas c,AtlasGeo.Frame f,int layer,boolean detail,List<RoadLabel> names)throws Exception{
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
        String filter="f.layer="+layer+(f.widthKm>320?" AND f.rank=0":f.widthKm>120?" AND f.rank<=1":"");
        try(Cursor cursor=features(db,f,filter,12000)){
            while(cursor.moveToNext()){
                int rank=cursor.getInt(1);byte[] blob=cursor.getBlob(3);String name=cursor.getString(2);double shift=f.shift(cursor.getDouble(4),cursor.getDouble(5));
                Path path=decode(blob,f,shift,false);p.setStrokeWidth(detail?(rank==0?4.8f:rank==1?3.5f:2.4f):(rank==0?2.5f:rank==1?1.7f:1f));p.setColor(detail?0xffcbc7b8:0xffe6d5aa);c.drawPath(path,p);
                p.setStrokeWidth(detail?(rank==0?3.2f:rank==1?2.1f:1.3f):(rank==0?1.7f:rank==1?1f:.6f));p.setColor(rank==0?0xffd69a49:rank==1?0xfff0cc75:0xfffffdf7);c.drawPath(path,p);
                if(detail&&f.widthKm<=6&&name!=null&&!name.isEmpty()&&names.size()<500){
                    PathMeasure measure=new PathMeasure(path,false);float[] pos=new float[2];if(measure.getLength()>24&&measure.getPosTan(measure.getLength()/2,pos,null))names.add(new RoadLabel(name,pos[0],pos[1]));
                }
            }
        }
    }
    private static final class Place{final String name;final double lat,lon;final long pop;Place(String n,double a,double b,long p){name=n;lat=a;lon=b;pop=p;}}
    private static ArrayList<Place> places(SQLiteDatabase db,AtlasGeo.Frame f,int limit){
        ArrayList<Place> list=new ArrayList<>();
        try(Cursor c=db.rawQuery("SELECT name,lat,lon,pop FROM place WHERE lat>=? AND lat<=? AND "+longitudeWhere(f,"lon","lon")+" ORDER BY pop DESC LIMIT "+limit,args(f))){
            while(c.moveToNext())list.add(new Place(c.getString(0),c.getDouble(1),c.getDouble(2),c.getLong(3)));
        }
        return list;
    }
    private static String nearestPlace(SQLiteDatabase db,double lat,double lon){
        AtlasGeo.Frame f=new AtlasGeo.Frame(lat,lon,40,480,480);double best=15000;String name="";
        for(Place p:places(db,f,1000)){double d=OfflineGeo.distance(lat,lon,p.lat,p.lon);if(d<best){best=d;name=p.name;}}
        return name;
    }
    private static String closestRoad(SQLiteDatabase db,double lat,double lon)throws Exception{
        if(db==null)return "";AtlasGeo.Frame f=new AtlasGeo.Frame(lat,lon,.4,480,480);double best=60;String name="";
        try(Cursor cur=features(db,f,"f.layer=3 AND f.name<>''",700)){
            while(cur.moveToNext()){
                byte[] b=cur.getBlob(3);try(DataInputStream d=new DataInputStream(new ByteArrayInputStream(b))){int rings=d.readInt();if(rings<1||rings>1000)continue;
                    for(int r=0;r<rings;r++){int n=d.readInt();if(n<2||n>d.available()/8)throw new IOException();double aLon=d.readInt()/100000d,aLat=d.readInt()/100000d;
                        for(int i=1;i<n;i++){double bLon=d.readInt()/100000d,bLat=d.readInt()/100000d;double dist=AtlasGeo.segmentDistanceMeters(lat,lon,aLat,aLon,bLat,bLon);if(dist<best){best=dist;name=cur.getString(2);}aLon=bLon;aLat=bLat;}
                    }
                }
            }
        }return name;
    }
    private static boolean label(Canvas c,Paint p,List<RectF> used,String name,float x,float y,float size,int color){
        if(name==null||name.isEmpty()||x<4||x>W-4||y<14||y>H-25)return false;
        if(name.length()>24)name=name.substring(0,23)+"…";p.setTextSize(size);p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        float w=p.measureText(name);RectF r=new RectF(x-2,y-size-3,x+w+3,y+4);if(r.left<2||r.right>W-2)return false;
        for(RectF u:used)if(RectF.intersects(u,r))return false;
        p.setColor(0xfffafaf1);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3.4f);c.drawText(name,x,y,p);p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawText(name,x,y,p);used.add(r);return true;
    }
    private static Bitmap draw(SQLiteDatabase world,SQLiteDatabase detail,AtlasGeo.Frame f,boolean pin,String credit)throws Exception{
        Bitmap bitmap=Bitmap.createBitmap(W,H,Bitmap.Config.ARGB_8888);boolean ok=false;
        try{
            Canvas c=new Canvas(bitmap);c.drawColor(0xffcbdfe6);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            polygons(world,c,f,f.widthKm>1200?4:0,0xfff0f0e2,0xffbbc5b5);
            polygons(world,c,f,1,0xffc2dbe4,0xffbdd3db);
            boolean detailed=detail!=null&&f.widthKm<=60;
            ArrayList<RoadLabel> names=new ArrayList<>();
            if(f.widthKm<2000)roads(world,c,f,2,false,names);
            if(detailed)roads(detail,c,f,3,true,names);
            ArrayList<RectF> occupied=new ArrayList<>();if(pin)occupied.add(new RectF(W/2f-19,H/2f-19,W/2f+19,H/2f+19));occupied.add(new RectF(0,H-24,W,H));
            int shown=0;for(Place place:places(world,f,400)){
                long minimum=f.widthKm>4000?1000000:f.widthKm>1000?100000:f.widthKm>250?20000:f.widthKm>80?4000:0;if(place.pop<minimum)continue;
                float x=f.x(place.lon),y=f.y(place.lat);if(label(c,p,occupied,place.name,x+4,y-4,(place.pop>500000?12.5f:11f),0xff344b4d)){p.setColor(0xff47686b);c.drawCircle(x,y,place.pop>500000?3f:2f,p);shown++;if(shown>=34)break;}
            }
            if(detailed){Set<String> drawn=new HashSet<>();for(RoadLabel n:names){if(drawn.contains(n.name))continue;if(label(c,p,occupied,n.name,n.x,n.y,9.5f,0xff566263))drawn.add(n.name);if(drawn.size()>=15)break;}}
            if(pin){p.setColor(0x44006e72);c.drawCircle(W/2f,H/2f,19,p);p.setColor(Color.WHITE);c.drawCircle(W/2f,H/2f,10.5f,p);p.setColor(0xff007d81);c.drawCircle(W/2f,H/2f,7.5f,p);}
            p.setColor(0xeef8fbf8);c.drawRect(0,H-23,W,H,p);p.setColor(0xff3d5558);p.setTypeface(Typeface.DEFAULT);p.setTextSize(10);
            String displayCredit=detailed?"© OpenStreetMap contributors · Natural Earth · GeoNames":"Natural Earth · GeoNames · Scala regionale";c.drawText(displayCredit,6,H-7,p);
            double target=f.widthKm/5,base=Math.pow(10,Math.floor(Math.log10(target))),k=target/base>=5?5*base:target/base>=2?2*base:base;
            float pixels=(float)(k/f.kmPerPixel);p.setColor(0xeef8fbf8);c.drawRoundRect(7,7,Math.max(68,pixels+18),32,5,5,p);p.setColor(0xff344b4d);p.setStrokeWidth(2);c.drawLine(13,25,13+pixels,25,p);p.setTextSize(10);c.drawText(k>=1?String.format(Locale.ROOT,"%.0f km",k):String.format(Locale.ROOT,"%.0f m",k*1000),13,18,p);
            ok=true;return bitmap;
        }finally{if(!ok)bitmap.recycle();}
    }
    static Result render(Context c,double lat,double lon,double requestedKm,boolean pin)throws Exception{
        if(!Double.isFinite(lat)||!Double.isFinite(lon)||Math.abs(lat)>90||Math.abs(lon)>180)throw new IllegalArgumentException();
        try(SQLiteDatabase world=open(c,WORLD)){
            if(world==null)throw new IOException("Atlas world missing");
            SQLiteDatabase detail=null;
            // Do not unpack the detail database outside its known region.
            try{
                if(hasDetail(c)&&lat>=45.34&&lat<=45.66&&lon>=8.94&&lon<=9.37)detail=open(c,DETAIL);
                boolean local=detailContains(detail,lat,lon);
                double km=requestedKm<=0?(local?3:80):Math.max(local?1.5:35,Math.min(8000,requestedKm));
                String place=nearestPlace(world,lat,lon),road=local?closestRoad(detail,lat,lon):"";
                String address=!road.isEmpty()?"Presso "+road+(place.isEmpty()?"":", "+place):place.isEmpty()?"":"Vicino a "+place;
                String credit=WORLD_CREDIT+(local&&km<=60?" · © OpenStreetMap contributors (ODbL)":" · Scala regionale");
                Bitmap map=draw(world,local?detail:null,new AtlasGeo.Frame(lat,lon,km,W,H),pin,credit);
                return new Result(map,credit,address,local&&km<=60,km);
            }finally{if(detail!=null)detail.close();}
        }
    }
    static LocationPacket position(Context c,double lat,double lon){
        try{
            Result r=render(c,lat,lon,0,true);
            try{ByteArrayOutputStream o=new ByteArrayOutputStream();if(r.image.compress(Bitmap.CompressFormat.PNG,100,o)&&o.size()<=LocationPacket.MAX_IMAGE)return new LocationPacket(lat,lon,r.address,r.credit,o.toByteArray());
                o.reset();if(r.image.compress(Bitmap.CompressFormat.JPEG,90,o)&&o.size()<=LocationPacket.MAX_IMAGE)return new LocationPacket(lat,lon,r.address,r.credit,o.toByteArray());
                return new LocationPacket(lat,lon,r.address,"",new byte[0]);}finally{r.image.recycle();}
        }catch(Exception|OutOfMemoryError e){return new LocationPacket(lat,lon,"","",new byte[0]);}
    }
}
