package com.ferra.directchat;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
/** User-provided raster MBTiles + optional local address index. No network APIs. */
final class OfflineMaps {
    static final long MAP_LIMIT=2L*1024*1024*1024,ADDRESS_LIMIT=32L*1024*1024;
    static final java.util.concurrent.ExecutorService WORKER=java.util.concurrent.Executors.newSingleThreadExecutor();
    private static File dir(Context c){File d=new File(c.getFilesDir(),"offline-maps");d.mkdirs();return d;}
    static File installed(Context c,boolean addresses){return new File(dir(c),addresses?"addresses.csv":"map.mbtiles");}
    static boolean has(Context c,boolean addresses){return installed(c,addresses).isFile();}
    static synchronized void remove(Context c,boolean addresses)throws IOException{File f=installed(c,addresses);if(f.exists()&&!f.delete())throw new IOException();}
    static synchronized void install(Context c,boolean addresses,InputStream in)throws Exception{
        if(in==null)throw new IOException();
        File tmp=File.createTempFile("import-",".tmp",dir(c));long max=addresses?ADDRESS_LIMIT:MAP_LIMIT;
        try(InputStream source=in){
            try(FileOutputStream out=new FileOutputStream(tmp)){byte[] b=new byte[65536];long size=0;int n;while((n=source.read(b))!=-1){if(n==0)continue;size+=n;if(size>max)throw new IOException("Archivio troppo grande");out.write(b,0,n);}if(size==0)throw new IOException("Archivio vuoto");out.getFD().sync();}
            if(addresses){if(scanAddresses(tmp,0,0,true)==null)throw new IOException("Indice non valido");}
            else validateMap(tmp);
            // Atomic replacement on the same filesystem; preserve previous data on failure.
            android.system.Os.rename(tmp.getAbsolutePath(),installed(c,addresses).getAbsolutePath());
        }finally{tmp.delete();}
    }
    private static SQLiteDatabase open(File f){SQLiteDatabase db=SQLiteDatabase.openDatabase(f.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY|SQLiteDatabase.NO_LOCALIZED_COLLATORS);try{db.execSQL("PRAGMA query_only=ON");return db;}catch(RuntimeException e){db.close();throw e;}}
    private static String metadata(SQLiteDatabase db,String key){try(Cursor cur=db.rawQuery("SELECT substr(value,1,1000) FROM metadata WHERE name=? LIMIT 1",new String[]{key})){return cur.moveToFirst()?cur.getString(0):"";}catch(Exception e){return "";}}
    private static String credit(SQLiteDatabase db){String raw=metadata(db,"attribution");if(raw==null)raw="";String value=LocationPacket.clean(raw.replaceAll("<[^>]*>","").replace("&copy;","©").replace("&amp;","&"),300);return value;}
    private static void validateMap(File file)throws Exception{
        try(SQLiteDatabase db=open(file)){
            String format=metadata(db,"format");if(format==null||!format.toLowerCase(Locale.ROOT).matches("png|jpg|jpeg|webp"))throw new IOException("Servono tile raster PNG/JPEG/WebP");
            if(credit(db).isEmpty())throw new IOException("Attribuzione cartografica mancante");
            try(Cursor c=db.rawQuery("SELECT zoom_level,tile_column,tile_row,tile_data FROM tiles WHERE length(tile_data) BETWEEN 1 AND 1048576 LIMIT 1",null)){
                if(!c.moveToFirst())throw new IOException("Nessuna mappa raster");Bitmap b=tile(c.getBlob(3));if(b==null)throw new IOException("Tile non valido");b.recycle();
            }
        }
    }
    /** Limit compressed size before allocating in the image decoder. */
    private static Bitmap tile(byte[] data){
        if(data==null||data.length<8||data.length>1048576)return null;
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(data,0,data.length,o);
        if(o.outWidth<=0||o.outHeight<=0||o.outWidth>512||o.outHeight>512||!("image/png".equals(o.outMimeType)||"image/jpeg".equals(o.outMimeType)||"image/webp".equals(o.outMimeType)))return null;
        o.inJustDecodeBounds=false;return BitmapFactory.decodeByteArray(data,0,data.length,o);
    }
    private static Bitmap readTile(SQLiteDatabase db,int z,int col,int row){
        int n=1<<z;if(row<0||row>=n)return null;col=Math.floorMod(col,n);
        try(Cursor c=db.rawQuery("SELECT tile_data FROM tiles WHERE zoom_level=? AND tile_column=? AND tile_row=? AND length(tile_data) BETWEEN 1 AND 1048576 LIMIT 1",new String[]{Integer.toString(z),Integer.toString(col),Integer.toString(OfflineGeo.tms(row,z))})){return c.moveToFirst()?tile(c.getBlob(0)):null;}
    }
    private static Bitmap render(SQLiteDatabase db,double lat,double lon,int z){
        int w=LocationPacket.WIDTH,h=LocationPacket.HEIGHT;
        double left=OfflineGeo.x(lon,z)*256-w/2d,top=OfflineGeo.y(lat,z)*256-h/2d;
        Bitmap result=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);boolean complete=false;
        try{
            Canvas c=new Canvas(result);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
            int minX=(int)Math.floor(left/256),maxX=(int)Math.floor((left+w-1)/256),minY=(int)Math.floor(top/256),maxY=(int)Math.floor((top+h-1)/256);
            for(int y=minY;y<=maxY;y++)for(int x=minX;x<=maxX;x++){Bitmap b=readTile(db,z,x,y);if(b==null)return null;try{float l=(float)(x*256d-left),t=(float)(y*256d-top);c.drawBitmap(b,null,new RectF(l,t,l+256,t+256),p);}finally{b.recycle();}}
            // The marker is exactly at the center, not at the nearest address.
            p.setColor(0x55ffffff);c.drawCircle(w/2f,h/2f,19,p);p.setColor(Color.WHITE);c.drawCircle(w/2f,h/2f,11,p);p.setColor(0xff007d81);c.drawCircle(w/2f,h/2f,8,p);
            complete=true;return result;
        }finally{if(!complete)result.recycle();}
    }
    static synchronized LocationPacket position(Context c,double lat,double lon){
        String address="",attribution="";byte[] bytes=new byte[0];
        if(has(c,true)){try{String s=scanAddresses(installed(c,true),lat,lon,false);if(s!=null)address=s;}catch(Exception ignored){}}
        if(Math.abs(lat)<=85.05112878&&has(c,false)){
            try(SQLiteDatabase db=open(installed(c,false))){
                attribution=credit(db);
                if(!attribution.isEmpty())for(int z=18;z>=8;z--){
                    Bitmap map=render(db,lat,lon,z);if(map==null)continue;
                    try{ByteArrayOutputStream out=new ByteArrayOutputStream();if(map.compress(Bitmap.CompressFormat.PNG,100,out)&&out.size()<=LocationPacket.MAX_IMAGE){bytes=out.toByteArray();break;}
                        out.reset();if(map.compress(Bitmap.CompressFormat.JPEG,88,out)&&out.size()<=LocationPacket.MAX_IMAGE){bytes=out.toByteArray();break;}
                    }finally{map.recycle();}
                }
            }catch(Exception|OutOfMemoryError ignored){}
        }
        if(bytes.length==0){
            LocationPacket builtin=BuiltinAtlas.position(c,lat,lon);
            return new LocationPacket(lat,lon,address.isEmpty()?builtin.address:address,builtin.credit,builtin.image);
        }
        return new LocationPacket(lat,lon,address,attribution,bytes);
    }
    /** UTF-8 lines lat;lon;address. Suggest only a nearby address, never assert it is exact. */
    private static String scanAddresses(File file,double lat,double lon,boolean validateOnly)throws IOException{
        double best=80;String nearest=null;int rows=0;
        try(BufferedReader r=new BufferedReader(new InputStreamReader(new FileInputStream(file),StandardCharsets.UTF_8))){
            String line;while((line=boundedLine(r))!=null){if(line.trim().isEmpty()||line.startsWith("#")||line.equals("lat;lon;address"))continue;String[] s=line.split(";",3);if(s.length!=3)throw new IOException("Formato indirizzo");
                try{double a=Double.parseDouble(s[0]),b=Double.parseDouble(s[1]);String name=LocationPacket.clean(s[2],240);if(!Double.isFinite(a)||!Double.isFinite(b)||Math.abs(a)>90||Math.abs(b)>180||name.isEmpty())throw new IllegalArgumentException();rows++;if(!validateOnly){double d=OfflineGeo.distance(lat,lon,a,b);if(d<=best){best=d;nearest=name;}}}catch(IllegalArgumentException e){throw new IOException("Coordinate indirizzo non valide");}
            }
        }
        return validateOnly?(rows>0?"OK":null):nearest;
    }
    private static String boundedLine(BufferedReader r)throws IOException{
        StringBuilder b=new StringBuilder();int ch;
        while((ch=r.read())!=-1){if(ch=='\n')break;if(b.length()>=512)throw new IOException("Riga troppo lunga");b.append((char)ch);}
        if(ch==-1&&b.length()==0)return null;String s=b.toString();if(s.startsWith("\uFEFF"))s=s.substring(1);return s.endsWith("\r")?s.substring(0,s.length()-1):s;
    }
    static Bitmap decodePreview(LocationPacket p){
        if(p.image.length==0)return null;
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(p.image,0,p.image.length,o);
        if(o.outWidth!=LocationPacket.WIDTH||o.outHeight!=LocationPacket.HEIGHT||!("image/png".equals(o.outMimeType)||"image/jpeg".equals(o.outMimeType)))throw new IllegalArgumentException("Anteprima non valida");
        o.inJustDecodeBounds=false;o.inPreferredConfig=Bitmap.Config.RGB_565;Bitmap b=BitmapFactory.decodeByteArray(p.image,0,p.image.length,o);if(b==null)throw new IllegalArgumentException("Anteprima non valida");return b;
    }
}
