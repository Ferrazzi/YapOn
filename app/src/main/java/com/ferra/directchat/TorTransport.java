package com.ferra.directchat;
import android.content.Context;
import android.os.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
/** Only network path in DirectChat: loopback listener -> Tor onion service, loopback SOCKS -> onion.
 * Native Tor daemon owns all public network circuits. No fallback or public discovery. */
final class TorTransport {
    interface Decision{void answer(boolean value);}
    interface Listener {
        void state(boolean available,String address,String status);
        void approve(TorHandshake.Peer peer,Decision decision);
        void connected(Link link);
        void frame(Link link,String frame);
        void disconnected(Link link);
        void failed(String code,String reason);
        void publication(boolean published);
    }
    private final Context context;private final Vault vault;private final SignalCrypto identity;private final Listener ui;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService daemonWorker=Executors.newSingleThreadExecutor();
    private final ThreadPoolExecutor workers=new ThreadPoolExecutor(0,10,30,TimeUnit.SECONDS,new SynchronousQueue<>());
    private final ScheduledExecutorService deadlines=Executors.newSingleThreadScheduledExecutor();
    private final Set<Socket> sockets=Collections.synchronizedSet(new HashSet<>());
    private final Set<Link> links=Collections.synchronizedSet(new HashSet<>());
    private static final class DialAttempt {
        final String code;final long started=SystemClock.elapsedRealtime();final Socket socket=new Socket(Proxy.NO_PROXY);
        volatile DialStatus.Phase phase=DialStatus.Phase.ROUTE;volatile ScheduledFuture<?> deadline;
        DialAttempt(String code){this.code=code;}
    }
    private final ConcurrentHashMap<String,DialAttempt> dialing=new ConcurrentHashMap<>();
    // Calls to connect/cancel originate from the owner thread; map removal can
    // also come from the network worker or deadline thread.
    boolean canDial(){return ready()&&dialing.size()<DialStatus.MAX_DIALS;}
    boolean dialing(String code){return dialing.containsKey(code);}
    boolean hasDials(){return !dialing.isEmpty();}
    String dialPhase(String code){DialAttempt d=dialing.get(code);return d==null?"":DialStatus.phase(d.phase)+" · "+(Math.max(0,SystemClock.elapsedRealtime()-d.started)/1000)+" s";}
    private boolean finishAttempt(DialAttempt a){
        if(a==null||!dialing.remove(a.code,a))return false;
        ScheduledFuture<?> future=a.deadline;if(future!=null)future.cancel(false);return true;
    }
    void cancelDial(String code){DialAttempt a=dialing.get(code);if(finishAttempt(a))closeSocket(a.socket);}
    private void failure(DialAttempt a,long g,long epoch,String reason){
        if(finishAttempt(a)){closeSocket(a.socket);main.post(()->{if(valid(g,epoch)&&!dialing.containsKey(a.code))ui.failed(a.code,reason);});}
    }
    private volatile long generation;private volatile long peerEpoch;private volatile boolean running,available;private volatile String onion="",name="";private volatile int socks;
    private volatile ServerSocket listener;private volatile TorDaemon daemon;
    TorTransport(Context c,Vault v,SignalCrypto id,Listener listener){context=c;vault=v;identity=id;ui=listener;}
    void profile(String n){name=Alias.name(n);}
    boolean ready(){return available&&running;}
    String address(){return ready()?onion:"";}
    void start(){
        if(running||name.isEmpty())return;running=true;available=false;final long g=++generation;
        try{
            ServerSocket server=new ServerSocket();server.bind(new InetSocketAddress(SocksOnion.LOOPBACK,0),12);listener=server;
            Thread acceptor=new Thread(()->acceptLoop(g,server),"DC6-Onion-accept");acceptor.setDaemon(true);acceptor.start();
            TorDaemon d=new TorDaemon(context,vault,new TorDaemon.Events(){
                public void status(String s){publish(g,false,"",s);}
                public void ready(String id,int port){if(running&&generation==g){onion=id;socks=port;available=true;publish(g,true,id,"Tor connesso · indirizzo Onion disponibile");}}
                public void unavailable(String s){if(generation==g){available=false;socks=0;closePeers();publish(g,false,"",s);}}
                public void publication(boolean published){main.post(()->{if(running&&generation==g)ui.publication(published);});}
            });daemon=d;daemonWorker.execute(()->d.run(server.getLocalPort()));
        }catch(Exception e){stop();ui.state(false,"","Avvio Tor non riuscito · comunicazioni bloccate");}
    }
    private void publish(long g,boolean ready,String addr,String message){main.post(()->{if(generation==g&&running)ui.state(ready,addr,message);});}
    private void acceptLoop(long g,ServerSocket server){
        while(running&&generation==g&&!server.isClosed())try{
            Socket socket=server.accept();if(!ready()||!socket.getInetAddress().isLoopbackAddress()||sockets.size()>=8){socket.close();continue;}socket.setSoTimeout(DialStatus.AUTH_TIMEOUT);socket.setTcpNoDelay(true);sockets.add(socket);
            final long epoch=peerEpoch;try{workers.execute(()->serve(g,epoch,socket,null,null));}catch(RejectedExecutionException e){closeSocket(socket);}
        }catch(IOException e){if(server.isClosed())return;}
    }
    boolean connect(TorInvite target){
        if(!canDial()||target==null||target.pub.equals(identity.hex)||target.onion.equals(onion))return false;
        DialAttempt attempt=new DialAttempt(target.code);if(dialing.putIfAbsent(target.code,attempt)!=null){closeSocket(attempt.socket);return false;}
        final long g=generation,epoch=peerEpoch;final int proxy=socks;
        sockets.add(attempt.socket);
        try{
            attempt.deadline=deadlines.schedule(()->failure(attempt,g,epoch,"Tentativo Onion scaduto; riprovo."),DialStatus.DEADLINE,TimeUnit.MILLISECONDS);
            workers.execute(()->{
                boolean established=false;
                try{
                    if(!valid(g,epoch)||dialing.get(attempt.code)!=attempt)return;
                    SocksOnion.connect(attempt.socket,proxy,target.onion,DialStatus.SOCKS_TIMEOUT);
                    attempt.phase=DialStatus.Phase.AUTH;attempt.socket.setSoTimeout(DialStatus.AUTH_TIMEOUT);
                    if(!valid(g,epoch)||dialing.get(attempt.code)!=attempt)return;
                    established=true;serve(g,epoch,attempt.socket,target,attempt);
                }catch(Exception e){failure(attempt,g,epoch,DialStatus.failure(attempt.phase,e));}
                finally{if(!established){finishAttempt(attempt);closeSocket(attempt.socket);}}
            });return true;
        }catch(RejectedExecutionException e){finishAttempt(attempt);closeSocket(attempt.socket);return false;}
    }
    private boolean valid(long g,long e){return running&&available&&generation==g&&peerEpoch==e;}
    private void serve(long g,long epoch,Socket socket,TorInvite to,DialAttempt attempt){
        Link link=null;boolean announced=false;
        try{
            if(!valid(g,epoch))return;
            DataInputStream in=new DataInputStream(new BufferedInputStream(socket.getInputStream()));DataOutputStream out=new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
            String myOnion=onion,myName=name;
            TorHandshake.Result result=to==null?TorHandshake.server(in,out,identity,myOnion,myName,peer->admit(g,epoch,peer)):TorHandshake.client(in,out,identity,myOnion,myName,to);
            if(!valid(g,epoch)||attempt!=null&&!finishAttempt(attempt)){result.cipher.close();return;}
            socket.setSoTimeout(95000);link=new Link(socket,in,out,result,to!=null,g,epoch);links.add(link);
            Link readyLink=link;main.post(()->{if(valid(g,epoch)&&!readyLink.closed.get())ui.connected(readyLink);else readyLink.close();});
            announced=true;link.writer.start();
            // The read worker is the only reader; UI queue is bounded, no silent dropped encrypted records.
            while(valid(g,epoch)&&!link.closed.get()){
                String frame=TorHandshake.encrypted(in,result.cipher);
                if(frame.equals("P")){if(!link.send("G"))throw new IOException();continue;}if(frame.equals("G"))continue;
                if((ActivityWire.control(frame)&&!result.peer.activityV28)||(ReactionWire.control(frame)&&!result.peer.reactionV16)||((GroupWire.needsV15(frame)||IntroWire.control(frame))&&!result.peer.groupV15)||(GroupWire.isControl(frame)&&!result.peer.groupV14)||(frame.startsWith("F O ")&&!result.peer.groupV14&&!FileWire.parse(frame).group.isEmpty())||(DeleteWire.isControl(frame)&&!result.peer.deleteV13)||(StatusWire.isControl(frame)&&!result.peer.statusV11)||frame.startsWith("I ")||frame.equals("X"))throw new IOException("Control frame after handshake");
                // Pause the socket reader when the owner thread is busy instead of losing
                // authenticated frames and restarting a large encrypted attachment.
                while(!link.pending.tryAcquire(1,TimeUnit.SECONDS)){if(!valid(g,epoch)||link.closed.get())throw new IOException("Link closed");}
                if(!main.post(()->{try{if(valid(g,epoch)&&!readyLink.closed.get())ui.frame(readyLink,frame);}finally{readyLink.pending.release();}})){link.pending.release();throw new IOException("Owner unavailable");}
            }
        }catch(Exception e){if(!announced&&attempt!=null)failure(attempt,g,epoch,DialStatus.failure(attempt.phase,e));}
        finally{if(attempt!=null)finishAttempt(attempt);if(link!=null){link.close();links.remove(link);Link ended=link;main.post(()->ui.disconnected(ended));}else closeSocket(socket);}
    }
    private boolean admit(long g,long epoch,TorHandshake.Peer peer)throws Exception{
        if(!valid(g,epoch))return false;CompletableFuture<Boolean> answer=new CompletableFuture<>();
        main.post(()->{if(!valid(g,epoch)){answer.complete(false);return;}ui.approve(peer,value->answer.complete(value));});
        try{return answer.get(50,TimeUnit.SECONDS)&&valid(g,epoch);}catch(Exception e){answer.complete(false);return false;}
    }
    final class Link {
        final TorHandshake.Peer peer;final boolean outbound;
        private final Socket socket;private final TorCipher cipher;
        private final ArrayBlockingQueue<String> queue=new ArrayBlockingQueue<>(96);
        private final ActivityWire.Queue activity=new ActivityWire.Queue();
        private final AtomicBoolean closed=new AtomicBoolean();private final Semaphore pending=new Semaphore(48);private final Thread writer;
        Link(Socket socket,DataInputStream in,DataOutputStream out,TorHandshake.Result result,boolean outbound,long g,long epoch){
            this.socket=socket;cipher=result.cipher;peer=result.peer;this.outbound=outbound;
            writer=new Thread(()->{try{while(!closed.get()&&valid(g,epoch)){String frame=activity.poll(android.os.SystemClock.elapsedRealtime());if(frame==null)frame=queue.poll(2,TimeUnit.SECONDS);if(frame!=null&&!frame.isEmpty())TorHandshake.encrypted(out,cipher,frame);}}catch(Exception ignored){}finally{close();}},"DC6-Onion-write");writer.setDaemon(true);
        }
        boolean alive(){return !closed.get();}
        void discardMessage(String id){queue.removeIf(f->f.startsWith("M "+id+" ")||f.startsWith("F O "+id+" ")||f.startsWith("F D "+id+" ")||f.equals("F E "+id)||f.equals("R "+id));}
        void discardGroupMessage(String gid,String id){queue.removeIf(f->f.startsWith("U T "+gid+" "+id+" ")||f.equals("U R "+gid+" "+id)||f.startsWith("F O "+id+" ")||f.startsWith("F D "+id+" ")||f.equals("F E "+id));}
        void discardDeletion(String id){queue.removeIf(f->f.equals(DeleteWire.request(id)));}
        void discardGroupDeletion(String gid,String id){queue.removeIf(f->f.equals(GroupWire.command("D",gid,id)));}
        void discardGroup(String gid){activity.discard(gid);queue.removeIf(f->f.startsWith("U T "+gid+" ")||f.startsWith("U R "+gid+" ")||f.startsWith("U D "+gid+" "));}
        void discardQueuedStatus(){queue.removeIf(f->f.startsWith("S "));}
        void discardQueuedReceipts(){queue.removeIf(f->f.startsWith("R ")||f.startsWith("U R "));}
        private void wakeActivity(){if(queue.isEmpty())queue.offer("");}
        void activityPermission(boolean enabled){if(!closed.get()&&peer.activityV28){activity.permission(enabled);wakeActivity();}}
        void clearActivity(){activity.clear();}
        boolean activityPulse(String scope,int kind,long now){if(closed.get()||!ready()||!peer.activityV28)return false;activity.put(scope,kind,now);wakeActivity();return true;}
        boolean send(String data){if(ActivityWire.control(data)||closed.get()||!ready()||(ReactionWire.control(data)&&!peer.reactionV16)||((GroupWire.needsV15(data)||IntroWire.control(data))&&!peer.groupV15)||(GroupWire.isControl(data)&&!peer.groupV14)||(DeleteWire.isControl(data)&&!peer.deleteV13)||(StatusWire.isControl(data)&&!peer.statusV11))return false;try{TorCipher.validateFrame(data);if(data.startsWith("F O ")&&!peer.groupV14&&!FileWire.parse(data).group.isEmpty())return false;return queue.offer(data);}catch(Exception e){return false;}}
        void close(){if(closed.compareAndSet(false,true)){queue.clear();activity.clear();closeSocket(socket);cipher.close();writer.interrupt();}}
    }
    byte[][] protectionFeeds(java.util.function.BooleanSupplier enabled)throws Exception{TorDaemon d=daemon;if(!ready()||d==null)throw new IOException("Tor not ready");return d.protectionFeeds(enabled);}
    void closePeers(){peerEpoch++;synchronized(links){for(Link l:links)l.close();links.clear();}synchronized(sockets){for(Socket s:new ArrayList<>(sockets))closeSocket(s);}for(DialAttempt a:new ArrayList<>(dialing.values())){if(finishAttempt(a))closeSocket(a.socket);}}
    private void closeSocket(Socket s){sockets.remove(s);try{s.close();}catch(Exception ignored){}}
    void stop(){running=false;available=false;generation++;socks=0;onion="";closePeers();ServerSocket s=listener;listener=null;if(s!=null)try{s.close();}catch(Exception ignored){}TorDaemon d=daemon;daemon=null;if(d!=null)d.stop();}
    void destroy(){stop();workers.shutdownNow();daemonWorker.shutdownNow();deadlines.shutdownNow();}
}
