package com.ferra.directchat;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import javax.crypto.SecretKey;

/** Only locally selected SAF documents; no networking. Stage restored blobs in
 * a fresh private directory and publish metadata + directory in one Vault commit. */
final class LocalBackup {
    static final String MEDIA_DIR="backup_media_dir_v32",LAST="backup_last_v32";
    private static final String[] FIELDS={"chats","profile_name","own_avatar",QuarantineStore.KEY};
    private static final int MAX_FIELD=48*1024*1024;
    private static final long MAX_META=64L*1024*1024;
    interface Progress{void update(int percent,String stage);}
    static final class Snapshot{
        final Map<String,byte[]> values;final TreeMap<String,BlobStore.Meta> media;
        Snapshot(Map<String,byte[]> v,TreeMap<String,BlobStore.Meta> m){values=v;media=m;}
    }
    static boolean isLocalDocument(Context c,android.net.Uri uri){
        if(uri==null||!"content".equals(uri.getScheme())||!android.provider.DocumentsContract.isDocumentUri(c,uri))return false;
        String authority=uri.getAuthority();
        return "com.android.externalstorage.documents".equals(authority)||"com.android.providers.downloads.documents".equals(authority)||"com.android.providers.media.documents".equals(authority);
    }
    static File mediaDirectory(Context c,Vault v)throws Exception{
        byte[] raw=v.get(MEDIA_DIR);String name=raw==null?"dc5-media":new String(raw,StandardCharsets.UTF_8);
        if(!name.equals("dc5-media")&&!name.matches("dc5-media-[0-9a-f-]{36}"))throw new IOException("Archivio media non valido");
        File f=new File(c.getNoBackupFilesDir(),name);if(raw!=null&&!f.isDirectory())throw new IOException("Archivio ripristinato mancante");return f;
    }
    static void cleanOld(Context c,File active){
        File[] files=c.getNoBackupFilesDir().listFiles();if(files==null)return;
        for(File f:files)if(!f.equals(active)&&(f.getName().equals("dc5-media")||f.getName().matches("dc5-media-[0-9a-f-]{36}")))erase(f);
    }
    static void erase(File f){
        File[] list=f.listFiles();if(list!=null)for(File child:list)if(child.isFile())child.delete();
        f.delete();
    }
    static Map<String,byte[]> snapshotFields(ChatRuntime r)throws Exception{
        r.store.save();Map<String,byte[]> fields=new LinkedHashMap<>();
        for(String name:FIELDS){byte[] data=r.vault.get(name);if(data==null)data=name.equals("chats")?new byte[]{'[',']'}:name.equals(QuarantineStore.KEY)?new byte[4]:new byte[0];fields.put(name,data);}
        return fields;
    }
    private static void add(TreeMap<String,BlobStore.Meta> all,BlobStore.Meta m)throws IOException{
        BlobStore.Meta old=all.putIfAbsent(m.blob,m);
        if(old!=null&&(old.size!=m.size||!old.hash.equals(m.hash)))throw new IOException("Metadati allegato incoerenti");
    }
    static Snapshot validated(Vault vault,BlobStore blobs,Map<String,byte[]> values)throws Exception{
        long fields=0;for(byte[] b:values.values()){fields+=b.length;if(b.length>MAX_FIELD||fields>MAX_META)throw new IOException("Metadati troppo grandi");}
        byte[] name=values.get("profile_name");if(name.length==0||!Alias.name(new String(name,StandardCharsets.UTF_8)).equals(new String(name,StandardCharsets.UTF_8)))throw new IOException("Profilo non valido");
        ChatStore chats=new ChatStore(vault,values.get("chats"));
        TreeMap<String,BlobStore.Meta> media=new TreeMap<>();
        for(ChatStore.Contact c:chats.contacts){
            if(!c.avatar.isEmpty())add(media,new BlobStore.Meta(c.avatar,c.avatarSize,c.avatarHash));
            for(ChatStore.Message m:c.messages)if(m.attachment()&&m.revocation==DeleteWire.NONE)add(media,m.meta());
        }
        byte[] av=values.get("own_avatar");if(av.length>0){String[] a=new String(av,StandardCharsets.UTF_8).split(":",-1);if(a.length!=3)throw new IOException("Avatar non valido");add(media,new BlobStore.Meta(a[0],Long.parseLong(a[1]),a[2]));}
        QuarantineStore quarantine=new QuarantineStore(vault,blobs,values.get(QuarantineStore.KEY));
        for(QuarantineStore.Entry e:quarantine.list())add(media,e.meta);
        long total=0;for(BlobStore.Meta m:media.values()){total+=m.size+((m.size+BlobStore.CHUNK-1)/BlobStore.CHUNK)*28;if(total>BlobStore.QUOTA)throw new IOException("Dimensione archivio oltre limite");}
        return new Snapshot(values,media);
    }
    private static final class TransferProgress{
        final Progress p;final long total;long done,last;
        TransferProgress(Progress p,TreeMap<String,BlobStore.Meta> media){this.p=p;long size=0;for(BlobStore.Meta m:media.values())size+=m.size;total=Math.max(1,size);}
        void add(long bytes,String label,boolean force){done+=bytes;long now=android.os.SystemClock.elapsedRealtime();if(force||now-last>=200){last=now;p.update(5+(int)(90L*done/total),label);}}
    }
    static void write(OutputStream dest,SecretKey key,String identity,Snapshot s,BlobStore blobs,Progress p)throws Exception{
        try(DataOutputStream out=new DataOutputStream(new GZIPOutputStream(new BackupCipher.Writer(dest,key),65536))){
            out.writeUTF(identity);
            for(String name:FIELDS){byte[] b=s.values.get(name);out.writeInt(b.length);out.write(b);}
            out.writeInt(s.media.size());int i=0;TransferProgress progress=new TransferProgress(p,s.media);
            for(BlobStore.Meta m:s.media.values()){
                out.writeUTF(m.blob);out.writeLong(m.size);out.writeUTF(m.hash);
                String label="Allegato "+(++i)+" di "+s.media.size();progress.add(0,label,true);
                blobs.export(m,new OutputStream(){
                    @Override public void write(int value)throws IOException{out.write(value);progress.add(1,label,false);}
                    @Override public void write(byte[] b,int off,int len)throws IOException{out.write(b,off,len);progress.add(len,label,false);}
                });
            }
            p.update(97,"Finalizzazione e cifratura");
        }
    }
    static final class Restored{
        final Map<String,byte[]> values;final File directory;
        Restored(Map<String,byte[]> v,File d){values=v;directory=d;}
    }
    static Restored read(InputStream source,SecretKey key,String identity,ChatRuntime runtime,Progress p)throws Exception{
        File dir=new File(runtime.context.getNoBackupFilesDir(),"dc5-media-"+UUID.randomUUID());boolean success=false;
        try(BackupCipher.Reader cipher=new BackupCipher.Reader(source,key);
            DataInputStream in=new DataInputStream(new GZIPInputStream(cipher,65536))){
            if(!identity.equals(in.readUTF()))throw new SecurityException("Backup di un altro profilo");
            Map<String,byte[]> values=new LinkedHashMap<>();long total=0;
            for(String name:FIELDS){int n=in.readInt();if(n<0||n>MAX_FIELD||(total+=n)>MAX_META)throw new IOException("Metadati fuori limite");byte[] b=new byte[n];in.readFully(b);values.put(name,b);}
            Snapshot s=validated(runtime.vault,runtime.blobs,values);
            int count=in.readInt();if(count!=s.media.size())throw new IOException("Numero allegati non valido");
            BlobStore stage=new BlobStore(dir,runtime.vault.key,runtime.vault.mediaKey());
            int i=0;byte[] buf=new byte[BlobStore.CHUNK];TransferProgress progress=new TransferProgress(p,s.media);
            for(BlobStore.Meta m:s.media.values()){
                if(!m.blob.equals(in.readUTF())||m.size!=in.readLong()||!m.hash.equals(in.readUTF()))throw new IOException("Indice allegati non valido");
                String label="Ripristino allegato "+(++i)+" di "+count;progress.add(0,label,true);
                try(BlobStore.Writer writer=stage.restoreWriter(m.blob)){long left=m.size;while(left>0){int n=(int)Math.min(left,buf.length);in.readFully(buf,0,n);writer.append(n==buf.length?buf:Arrays.copyOf(buf,n));left-=n;progress.add(n,label,false);}writer.finish(m.size,m.hash);}
            }
            Arrays.fill(buf,(byte)0);
            if(in.read()!=-1)throw new IOException("Dati inattesi");
            cipher.verifyEnd();
            values.put(MEDIA_DIR,SignalCrypto.bytes(dir.getName()));
            success=true;return new Restored(values,dir);
        }finally{if(!success)erase(dir);}
    }
}
