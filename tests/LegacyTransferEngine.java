package com.ferra.directchat;
import java.util.*;
/** Stop-and-wait, authenticated transport enforced by caller. Only one outgoing/incoming file at a time. */
final class LegacyTransferEngine {
    interface Link {
        boolean send(String frame);
        void offered(FileWire offer,Runnable accept,Runnable decline);
        boolean alreadyReceived(String id);
        default boolean canOffer(FileWire offer){return true;}
        default boolean alreadyReceived(FileWire offer){return alreadyReceived(offer.id);}
        boolean received(FileWire offer,BlobStore.Meta meta);
        void finished(String id,boolean ok);
        void progress(String id,long done,long total);
    }
    static final class Job {
        final String id,kind,name,mime,group;final BlobStore.Meta meta;
        Job(String id,String kind,String name,String mime,BlobStore.Meta meta){this(id,kind,name,mime,meta,"");}
        Job(String id,String kind,String name,String mime,BlobStore.Meta meta,String group){this.group=group;this.id=FileWire.uuid(id);this.kind=kind;this.name=name;this.mime=mime;this.meta=meta;}
        String offer(){return group.isEmpty()?FileWire.offer(id,kind,name,mime,meta.size,meta.hash):FileWire.groupOffer(id,kind,name,mime,meta.size,meta.hash,group);}
    }
    private final BlobStore blobs;private final Link link;
    private Job outgoing;private FileWire incoming;private BlobStore.Writer writer;
    private final LinkedHashSet<String> rejected=new LinkedHashSet<>();
    private final LinkedHashMap<String,FileWire> completed=new LinkedHashMap<>();
    private void remember(FileWire f){completed.put(f.id,f);if(completed.size()>128)completed.remove(completed.keySet().iterator().next());}
    private int next;private long lastSend,lastReceive;private String waiting;
    LegacyTransferEngine(BlobStore blobs,Link link){this.blobs=blobs;this.link=link;}
    boolean busy(){return outgoing!=null;}boolean receiving(){return incoming!=null;}String outgoingId(){return outgoing==null?"":outgoing.id;}
    void start(Job j){if(outgoing!=null)return;outgoing=j;waiting=j.offer();next=0;lastSend=0;tick();}
    void tick(){
        long now=System.currentTimeMillis();
        if(outgoing!=null&&waiting!=null&&now-lastSend>=4000){lastSend=now;link.send(waiting);}
        if(incoming!=null&&now-lastReceive>120000)reject(incoming);
    }
    private void emit(String frame){waiting=frame;lastSend=System.currentTimeMillis();link.send(frame);}
    void cancelOutgoing(String id){if(outgoing!=null&&outgoing.id.equals(id)){outgoing=null;waiting=null;next=0;lastSend=0;}}
    void cancelIncoming(String id){if(incoming!=null&&incoming.id.equals(id))clearIncoming();}
    void cancelIncoming(String id,String group){if(incoming!=null&&incoming.id.equals(id)&&incoming.group.equals(group))clearIncoming();}
    void cancelIncomingGroup(String group){if(incoming!=null&&incoming.group.equals(group))clearIncoming();}
    void reset(){outgoing=null;waiting=null;next=0;lastSend=0;clearIncoming();rejected.clear();completed.clear();}
    private void clearIncoming(){if(writer!=null)writer.close();writer=null;incoming=null;}
    private void reject(FileWire current){
        if(incoming!=current)return;rejected.add(current.id);if(rejected.size()>128)rejected.remove(rejected.iterator().next());
        link.send(FileWire.result(current.id,false));clearIncoming();
    }
    void frame(String raw){
        try{
            FileWire f=FileWire.parse(raw);
            switch(f.op){
                case "O": offer(f);break;
                case "R": request(f);break;
                case "D": chunk(f);break;
                case "E": complete(f);break;
                case "K":case "N":
                    if(outgoing!=null&&outgoing.id.equals(f.id)){String id=outgoing.id;boolean ok=f.op.equals("K");if(ok&&waiting!=null&&!waiting.startsWith("F O ")&&!waiting.startsWith("F E "))return;
                        outgoing=null;waiting=null;link.finished(id,ok);}
                    break;
            }
        }catch(Exception ignored){/* malformed or invalid file frame; never write arbitrary paths */}
    }
    private void offer(FileWire f)throws Exception{
        if(!link.canOffer(f)){link.send(FileWire.result(f.id,false));return;}
        if(link.alreadyReceived(f)){remember(f);link.send(FileWire.result(f.id,true));return;}
        if(rejected.contains(f.id)){link.send(FileWire.result(f.id,false));return;}
        if(incoming!=null){
            if(incoming.id.equals(f.id)&&incoming.size==f.size&&incoming.hash.equals(f.hash)&&incoming.kind.equals(f.kind)&&incoming.group.equals(f.group)&&writer!=null){
                lastReceive=System.currentTimeMillis();link.send(FileWire.req(f.id,writer.index));
            }return;
        }
        if(blobs.used()+f.size+FileWire.count(f.size)*28L>BlobStore.QUOTA){link.send(FileWire.result(f.id,false));return;}
        incoming=f;lastReceive=System.currentTimeMillis();
        Runnable accept=()->{
            if(incoming!=f||writer!=null)return;
            try{writer=blobs.writer();lastReceive=System.currentTimeMillis();link.send(FileWire.req(f.id,0));link.progress(f.id,0,f.size);}
            catch(Exception e){reject(f);}
        };
        if("AVATAR".equals(f.kind))accept.run();else link.offered(f,accept,()->reject(f));
    }
    private void request(FileWire f)throws Exception{
        if(outgoing==null||!outgoing.id.equals(f.id))return;
        int n=FileWire.count(outgoing.meta.size);if(f.index>n)return;
        // A retransmitted cumulative ACK is harmless; never go backwards within the same connection.
        if(f.index<next||f.index>next+1||(waiting!=null&&waiting.startsWith("F O ")&&f.index!=0))return;next=f.index;
        link.progress(f.id,Math.min(outgoing.meta.size,(long)next*BlobStore.CHUNK),outgoing.meta.size);
        if(next==n)emit(FileWire.end(f.id));else emit(FileWire.data(f.id,next,blobs.read(outgoing.meta,next)));
    }
    private void chunk(FileWire f)throws Exception{
        if(incoming==null||writer==null||!incoming.id.equals(f.id))return;
        if(f.index!=writer.index){link.send(FileWire.req(f.id,writer.index));return;}
        long remaining=incoming.size-writer.size;
        if(remaining<=0||f.data.length!=Math.min(BlobStore.CHUNK,remaining)){reject(incoming);return;}
        try{writer.append(f.data);}catch(Exception e){reject(incoming);return;}
        lastReceive=System.currentTimeMillis();link.progress(f.id,writer.size,incoming.size);
        link.send(FileWire.req(f.id,writer.index));
    }
    private void complete(FileWire f)throws Exception{
        if(incoming==null||writer==null||!incoming.id.equals(f.id)){FileWire previous=completed.get(f.id);if(previous!=null?link.canOffer(previous)&&link.alreadyReceived(previous):link.alreadyReceived(f.id))link.send(FileWire.result(f.id,true));return;}
        if(link.alreadyReceived(incoming)){remember(incoming);clearIncoming();link.send(FileWire.result(f.id,true));return;}
        if(writer.size!=incoming.size){link.send(FileWire.req(f.id,writer.index));return;}
        BlobStore.Meta meta=null;boolean ok=false;FileWire o=incoming;
        try{meta=writer.finish(o.size,o.hash);ok=link.received(o,meta);}catch(Exception ignored){}
        if(!ok&&meta!=null)blobs.delete(meta.blob);if(ok)remember(o);
        clearIncoming();link.send(FileWire.result(f.id,ok));
    }
}
