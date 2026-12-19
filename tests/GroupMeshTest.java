package com.ferra.directchat;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import javax.crypto.spec.SecretKeySpec;

public final class GroupMeshTest {
    static int checks;
    interface Checked{void run()throws Exception;}
    static void pass(boolean b,String description){if(!b)throw new AssertionError(description);checks++;System.out.println("PASS "+description);}
    static void reject(Checked x,String description)throws Exception{try{x.run();}catch(Exception e){pass(true,description);return;}throw new AssertionError(description);}
    static class Endpoint implements TransferEngine.Link{
        final TransferEngine engine; final BlobStore blobs; final String group; final Queue<String> wire=new ArrayDeque<>();
        final Set<String> seen=new HashSet<>();boolean allowed=true,done,ok;BlobStore.Meta received;
        Endpoint(BlobStore blobs,String group){this.blobs=blobs;this.group=group;engine=new TransferEngine(blobs,this);}
        public boolean send(String f){wire.add(f);return true;}
        public boolean canOffer(FileWire f){return allowed&&f.group.equals(group);}
        public boolean alreadyReceived(String id){return false;}
        public boolean alreadyReceived(FileWire f){return f.group.equals(group)&&seen.contains(f.id);}
        public void offered(FileWire f,Runnable accept,Runnable decline){accept.run();}
        public boolean received(FileWire f,BlobStore.Meta meta){if(!canOffer(f))return false;received=meta;seen.add(f.id);return true;}
        public void finished(String id,boolean ok){done=true;this.ok=ok;}
        public void progress(String id,long done,long total){}
        void step(Endpoint to){if(!wire.isEmpty())to.engine.frame(wire.remove());}
    }
    static void pump(Endpoint a,Endpoint b){for(int i=0;i<20000;i++){if(a.wire.isEmpty()&&b.wire.isEmpty())return;a.step(b);b.step(a);}throw new AssertionError("loop");}
    static BlobStore store(Path root,String name)throws Exception{return new BlobStore(root.resolve(name).toFile(),new SecretKeySpec(SignalCrypto.random(32),"AES"));}
    public static void main(String[] args)throws Exception{
        SignalCrypto a=new SignalCrypto(SignalCrypto.generate()),b=new SignalCrypto(SignalCrypto.generate()),c=new SignalCrypto(SignalCrypto.generate()),outsider=new SignalCrypto(SignalCrypto.generate());
        String oa=OnionId.fromPublic(SignalCrypto.random(32)),ob=OnionId.fromPublic(SignalCrypto.random(32)),oc=OnionId.fromPublic(SignalCrypto.random(32));
        GroupWire.Member ma=new GroupWire.Member(a.hex,oa,"Owner"),mb=new GroupWire.Member(b.hex,ob,"B"),mc=new GroupWire.Member(c.hex,oc,"C");
        List<GroupWire.Member> members=Arrays.asList(ma,mb,mc);
        GroupWire.Roster g=GroupWire.make(a,"Amici",members),other=GroupWire.make(a,"Other",members);
        pass(GroupWire.parse(g.encoded).hash.equals(g.hash)&&g.owner.equals(a.code)&&g.contains(c.code),"signed roster verified with three distinct identities");
        pass(!g.contains(outsider.code),"outsider not in signed roster");
        byte[] raw=Base64.getUrlDecoder().decode(g.encoded);raw[raw.length-1]^=1;String mutated=Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        reject(()->GroupWire.parse(mutated),"tampered roster rejected");
        reject(()->GroupWire.make(a,"Bad",Arrays.asList(ma,mb,mb)),"duplicate member rejected");
        reject(()->GroupWire.make(a,"Bad",Arrays.asList(ma,mb,new GroupWire.Member(c.hex,ob,"C"))),"duplicate onion rejected");
        reject(()->GroupWire.make(a,"Bad",Arrays.asList(ma,mb)),"two-person roster rejected");
        String da=GroupWire.decision(g,a,GroupWire.ACTIVE),db=GroupWire.decision(g,b,GroupWire.ACTIVE),dc=GroupWire.decision(g,c,GroupWire.ACTIVE),leave=GroupWire.decision(g,b,GroupWire.DECLINED);
        pass(GroupWire.validateDecision(g,db).equals(b.code),"membership acceptance signed by member");
        reject(()->GroupWire.validateDecision(other,db),"acceptance not reusable in another group");
        reject(()->GroupWire.validateDecision(g,db.substring(0,65)+"2"+db.substring(66)),"forged refusal rejected");
        reject(()->GroupWire.decision(g,outsider,GroupWire.ACTIVE),"outsider cannot sign participation");
        pass(GroupWire.mayMerge(GroupWire.PENDING,GroupWire.ACTIVE)&&GroupWire.mayMerge(GroupWire.ACTIVE,GroupWire.DECLINED)&&!GroupWire.mayMerge(GroupWire.DECLINED,GroupWire.ACTIVE),"leave monotonic against replay");
        pass(GroupWire.validateDecision(g,leave).equals(b.code),"signed leave validated");
        pass(!GroupWire.allowed(g,b.code,c.code,GroupWire.ACTIVE,GroupWire.PENDING)&&!GroupWire.allowed(g,b.code,c.code,GroupWire.ACTIVE,GroupWire.DECLINED),"pending or departed member cannot exchange group data");
        pass(!GroupWire.allowed(g,b.code,outsider.code,GroupWire.ACTIVE,GroupWire.ACTIVE),"outsider blocked even when designated active");
        Map<String,String> bState=new HashMap<>(),cState=new HashMap<>();
        bState.put(a.code,da);bState.put(b.code,db);cState.put(a.code,da);cState.put(c.code,dc);
        String id=UUID.randomUUID().toString();
        pass(!GroupWire.localId(g.id,b.code,id).equals(GroupWire.localId(g.id,c.code,id))&&!GroupWire.localId(g.id,b.code,id).equals(GroupWire.localId(other.id,b.code,id)),"local IDs isolated by author and group");
        pass(GroupWire.supports(GroupWire.nonce())&&DeleteWire.supports(GroupWire.nonce())&&StatusWire.supports(GroupWire.nonce())&&!GroupWire.supports(DeleteWire.nonce()),"group capability retains older protocol markers");
        reject(()->GroupWire.validate("U T "+g.id+" "+id+" "),"blank group message rejected");
        reject(()->GroupWire.validate("U D "+g.id+" "+id+" injected"),"malformed group deletion rejected");
        reject(()->GroupWire.validate("U S "+g.id+" "+FileWire.b64(db+"\n"+db)),"duplicate membership decision rejected");
        // Creator A has no live socket. Only B and C establish a channel and directly
        // authenticate the keys pinned in the roster. This tests the real transport codec,
        // not an Android service or a public Tor circuit.
        ExecutorService worker=Executors.newSingleThreadExecutor();
        try(ServerSocket server=new ServerSocket(0,1,SocksOnion.LOOPBACK)){
            Future<Boolean> result=worker.submit(()->{try(Socket socket=server.accept()){
                socket.setSoTimeout(5000);DataInputStream in=new DataInputStream(socket.getInputStream());DataOutputStream out=new DataOutputStream(socket.getOutputStream());
                TorHandshake.Result r=TorHandshake.server(in,out,c,oc,"C",p->p.groupV14&&p.code.equals(b.code)&&p.onion.equals(ob));
                try{
                    String sync=TorHandshake.encrypted(in,r.cipher);String[] parts=sync.split(" ");for(String decision:GroupWire.unpack(parts[3]))cState.put(GroupWire.validateDecision(g,decision),decision);
                    TorHandshake.encrypted(out,r.cipher,GroupWire.sync(g,GroupWire.bundle(cState)));
                    if(!GroupWire.allowed(g,c.code,b.code,GroupWire.decisionState(cState.get(c.code)),GroupWire.decisionState(cState.get(b.code))))return false;
                    if(!TorHandshake.encrypted(in,r.cipher).equals(GroupWire.text(g.id,id,"Ciao da B")))return false;
                    TorHandshake.encrypted(out,r.cipher,GroupWire.command("K",g.id,id));TorHandshake.encrypted(out,r.cipher,GroupWire.command("R",g.id,id));
                    return TorHandshake.encrypted(in,r.cipher).equals(GroupWire.command("Q",g.id,id));
                }finally{r.cipher.close();}
            }});
            try(Socket socket=new Socket(SocksOnion.LOOPBACK,server.getLocalPort())){
                socket.setSoTimeout(5000);DataInputStream in=new DataInputStream(socket.getInputStream());DataOutputStream out=new DataOutputStream(socket.getOutputStream());
                TorHandshake.Result r=TorHandshake.client(in,out,b,ob,"B",new TorInvite(oc,c.hex,"-"));
                try{pass(r.peer.groupV14&&r.peer.code.equals(c.code),"B authenticates C directly without creator");
                    TorHandshake.encrypted(out,r.cipher,GroupWire.sync(g,GroupWire.bundle(bState)));
                    String sync=TorHandshake.encrypted(in,r.cipher);for(String decision:GroupWire.unpack(sync.split(" ")[3]))bState.put(GroupWire.validateDecision(g,decision),decision);
                    pass(GroupWire.allowed(g,b.code,c.code,GroupWire.decisionState(bState.get(b.code)),GroupWire.decisionState(bState.get(c.code))),"B learns C acceptance from C without A");
                    TorHandshake.encrypted(out,r.cipher,GroupWire.text(g.id,id,"Ciao da B"));
                    pass(TorHandshake.encrypted(in,r.cipher).equals(GroupWire.command("K",g.id,id)),"message delivered directly with A offline");
                    pass(TorHandshake.encrypted(in,r.cipher).equals(GroupWire.command("R",g.id,id)),"read receipt returns directly");TorHandshake.encrypted(out,r.cipher,GroupWire.command("Q",g.id,id));
                    pass(result.get(5,TimeUnit.SECONDS),"C validates signed B acceptance and receives direct group text");
                    pass(GroupWire.digest(GroupWire.bundle(bState)).equals(GroupWire.digest(GroupWire.bundle(cState))),"membership converges without centralized state");
                }finally{r.cipher.close();}
            }
        }finally{worker.shutdownNow();}
        // Previous actual 1.3 handshake, not a feature flag simulation.
        ExecutorService legacyWorker=Executors.newSingleThreadExecutor();
        try(ServerSocket server=new ServerSocket(0,1,SocksOnion.LOOPBACK)){
            Future<Boolean> result=legacyWorker.submit(()->{try(Socket socket=server.accept()){
                socket.setSoTimeout(5000);DataInputStream in=new DataInputStream(socket.getInputStream());DataOutputStream out=new DataOutputStream(socket.getOutputStream());
                V13Handshake.Result r=V13Handshake.server(in,out,c,oc,"Legacy",p->true);
                try{return r.peer.deleteV13&&TorHandshake.encrypted(in,r.cipher).equals("M "+id+" private");}finally{r.cipher.close();}
            }});
            try(Socket socket=new Socket(SocksOnion.LOOPBACK,server.getLocalPort())){
                socket.setSoTimeout(5000);DataInputStream in=new DataInputStream(socket.getInputStream());DataOutputStream out=new DataOutputStream(socket.getOutputStream());
                TorHandshake.Result r=TorHandshake.client(in,out,b,ob,"B",new TorInvite(oc,c.hex,"-"));
                try{pass(!r.peer.groupV14&&r.peer.deleteV13,"old peer detected; only private messages allowed");TorHandshake.encrypted(out,r.cipher,"M "+id+" private");pass(result.get(5,TimeUnit.SECONDS),"1.3 private text still works");}finally{r.cipher.close();}
            }
        }finally{legacyWorker.shutdownNow();}
        Path root=Files.createTempDirectory("veylo-group");
        try{
            BlobStore x=store(root,"x"),y=store(root,"y"),z=store(root,"z");byte[] contents=new byte[30000];new Random(14).nextBytes(contents);BlobStore.Meta meta=x.importStream(new ByteArrayInputStream(contents),BlobStore.MAX);
            String frame=FileWire.groupOffer(id,"FILE","file.bin","application/octet-stream",meta.size,meta.hash,g.id);
            pass(FileWire.parse(frame).group.equals(g.id),"group attachment offer bound to group");
            reject(()->FileWire.parse(FileWire.groupOffer(id,"AVATAR","avatar.jpg","image/jpeg",meta.size,meta.hash,g.id)),"group avatar offer rejected");
            Endpoint tx=new Endpoint(x,g.id),rx=new Endpoint(y,g.id),tx2=new Endpoint(x,g.id),rx2=new Endpoint(z,g.id);
            tx.engine.start(new TransferEngine.Job(id,"FILE","file.bin","application/octet-stream",meta,g.id));tx2.engine.start(new TransferEngine.Job(id,"FILE","file.bin","application/octet-stream",meta,g.id));
            tx.step(rx);tx2.step(rx2);pass(rx.engine.receiving()&&rx2.engine.receiving(),"independent fanout transfers to two members");
            pump(tx,rx);pump(tx2,rx2);
            pass(tx.done&&tx.ok&&tx2.done&&tx2.ok&&Arrays.equals(y.small(rx.received,40000),contents)&&Arrays.equals(z.small(rx2.received,40000),contents),"each member persists its own complete attachment");
            rx.engine.frame(FileWire.end(id));pass(rx.wire.remove().equals(FileWire.result(id,true)),"group final ACK can be retried");
            Endpoint denied=new Endpoint(z,other.id);denied.engine.frame(frame);pass(denied.wire.remove().equals(FileWire.result(id,false))&&!denied.engine.receiving(),"attachment to unauthorized group blocked");
            Endpoint cancelTx=new Endpoint(x,g.id),cancelRx=new Endpoint(store(root,"cancel"),g.id);String id2=UUID.randomUUID().toString();
            cancelTx.engine.start(new TransferEngine.Job(id2,"FILE","file.bin","application/octet-stream",meta,g.id));cancelTx.step(cancelRx);cancelRx.step(cancelTx);cancelTx.step(cancelRx);
            cancelRx.engine.cancelIncomingGroup(other.id);pass(cancelRx.engine.receiving(),"unrelated group cancellation cannot interrupt transfer");
            cancelRx.engine.cancelIncomingGroup(g.id);pass(!cancelRx.engine.receiving()&&cancelRx.blobs.used()==0,"leaving group removes partial encrypted attachment");
        }finally{try(java.util.stream.Stream<Path> files=Files.walk(root)){files.sorted(Comparator.reverseOrder()).forEach(f->{try{Files.delete(f);}catch(IOException ignored){}});}}
        System.out.println("GROUP MESH ASSERTIONS: "+checks);
    }
}
