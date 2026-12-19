package com.ferra.directchat;
import java.util.*;
/** Bounded sliding window over the same cumulative ACK wire. Compatible with one-at-a-time receivers. */
final class TransferEngine {
    interface Link {
        boolean send(String frame);
        void offered(FileWire offer,Runnable accept,Runnable decline);
        boolean alreadyReceived(String id);
        default boolean canOffer(FileWire offer){return true;}
        default boolean alreadyReceived(FileWire offer){return alreadyReceived(offer.id);}
        boolean received(FileWire offer,BlobStore.Meta meta);
        // Callback on the engine's owner thread; default preserves older clients/tests.
        default void inspect(FileWire offer,BlobStore.Meta meta,java.util.function.Consumer<DeepScanner.Result> done){done.accept(DeepScanner.CLEAN);}
        default boolean quarantined(FileWire offer,BlobStore.Meta meta,DeepScanner.Result result){return false;}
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
    private Job outgoing;private FileWire incoming;private BlobStore.Writer writer;private BlobStore.Meta pendingScan;
    private final LinkedHashSet<String> rejected=new LinkedHashSet<>();
    private final LinkedHashMap<String,FileWire> completed=new LinkedHashMap<>();
    private void remember(FileWire f){completed.put(f.id,f);if(completed.size()>128)completed.remove(completed.keySet().iterator().next());}
    static final int WINDOW=24;
    private static final long OFFER_RETRY=6000,ACK_RETRY=30000,RECEIVE_TIMEOUT=180000;
    static long now(){return System.nanoTime()/1000000L;}
    enum Phase { NONE, OFFER, SENDING, VERIFYING }
    Phase phase(){if(outgoing==null)return Phase.NONE;if(waiting==null)return Phase.SENDING;return waiting.startsWith("F E ")?Phase.VERIFYING:Phase.OFFER;}
    private int next,sentThrough;private long lastSend,lastReceive,lastAck;private String waiting;
    TransferEngine(BlobStore blobs,Link link){this.blobs=blobs;this.link=link;}
    boolean busy(){return outgoing!=null;}boolean receiving(){return incoming!=null;}String outgoingId(){return outgoing==null?"":outgoing.id;}
    void start(Job j){if(outgoing!=null)return;outgoing=j;waiting=j.offer();next=sentThrough=0;lastSend=now()-OFFER_RETRY;lastAck=now();tick();}
    void tick(){
        long now=now();
        if(outgoing!=null){
            if(waiting!=null){if(now-lastSend>=OFFER_RETRY&&link.send(waiting))lastSend=now;}
            else if(now-lastAck>=ACK_RETRY){sentThrough=next;lastAck=now;fill();}
            else fill();
        }
        if(incoming!=null&&now-lastReceive>RECEIVE_TIMEOUT)reject(incoming);
    }
    private void emit(String frame){waiting=frame;lastSend=now();link.send(frame);}
    private void fill(){
        if(outgoing==null||waiting!=null)return;
        int n=FileWire.count(outgoing.meta.size);
        try{
            while(sentThrough<n&&sentThrough-next<WINDOW){
                if(!link.send(FileWire.data(outgoing.id,sentThrough,blobs.read(outgoing.meta,sentThrough))))break;
                sentThrough++;
            }
        }catch(Exception e){String id=outgoing.id;outgoing=null;waiting=null;link.finished(id,false);}
    }
    void cancelOutgoing(String id){if(outgoing!=null&&outgoing.id.equals(id)){outgoing=null;waiting=null;next=sentThrough=0;lastSend=lastAck=0;}}
    void cancelIncoming(String id){if(incoming!=null&&incoming.id.equals(id))clearIncoming();}
    void cancelIncoming(String id,String group){if(incoming!=null&&incoming.id.equals(id)&&incoming.group.equals(group))clearIncoming();}
    void cancelIncomingGroup(String group){if(incoming!=null&&incoming.group.equals(group))clearIncoming();}
    void reset(){outgoing=null;waiting=null;next=sentThrough=0;lastSend=lastAck=0;clearIncoming();rejected.clear();completed.clear();}
    private void clearIncoming(){if(writer!=null)writer.close();writer=null;if(pendingScan!=null)blobs.delete(pendingScan.blob);pendingScan=null;incoming=null;}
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
                    if(outgoing!=null&&outgoing.id.equals(f.id)){String id=outgoing.id;boolean ok=f.op.equals("K");if(ok&&(waiting==null||!waiting.startsWith("F O ")&&!waiting.startsWith("F E ")))return;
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
                lastReceive=now();link.send(FileWire.req(f.id,writer.index));
            }return;
        }
        if(blobs.used()+f.size+FileWire.count(f.size)*28L>BlobStore.QUOTA){link.send(FileWire.result(f.id,false));return;}
        incoming=f;lastReceive=now();
        Runnable accept=()->{
            if(incoming!=f||writer!=null||pendingScan!=null)return;
            try{writer=blobs.writer();lastReceive=now();link.send(FileWire.req(f.id,0));link.progress(f.id,0,f.size);}
            catch(Exception e){reject(f);}
        };
        if("AVATAR".equals(f.kind))accept.run();else link.offered(f,accept,()->reject(f));
    }
    private void request(FileWire f)throws Exception{
        if(outgoing==null||!outgoing.id.equals(f.id))return;
        int n=FileWire.count(outgoing.meta.size);if(f.index>n)return;
        if(waiting!=null&&waiting.startsWith("F O ")){
            if(f.index!=0)return;waiting=null;next=sentThrough=0;lastAck=now();link.progress(f.id,0,outgoing.meta.size);fill();return;
        }
        if(f.index<next||f.index>sentThrough)return;
        if(f.index==next)return; // Duplicate ACKs must not enlarge the window or enqueue duplicates.
        next=f.index;lastAck=now();
        link.progress(f.id,Math.min(outgoing.meta.size,(long)next*BlobStore.CHUNK),outgoing.meta.size);
        if(next==n)emit(FileWire.end(f.id));else fill();
    }
    private void chunk(FileWire f)throws Exception{
        if(incoming==null||writer==null||!incoming.id.equals(f.id))return;
        if(f.index!=writer.index){link.send(FileWire.req(f.id,writer.index));return;}
        long remaining=incoming.size-writer.size;
        if(remaining<=0||f.data.length!=Math.min(BlobStore.CHUNK,remaining)){reject(incoming);return;}
        try{writer.append(f.data);}catch(Exception e){reject(incoming);return;}
        lastReceive=now();link.progress(f.id,writer.size,incoming.size);
        link.send(FileWire.req(f.id,writer.index));
    }
    private void complete(FileWire f)throws Exception{
        if(incoming!=null&&pendingScan!=null&&incoming.id.equals(f.id))return;
        if(rejected.contains(f.id)){link.send(FileWire.result(f.id,false));return;}
        if(incoming==null||writer==null||!incoming.id.equals(f.id)){FileWire previous=completed.get(f.id);if(previous!=null?link.canOffer(previous)&&link.alreadyReceived(previous):link.alreadyReceived(f.id))link.send(FileWire.result(f.id,true));return;}
        if(link.alreadyReceived(incoming)){remember(incoming);clearIncoming();link.send(FileWire.result(f.id,true));return;}
        if(writer.size!=incoming.size){link.send(FileWire.req(f.id,writer.index));return;}
        FileWire o=incoming;
        try{
            BlobStore.Meta meta=writer.finish(o.size,o.hash);writer.close();writer=null;pendingScan=meta;lastReceive=now();
            link.inspect(o,meta,result->finishInspection(o,meta,result));
        }catch(Exception e){reject(o);}
    }
    private void finishInspection(FileWire o,BlobStore.Meta meta,DeepScanner.Result result){
        if(incoming!=o||pendingScan!=meta)return; // reset/revocation already removed the staged blob
        boolean ok=false,retained=false;
        try{
            if(link.canOffer(o)){
                if(result!=null&&result.clean())ok=link.received(o,meta);
                else retained=link.quarantined(o,meta,result==null?DeepScanner.unavailable("Scansione non completata"):result);
            }
        }catch(Exception ignored){}
        if(ok||retained)pendingScan=null;
        if(ok)remember(o);else{rejected.add(o.id);if(rejected.size()>128)rejected.remove(rejected.iterator().next());}
        clearIncoming();link.send(FileWire.result(o.id,ok));
    }
}
