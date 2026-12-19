package com.ferra.directchat;
import java.io.*;
import java.util.*;

/** The only copy of a quarantined attachment remains in the encrypted BlobStore. */
final class QuarantineStore {
    static final String KEY="protection_quarantine_v1";
    private static final long QUOTA=100L*1024*1024;
    private static final int LIMIT=64;
    static final class Entry {
        final BlobStore.Meta meta;final String name,reason,sender,group,id;final long time;final DeepScanner.Verdict verdict;
        Entry(BlobStore.Meta meta,String name,String reason,String sender,String group,String id,long time,DeepScanner.Verdict verdict){
            this.meta=meta;this.name=name;this.reason=reason;this.sender=sender;this.group=group;this.id=id;this.time=time;this.verdict=verdict;
        }
    }
    private final Vault vault;private final BlobStore blobs;private final ArrayList<Entry> entries=new ArrayList<>();
    QuarantineStore(Vault vault,BlobStore blobs)throws Exception{
        this(vault,blobs,vault.get(KEY));
    }
    QuarantineStore(Vault vault,BlobStore blobs,byte[] data)throws Exception{
        this.vault=vault;this.blobs=blobs;if(data==null)return;
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(data))){
            int n=in.readInt();if(n<0||n>LIMIT)throw new IOException();
            for(int i=0;i<n;i++){BlobStore.Meta m=new BlobStore.Meta(in.readUTF(),in.readLong(),in.readUTF());entries.add(new Entry(m,in.readUTF(),in.readUTF(),in.readUTF(),in.readUTF(),in.readUTF(),in.readLong(),DeepScanner.Verdict.valueOf(in.readUTF())));}
            if(in.read()!=-1)throw new IOException();
        }
    }
    List<Entry> list(){return new ArrayList<>(entries);}
    int size(){return entries.size();}
    Set<String> blobs(){Set<String> ids=new HashSet<>();for(Entry e:entries)ids.add(e.meta.blob);return ids;}
    boolean contains(String sender,FileWire f){for(Entry e:entries)if(e.sender.equals(sender)&&e.group.equals(f.group)&&e.id.equals(f.id))return true;return false;}
    boolean add(String sender,FileWire f,BlobStore.Meta m,DeepScanner.Result result){
        long total=m.size;for(Entry e:entries)total+=e.meta.size;
        if(entries.size()>=LIMIT||total>QUOTA||contains(sender,f))return false;
        Entry e=new Entry(m,f.name,result.reason,sender,f.group,f.id,System.currentTimeMillis(),result.verdict);entries.add(0,e);
        try{save();return true;}catch(Exception ex){entries.remove(e);return false;}
    }
    boolean delete(Entry e){int index=entries.indexOf(e);if(index<0)return false;entries.remove(index);try{save();}catch(Exception ex){entries.add(index,e);return false;}blobs.delete(e.meta.blob);return true;}
    boolean clear(){ArrayList<Entry> old=new ArrayList<>(entries);entries.clear();try{save();}catch(Exception ex){entries.addAll(old);return false;}for(Entry e:old)blobs.delete(e.meta.blob);return true;}
    private void save()throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();try(DataOutputStream d=new DataOutputStream(out)){d.writeInt(entries.size());for(Entry e:entries){d.writeUTF(e.meta.blob);d.writeLong(e.meta.size);d.writeUTF(e.meta.hash);d.writeUTF(e.name);d.writeUTF(e.reason);d.writeUTF(e.sender);d.writeUTF(e.group);d.writeUTF(e.id);d.writeLong(e.time);d.writeUTF(e.verdict.name());}}
        vault.put(KEY,out.toByteArray());
    }
}
