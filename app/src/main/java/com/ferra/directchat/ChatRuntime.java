package com.ferra.directchat;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.os.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** One app-scoped state owner. All mutable chat/session state is serialized on the main looper.
 * The service, not an Activity, owns the Tor listener and transfer queues. */
final class ChatRuntime implements MediaActions.Host {
    interface Observer {
        void state();
        void changed(ChatStore.Contact contact,boolean avatar);
        void progress(String id,long done,long total);
        void requests();
        void error(String message);
        void removed(String id,String blob);
    }
    private static ChatRuntime instance;
    static ChatRuntime get(Context c)throws Exception {
        if(instance==null)instance=new ChatRuntime(c.getApplicationContext());
        return instance;
    }
    final Context context;final MalwareProtection protection;final Vault vault;final SignalCrypto me;final ChatStore store;final BlobStore blobs;final QuarantineStore quarantine;
    final Map<String,Long> transferProgress=new HashMap<>(),importProgress=new HashMap<>();
    public void importProgress(String target,long bytes,boolean finished){if(finished)importProgress.remove(target);else importProgress.put(target,bytes);changedState();}
    private final java.util.concurrent.ExecutorService upgrades=java.util.concurrent.Executors.newSingleThreadExecutor();
    private final Set<String> upgradeSkipped=new HashSet<>();
    private String upgrading="";private long upgradedBytes;
    private void prepareQueuedLegacyMedia(){
        if(!upgrading.isEmpty())return;
        for(ChatStore.Contact c:store.contacts)for(ChatStore.Message m:c.messages){
            if(!m.out||!m.attachment()||m.delivered||m.declined||m.revocation!=DeleteWire.NONE||upgradeSkipped.contains(m.id))continue;
            try{boolean active=false;for(Session x:sessions.values())if(m.id.equals(x.transfers.outgoingId())){active=true;break;}if(!active&&blobs.legacy(m.meta())){prepareMedia(c,m);return;}}catch(Exception ignored){}
        }
    }
    private boolean prepareMedia(ChatStore.Contact c,ChatStore.Message m){
        // No migration is required for new attachments. For old unsent blobs,
        // convert in the background without changing the existing chat entry.
        if(upgradeSkipped.contains(m.id))return true;
        BlobStore.Meta old;try{old=m.meta();if(!blobs.legacy(old))return true;}catch(Exception invalid){return true;}
        if(!upgrading.isEmpty())return false;
        upgrading=m.id;upgradedBytes=0;
        upgrades.execute(()->{
            BlobStore.Meta converted=null;
            try{final long[] last={0};converted=blobs.modernize(old,done->{long now=SystemClock.elapsedRealtime();if(now-last[0]>=250){last[0]=now;timer.post(()->{if(upgrading.equals(m.id)){upgradedBytes=done;changedState();}});}});}catch(Exception|OutOfMemoryError ignored){}
            BlobStore.Meta result=converted;
            timer.post(()->{
                upgrading="";upgradedBytes=0;
                if(result!=null){
                    if(exists(c,m)&&m.blob.equals(old.blob)&&!m.delivered&&m.revocation==DeleteWire.NONE){
                        m.blob=result.blob;
                        if(persist())deleteBlobIfUnused(old.blob);else{m.blob=old.blob;blobs.delete(result.blob);upgradeSkipped.add(m.id);}
                    }else blobs.delete(result.blob);
                }else upgradeSkipped.add(m.id); // quota/legacy error: retain old and let normal send report any failure
                if(upgradeSkipped.size()>2000)upgradeSkipped.clear();
                changed(c,false);kick();
            });
        });return false;
    }
    private final Handler timer=new Handler(Looper.getMainLooper());
    private final ChatNotifications notices;
    private final TorTransport transport;
    private final Map<String,Session> sessions=new HashMap<>();private final Set<String> groupUnsupported=new HashSet<>(),group15Unsupported=new HashSet<>(),reactionUnsupported=new HashSet<>();
    private final Map<String,Long> attempts=new HashMap<>(),wanted=new HashMap<>();
    private final Map<String,String> failures=new HashMap<>();
    private final Map<String,Integer> failureCounts=new HashMap<>();
    boolean onionPublished;
    boolean networkAvailable=true,backgroundPull,autoStart;
    private final BackgroundDelivery delivery=new BackgroundDelivery();
    private boolean cancelingQueue;
    private final LinkedHashMap<String,Request> requests=new LinkedHashMap<>();
    private IntroBook intros;
    private final LinkedHashMap<String,Long> rejected=new LinkedHashMap<>();
    private static final long REQUEST_TTL=24*60*60*1000L;
    private static final int MAX_SESSIONS=4,MAX_REQUESTS=16;
    private Observer observer;private ChatService service;private String visible="";private final Set<String> watched=new LinkedHashSet<>();
    boolean running,consent,profileConfirmed,shareAvatar,torReady,readReceipts,shareOnline,notificationPreview,shareActivity,transferAlerts,updateCheck;
    int autoBackupInterval; // 0=off, 1=daily, 2=weekly, 3=monthly
    private String typingScope="",recordScope="";private long typedAt=-1;
    String profileName="",onion="",inviteCap="",status="Tor sospeso";
    BlobStore.Meta ownAvatar;
    int wallpaperLight=-1,wallpaperDark=-1,wallpaperStyleLight,wallpaperStyleDark;
    String wallpaperImageLight="",wallpaperImageDark="";
    int bubbleLight=-1,bubbleDark=-1;
    String notificationSoundUri="";
    CallManager callManager;
    private Session callSession;
    void setCallSession(String code){callSession=sessions.get(code);}
    void sendCallSignal(String contactCode,String data){
        Session s=callSession!=null&&callSession.contact.code.equals(contactCode)?callSession:sessions.get(contactCode);
        if(s==null||!valid(s))return;
        if(SignalCrypto.bytes(data).length<=4096){
            s.link.send("M "+java.util.UUID.randomUUID().toString()+" "+data);
        }else{
            int chunkSize=3900;
            int total=(data.length()+chunkSize-1)/chunkSize;
            for(int i=0;i<total;i++){
                String chunk=data.substring(i*chunkSize,Math.min((i+1)*chunkSize,data.length()));
                String frame="CSIG:PART:"+(i+1)+":"+total+":"+chunk;
                s.link.send("M "+java.util.UUID.randomUUID().toString()+" "+frame);
                try{Thread.sleep(50);}catch(Exception ignored){}
            }
        }
    }
    private final java.util.HashMap<String,String[]> partBuffers=new java.util.HashMap<>();
    int missedCalls;
    CallActivity activeCallActivity;
    void launchCallScreen(String contactCode,boolean video,boolean incoming){
        android.content.Intent i=new android.content.Intent(context,CallActivity.class);
        i.putExtra(CallActivity.EXTRA_CONTACT,contactCode);
        i.putExtra(CallActivity.EXTRA_VIDEO,video);
        i.putExtra(CallActivity.EXTRA_INCOMING,incoming);
        i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(i);
    }
    void initCallManager(){
        if(callManager!=null)return;
        callManager=new CallManager(context,new CallManager.Callback(){
            public void onCallState(int state){
                changedState();
                if(state==CallManager.RINGING_IN){
                    String code=callManager.contactCode;boolean vid=callManager.videoEnabled;
                    String name="Contatto";
                    if(callSession!=null)name=callSession.contact.name;
                    else{ChatStore.Contact c=store.find(code);if(c!=null)name=c.name;}
                    CallActivity.showCallNotification(context,name,code,vid);
                    launchCallScreen(code,vid,true);
                }else if(state==CallManager.ACTIVE||state==CallManager.ENDED){
                    CallActivity.cancelCallNotification(context);
                    if(activeCallActivity!=null)activeCallActivity.updateUI();
                }
                if(state==CallManager.IDLE){callSession=null;callManager=null;}
                if(activeCallActivity!=null)activeCallActivity.updateUI();
            }
            public void onRemoteStream(org.webrtc.MediaStream stream){changedState();if(activeCallActivity!=null)activeCallActivity.onRemoteStream(stream);}
            public void onSignal(String data){sendCallSignal(callManager.contactCode,data);}
            public void onCallEnded(String contactCode,boolean video,int endReason,long durationMs){
                if(contactCode.isEmpty())return;
                ChatStore.Contact c=callSession!=null&&callSession.contact.code.equals(contactCode)?callSession.contact:store.find(contactCode);if(c==null)return;
                boolean outgoing=endReason!=CallManager.END_MISSED;
                String label;
                if(endReason==CallManager.END_MISSED){label="Chiamata persa";missedCalls++;}
                else if(endReason==CallManager.END_BUSY)label="Chiamata · Occupato";
                else if(endReason==CallManager.END_DECLINED)label="Chiamata rifiutata";
                else if(endReason==CallManager.END_FAILED)label="Chiamata non riuscita";
                else if(durationMs>0){long secs=durationMs/1000;label="Chiamata · "+String.format(java.util.Locale.US,"%02d:%02d",secs/60,secs%60);}
                else label="Chiamata annullata";
                String callMsgId=UUID.randomUUID().toString();
                String text="CALL:"+(video?"V":"A")+":"+(outgoing?"O":"I")+":"+endReason+":"+durationMs+":"+label;
                ChatStore.Message msg=new ChatStore.Message(callMsgId,text,outgoing,true,System.currentTimeMillis());
                msg.kind="TEXT";
                if(c.messages.size()<2000){c.messages.add(msg);persist();changed(c,false);}
                Session s=sessions.get(contactCode);
                if(s!=null&&valid(s))s.link.send("M "+callMsgId+" "+text);
            }
        });
    }
    private long restartAt;
    static final class Request {
        final String code,onion,name,cap;final long time;
        Request(String code,String onion,String name,String cap,long time){this.code=code;this.onion=onion;this.name=name;this.cap=cap;this.time=time;}
    }
    private ChatRuntime(Context c)throws Exception{
        context=c;protection=new MalwareProtection(c);vault=new Vault(c);byte[] secret=vault.get("signaling_key");
        if(secret==null){secret=SignalCrypto.generate();vault.put("signaling_key",secret);}
        me=new SignalCrypto(secret);store=new ChatStore(vault);
        blobs=new BlobStore(LocalBackup.mediaDirectory(c,vault),vault.key,vault.mediaKey());quarantine=new QuarantineStore(vault,blobs);
        byte[] av=vault.get("own_avatar");if(av!=null)try{String[] a=new String(av,StandardCharsets.UTF_8).split(":");ownAvatar=new BlobStore.Meta(a[0],Long.parseLong(a[1]),a[2]);}catch(Exception ignored){}
        byte[] pn=vault.get("profile_name");if(pn!=null)profileName=new String(pn,StandardCharsets.UTF_8);
        profileConfirmed=flag("tor6_profile_confirmed",false);consent=flag("tor6_enabled",true);shareAvatar=flag("tor6_share_avatar",false);readReceipts=flag("tor11_read_receipts",true);shareOnline=flag("tor11_online",true);notificationPreview=flag("notification_preview",false);backgroundPull=flag("tor26_background_pull",true);autoStart=flag("tor30_autostart",true);shareActivity=flag("tor28_activity",false);transferAlerts=flag("tor28_transfer_alerts",true);updateCheck=flag("update_check",true);
        try{byte[] ab=vault.get("auto_backup_interval");autoBackupInterval=ab!=null&&ab.length==1?ab[0]&0xff:0;}catch(Exception ignored){}
        byte[] cap=vault.get("tor6_capability");if(cap==null){cap=SignalCrypto.random(32);vault.put("tor6_capability",cap);}inviteCap=SignalCrypto.hex(cap);Arrays.fill(cap,(byte)0);
        pruneMedia();LocalBackup.cleanOld(c,blobs.root);notices=new ChatNotifications(c);loadRequests();intros=IntroBook.decode(vault.get("veylo15_introductions"));expireIntros();restoreGroupRoutes();
        byte[] wl=vault.get("wallpaper_light");if(wl!=null&&wl.length==4)wallpaperLight=((wl[0]&0xff)<<24)|((wl[1]&0xff)<<16)|((wl[2]&0xff)<<8)|(wl[3]&0xff);
        byte[] wd=vault.get("wallpaper_dark");if(wd!=null&&wd.length==4)wallpaperDark=((wd[0]&0xff)<<24)|((wd[1]&0xff)<<16)|((wd[2]&0xff)<<8)|(wd[3]&0xff);
        byte[] wsl=vault.get("wallpaper_style_light");wallpaperStyleLight=wsl!=null&&wsl.length==1?wsl[0]&0xff:0;
        byte[] wsd=vault.get("wallpaper_style_dark");wallpaperStyleDark=wsd!=null&&wsd.length==1?wsd[0]&0xff:0;
        byte[] wil=vault.get("wallpaper_image_light");if(wil!=null)wallpaperImageLight=new String(wil,StandardCharsets.UTF_8);
        byte[] wid=vault.get("wallpaper_image_dark");if(wid!=null)wallpaperImageDark=new String(wid,StandardCharsets.UTF_8);
        byte[] bl=vault.get("bubble_light");if(bl!=null&&bl.length==4)bubbleLight=((bl[0]&0xff)<<24)|((bl[1]&0xff)<<16)|((bl[2]&0xff)<<8)|(bl[3]&0xff);
        byte[] bd=vault.get("bubble_dark");if(bd!=null&&bd.length==4)bubbleDark=((bd[0]&0xff)<<24)|((bd[1]&0xff)<<16)|((bd[2]&0xff)<<8)|(bd[3]&0xff);
        byte[] ns=vault.get("notification_sound");if(ns!=null)notificationSoundUri=new String(ns,StandardCharsets.UTF_8);
        // No long-term document grants are part of the chat database. Clean up grants left after a process kill.
        for(android.content.UriPermission grant:c.getContentResolver().getPersistedUriPermissions())try{if(grant.isReadPermission())c.getContentResolver().releasePersistableUriPermission(grant.getUri(),android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}

        transport=new TorTransport(c,vault,me,new TorTransport.Listener(){
            public void state(boolean available,String address,String info){
                if(!running)return;boolean wasReady=torReady;torReady=available;onion=address;status=info;
                if(!available){onionPublished=false;dropAll();if(info.startsWith("Tor arrestato")||info.startsWith("Tor non disponibile")||info.startsWith("Avvio Tor non riuscito"))restartAt=SystemClock.elapsedRealtime()+30000;}
                else{restartAt=0;attempts.clear();failures.clear();failureCounts.clear();if(!wasReady)tryAutoBackup();}
                changedState();
            }
            public void approve(TorHandshake.Peer peer,TorTransport.Decision decision){approvePeer(peer,decision);}
            public void connected(TorTransport.Link candidate){connectedPeer(candidate);}
            public void frame(TorTransport.Link from,String data){Session s=sessions.get(from.peer.code);if(s!=null&&s.link==from&&valid(s))s.frame(data);}
            public void disconnected(TorTransport.Link from){Session s=sessions.get(from.peer.code);if(s!=null&&s.link==from){close(s);changedState();}}
            public void failed(String code,String reason){
                if(!running||!torReady||store.find(code)==null||ChatRuntime.this.connected(store.find(code)))return;
                failures.put(code,reason);failureCounts.put(code,Math.min(16,failureCounts.getOrDefault(code,0)+1));
                attempts.put(code,SystemClock.elapsedRealtime());changedState();
            }
            public void publication(boolean published){if(running){onionPublished=published;changedState();}}
        });
        try{byte[] last=vault.get(LocalBackup.LAST);if(last!=null)lastBackup=Long.parseLong(new String(last,StandardCharsets.UTF_8));}catch(Exception ignored){}
        if(profileConfirmed&&!profileName.isEmpty())transport.profile(profileName);
    }
    boolean backupBusy,backupRestart;
    int backupPercent,externalImports;
    String backupStatus="";
    long lastBackup;
    void backupProgress(int percent,String stage){
        timer.post(()->{if(backupBusy){backupPercent=percent;backupStatus=stage;changedState();}});
    }
    boolean startBackup(android.net.Uri uri,boolean restore){
        if(backupBusy||externalImports>0||MediaActions.importsPending()||!upgrading.isEmpty()){error("Attendi il completamento della preparazione degli allegati.");return false;}
        if(!LocalBackup.isLocalDocument(context,uri)||(!restore&&!profileConfirmed))return false;
        backupBusy=true;backupPercent=0;backupStatus=restore?"Verifica del backup…":"Preparazione del backup…";
        boolean wasRunning=running;deactivate();changedState();
        final java.util.Map<String,byte[]> saved;
        try{saved=restore?null:LocalBackup.snapshotFields(this);}catch(Exception|OutOfMemoryError ex){backupBusy=false;backupStatus="Preparazione non riuscita";if(wasRunning&&service!=null)activate(service);changedState();return false;}
        new Thread(()->{
            LocalBackup.Restored restored=null;String failure=null;
            try{
                javax.crypto.SecretKey key=vault.backupKey();
                if(restore){
                    try(java.io.InputStream in=context.getContentResolver().openInputStream(uri)){
                        if(in==null)throw new java.io.IOException();
                        restored=LocalBackup.read(in,key,me.hex,this,this::backupProgress);
                    }
                }else{
                    LocalBackup.Snapshot snapshot=LocalBackup.validated(vault,blobs,saved);
                    try(java.io.OutputStream out=context.getContentResolver().openOutputStream(uri,"wt")){
                        if(out==null)throw new java.io.IOException();
                        LocalBackup.write(out,key,me.hex,snapshot,blobs,this::backupProgress);
                    }
                }
            }catch(Exception|OutOfMemoryError ex){
                failure=restore?"Ripristino non riuscito: file non valido, diverso utente/installazione o spazio insufficiente. I dati attuali sono intatti.":"Backup non riuscito. Controlla lo spazio e il file selezionato. Il file incompleto non è utilizzabile.";
            }
            LocalBackup.Restored result=restored;String message=failure;
            timer.post(()->{
                if(result!=null&&message==null){
                    try{vault.putAll(result.values);}
                    catch(Exception ex){
                        // commit() failure can leave a changed in-memory preferences map.
                        // Do not delete the staged directory or resume an old state.
                        // At next launch the persisted pointer chooses the valid generation.
                        backupStatus="Salvataggio non confermato. Riapri YapOn per verificare l'archivio.";
                        try{ChatService.halt(context);changedState();android.widget.Toast.makeText(context,backupStatus,android.widget.Toast.LENGTH_LONG).show();}catch(Exception ignored){}
                        timer.postDelayed(()->android.os.Process.killProcess(android.os.Process.myPid()),500);return;
                    }
                    backupRestart=true;backupStatus="Ripristino completato. Riapri YapOn.";backupPercent=100;
                    try{ChatService.halt(context);notices.clearAlerts();changedState();android.widget.Toast.makeText(context,backupStatus,android.widget.Toast.LENGTH_LONG).show();}catch(Exception ignored){}
                    timer.postDelayed(()->android.os.Process.killProcess(android.os.Process.myPid()),500);return;
                }else if(message!=null)backupStatus=message;
                else{
                    lastBackup=System.currentTimeMillis();try{vault.put(LocalBackup.LAST,SignalCrypto.bytes(Long.toString(lastBackup)));}catch(Exception ignored){}
                    backupPercent=100;backupStatus="Backup completato";
                }
                backupBusy=false;if(wasRunning&&consent){if(service!=null)activate(service);else ChatService.ensure(context);}changedState();
            });
        },"yapon-local-backup").start();return true;
    }
    void setAutoBackupInterval(int interval)throws Exception{autoBackupInterval=Math.max(0,Math.min(3,interval));vault.put("auto_backup_interval",new byte[]{(byte)autoBackupInterval});}
    boolean startFileRestore(File file){
        if(backupBusy||externalImports>0||MediaActions.importsPending()||!upgrading.isEmpty())return false;
        backupBusy=true;backupPercent=0;backupStatus="Verifica del backup…";
        boolean wasRunning=running;deactivate();changedState();
        new Thread(()->{
            LocalBackup.Restored restored=null;String failure=null;
            try{
                javax.crypto.SecretKey key=vault.backupKey();
                try(java.io.FileInputStream in=new java.io.FileInputStream(file)){restored=LocalBackup.read(in,key,me.hex,this,this::backupProgress);}
            }catch(Exception|OutOfMemoryError ex){failure="Ripristino non riuscito: file non valido, diverso utente/installazione o spazio insufficiente.";}
            LocalBackup.Restored result=restored;String message=failure;
            timer.post(()->{
                if(result!=null&&message==null){
                    try{vault.putAll(result.values);}catch(Exception ex){
                        backupStatus="Salvataggio non confermato. Riapri YapOn.";
                        try{ChatService.halt(context);changedState();}catch(Exception ignored){}
                        timer.postDelayed(()->android.os.Process.killProcess(android.os.Process.myPid()),500);return;
                    }
                    backupRestart=true;backupStatus="Ripristino completato. Riapri YapOn.";backupPercent=100;
                    try{ChatService.halt(context);notices.clearAlerts();changedState();}catch(Exception ignored){}
                    timer.postDelayed(()->android.os.Process.killProcess(android.os.Process.myPid()),500);return;
                }else if(message!=null)backupStatus=message;
                backupBusy=false;if(wasRunning&&consent){if(service!=null)activate(service);else ChatService.ensure(context);}changedState();
            });
        },"yapon-file-restore").start();return true;
    }
    static File autoBackupDir(Context c){File dir=new File(c.getExternalFilesDir(null),"YapOnProfile");if(!dir.exists())dir.mkdirs();return dir;}
    static File autoBackupFile(Context c){return new File(autoBackupDir(c),"YapOn-profile.yapbackup");}
    void tryAutoBackup(){
        if(backupBusy||!profileConfirmed||profileName.isEmpty())return;
        if(autoBackupInterval==0){if(lastBackup>0)return;} // first connection: always backup once
        else{long interval=autoBackupInterval==1?86400000L:autoBackupInterval==2?604800000L:2592000000L;if(lastBackup>0&&System.currentTimeMillis()-lastBackup<interval)return;}
        new Thread(()->{
            try{
                Map<String,byte[]> saved=LocalBackup.snapshotFields(this);
                LocalBackup.Snapshot snapshot=LocalBackup.validated(vault,blobs,saved);
                File file=autoBackupFile(context);File tmp=new File(file.getParent(),file.getName()+".tmp");
                javax.crypto.SecretKey key=vault.backupKey();
                try(java.io.FileOutputStream out=new java.io.FileOutputStream(tmp)){LocalBackup.write(out,key,me.hex,snapshot,blobs,(p,s)->{});}
                if(!tmp.renameTo(file))throw new java.io.IOException("Rename failed");
                timer.post(()->{lastBackup=System.currentTimeMillis();try{vault.put(LocalBackup.LAST,SignalCrypto.bytes(Long.toString(lastBackup)));}catch(Exception ignored){}changedState();});
            }catch(Exception|OutOfMemoryError ignored){}
        },"yapon-auto-backup").start();
    }
    private boolean flag(String key,boolean fallback)throws Exception{byte[] b=vault.get(key);return b==null||b.length!=1?fallback:b[0]!=0;}
    void attach(Observer o){observer=o;publishPrivacy();}
    void detach(Observer o){if(observer==o){observer=null;visible="";watched.clear();clearLocalActivity();publishPrivacy();}}
    void visible(ChatStore.Contact c){String next=c==null?"":c.code;if(!next.equals(visible)){visible=next;clearLocalActivity();}watched.clear();if(c!=null)want(c);}
    void watchContacts(Collection<String> codes){watched.clear();if(observer!=null&&shareOnline)for(String code:codes){if(watched.size()>=12)break;watched.add(code);}}
    boolean reading(ChatStore.Contact c){return observer!=null&&c.code.equals(visible);}
    boolean canQueueReceipt(ChatStore.Contact c){Session s=sessions.get(c.code);return StatusWire.canQueueReceipt(readReceipts,s!=null,s!=null&&s.link.peer.statusV11,s!=null&&s.remoteKnown,s!=null&&s.remoteReceipts);}
    void markViewed(ChatStore.Contact c,Collection<String> ids){
        if(!reading(c)||store.find(c.code)!=c||ids.isEmpty())return;
        ArrayList<ChatStore.Message> marked=new ArrayList<>();int old=c.unread;
        boolean queue=canQueueReceipt(c);
        for(ChatStore.Message m:c.messages)if(!m.out&&!m.seen&&ids.contains(m.id)){m.seen=true;m.receiptPending=c.isGroup()?groupCanQueueReceipt(c,m):queue;marked.add(m);}
        if(marked.isEmpty())return;
        c.unread=0;for(ChatStore.Message m:c.messages)if(!m.out&&!m.seen)c.unread++;
        if(!persist()){for(ChatStore.Message m:marked){m.seen=false;m.receiptPending=false;}c.unread=old;return;}
        if(c.unread==0)notices.clearMessage(c.code);
        if(queue||c.isGroup()){want(c);kick();}
    }
    private boolean groupCanQueueReceipt(ChatStore.Contact g,ChatStore.Message m){Session x=sessions.get(m.author);return g.groupState==GroupWire.ACTIVE&&readReceipts&&(x==null||x.link.peer.groupV14&&(!x.remoteKnown||x.remoteReceipts));}
    void setReadReceipts(boolean enabled)throws Exception{
        if(readReceipts==enabled)return;
        // Never retroactively broadcast old views, even if an earlier preference write failed.
        ArrayList<ChatStore.Message> pending=new ArrayList<>();for(ChatStore.Contact c:store.contacts)for(ChatStore.Message m:c.messages)if(m.receiptPending){pending.add(m);m.receiptPending=false;}
        if(!pending.isEmpty()&&!persist()){for(ChatStore.Message m:pending)m.receiptPending=true;throw new IllegalStateException();}
        vault.put("tor11_read_receipts",new byte[]{(byte)(enabled?1:0)});readReceipts=enabled;
        if(!enabled)for(Session s:sessions.values())s.link.discardQueuedReceipts();
        publishPrivacy();changedState();
    }
    void setShareOnline(boolean enabled)throws Exception{vault.put("tor11_online",new byte[]{(byte)(enabled?1:0)});shareOnline=enabled;if(!enabled)watched.clear();publishPrivacy();changedState();}
    private void publishPrivacy(){for(Session s:new ArrayList<>(sessions.values()))if(valid(s))s.publishState(true);}
    void setShareActivity(boolean enabled)throws Exception{
        if(shareActivity==enabled)return;
        vault.put("tor28_activity",flagByte(enabled));shareActivity=enabled;
        typingScope=recordScope="";typedAt=-1;
        for(Session s:new ArrayList<>(sessions.values())){s.remoteActivity.clear();s.advertisedActivity.clear();s.link.clearActivity();s.publishActivityPermission(true);}
        changedState();
    }
    void setTransferAlerts(boolean enabled)throws Exception{vault.put("tor28_transfer_alerts",flagByte(enabled));transferAlerts=enabled;if(!enabled)notices.clearTransferAlerts();changedState();}
    void setUpdateCheck(boolean enabled)throws Exception{vault.put("update_check",flagByte(enabled));updateCheck=enabled;changedState();}
    void setWallpaper(boolean dark,int color,int style)throws Exception{
        byte[] c=new byte[]{(byte)(color>>24),(byte)(color>>16),(byte)(color>>8),(byte)color};
        vault.put(dark?"wallpaper_dark":"wallpaper_light",c);vault.put(dark?"wallpaper_style_dark":"wallpaper_style_light",new byte[]{(byte)style});
        if(dark){wallpaperDark=color;wallpaperStyleDark=style;}else{wallpaperLight=color;wallpaperStyleLight=style;}changedState();
    }
    void resetWallpaper(boolean dark)throws Exception{
        java.util.Map<String,byte[]> m=new java.util.HashMap<>();m.put(dark?"wallpaper_dark":"wallpaper_light",new byte[0]);m.put(dark?"wallpaper_style_dark":"wallpaper_style_light",new byte[0]);m.put(dark?"wallpaper_image_dark":"wallpaper_image_light",new byte[0]);vault.putAll(m);
        if(dark){wallpaperDark=-1;wallpaperStyleDark=0;wallpaperImageDark="";}else{wallpaperLight=-1;wallpaperStyleLight=0;wallpaperImageLight="";}changedState();
    }
    void setWallpaperImage(boolean dark,String path)throws Exception{
        vault.put(dark?"wallpaper_image_dark":"wallpaper_image_light",SignalCrypto.bytes(path));
        if(dark)wallpaperImageDark=path;else wallpaperImageLight=path;changedState();
    }
    void setBubbleColor(boolean dark,int color)throws Exception{
        byte[] c=new byte[]{(byte)(color>>24),(byte)(color>>16),(byte)(color>>8),(byte)color};
        vault.put(dark?"bubble_dark":"bubble_light",c);
        if(dark)bubbleDark=color;else bubbleLight=color;changedState();
    }
    void resetBubbleColor(boolean dark)throws Exception{
        vault.put(dark?"bubble_dark":"bubble_light",new byte[0]);
        if(dark)bubbleDark=-1;else bubbleLight=-1;changedState();
    }
    File wallpaperDir(){File d=new File(context.getNoBackupFilesDir(),"wallpapers");if(!d.exists())d.mkdirs();return d;}
    void setNotificationSound(String uri)throws Exception{vault.put("notification_sound",SignalCrypto.bytes(uri));notificationSoundUri=uri;notices.updateChannelSound(uri);changedState();}
    void setContactNotificationSound(ChatStore.Contact c,String uri)throws Exception{c.notificationSound=uri;if(!persist())throw new IllegalStateException();changedState();}
    String effectiveSound(ChatStore.Contact c){if(!c.notificationSound.isEmpty()&&!"default".equals(c.notificationSound))return c.notificationSound;return notificationSoundUri;}
    void transferNotice(String code,boolean ok){if(transferAlerts)notices.transfer(code,ok);}
    void typing(ChatStore.Contact c,boolean nonempty){
        if(c==null||!shareActivity||!reading(c)||store.find(c.code)!=c)return;
        typingScope=nonempty?c.code:"";typedAt=nonempty?SystemClock.elapsedRealtime():-1;
        publishActivities();
    }
    public void recordingChanged(String target,boolean recording){
        if(!recording){if(recordScope.equals(target)){recordScope="";publishActivities();}return;}
        ChatStore.Contact c=store.find(target);if(!shareActivity||c==null||!reading(c))return;
        recordScope=target;typingScope="";typedAt=-1;publishActivities();
    }
    private void clearLocalActivity(){typingScope=recordScope="";typedAt=-1;publishActivities();}
    private void publishActivities(){long now=SystemClock.elapsedRealtime();for(Session s:new ArrayList<>(sessions.values()))if(valid(s))s.publishActivity(now);}
    private static String activityText(int kind){return kind==ActivityWire.TYPING?"sta scrivendo…":kind==ActivityWire.RECORDING?"sta registrando un audio…":"sta inviando un allegato…";}
    String contactActivity(ChatStore.Contact c){
        if(!shareActivity||c==null||!torReady||!networkAvailable)return "";
        long now=SystemClock.elapsedRealtime();String scope=c.isGroup()?c.group.id:"-";
        ArrayList<String> names=new ArrayList<>();int kind=0;boolean mixed=false;
        for(Session s:sessions.values()){
            if(!valid(s)||!s.link.alive()||!s.remoteActivityAllowed||!s.allowedActivity(scope)||(!c.isGroup()&&s.contact!=c))continue;
            ActivityWire.Pulse a=s.remoteActivity.get(scope);if(a==null||!a.active(now))continue;
            if(!c.isGroup())return Character.toUpperCase(activityText(a.kind).charAt(0))+activityText(a.kind).substring(1);
            String name=c.group.member(s.contact.code).name;
            if(!names.isEmpty()&&kind!=a.kind)mixed=true;names.add(name);kind=a.kind;
        }
        if(names.size()==1)return names.get(0)+" "+activityText(kind);
        if(names.size()>1)return names.size()+(mixed?" partecipanti attivi…":kind==ActivityWire.TYPING?" stanno scrivendo…":kind==ActivityWire.RECORDING?" stanno registrando audio…":" stanno inviando allegati…");
        return "";
    }
    boolean online(ChatStore.Contact c){Session s=c==null?null:sessions.get(c.code);boolean on=s!=null&&connected(c)&&StatusWire.online(shareOnline,s.remotePresence,s.remoteOpen,s.remoteStatusAt,SystemClock.elapsedRealtime());if(on)c.lastSeen=System.currentTimeMillis();return on;}
    boolean onlineKnown(ChatStore.Contact c){Session s=c==null?null:sessions.get(c.code);return shareOnline&&s!=null&&connected(c)&&s.remotePresence&&s.remoteKnown&&SystemClock.elapsedRealtime()-s.remoteStatusAt<=50000;}
    private boolean hasReceipts(ChatStore.Contact c){if(!readReceipts)return false;for(ChatStore.Message m:c.messages)if(!m.out&&m.receiptPending)return true;return false;}
    private void discardReceipts(ChatStore.Contact c){ArrayList<ChatStore.Message> pending=new ArrayList<>();for(ChatStore.Message m:c.messages)if(m.receiptPending){pending.add(m);m.receiptPending=false;}if(!pending.isEmpty()&&!persist())for(ChatStore.Message m:pending)m.receiptPending=true;}
    void setProfile(String n)throws Exception{n=Alias.name(n);Map<String,byte[]> profile=new HashMap<>();profile.put("profile_name",SignalCrypto.bytes(n));profile.put("tor6_profile_confirmed",new byte[]{1});vault.putAll(profile);profileConfirmed=true;profileName=n;transport.profile(n);}
    /** First setup commits every Vault preference together, with the confirmation flag last in memory.
     * Android permission grants are independent and are never requested by the runtime. */
    void finishFirstSetup(SetupWizard w)throws Exception{
        if(!SetupWizard.required(profileConfirmed,profileName))throw new IllegalStateException("Profilo già configurato");
        w.validate();
        protection.configureForSetup(w.antivirus,w.strict);
        Map<String,byte[]> settings=new HashMap<>();
        settings.put("profile_name",SignalCrypto.bytes(w.name));settings.put("tor6_profile_confirmed",flagByte(true));
        settings.put("tor6_enabled",flagByte(w.tor));settings.put("tor6_share_avatar",flagByte(w.shareAvatar));
        settings.put("tor30_autostart",flagByte(w.autoStart));settings.put("tor28_activity",flagByte(w.activity));settings.put("tor11_read_receipts",flagByte(w.readReceipts));settings.put("tor11_online",flagByte(w.online));
        settings.put("notification_preview",flagByte(w.notificationPreview));settings.put("private_screen",flagByte(w.screenPrivate));
        settings.put(SetupWizard.KEY,new byte[0]);vault.putAll(settings);
        profileName=w.name;consent=w.tor;shareAvatar=w.shareAvatar;readReceipts=w.readReceipts;shareOnline=w.online;shareActivity=w.activity;autoStart=w.autoStart;notificationPreview=w.notificationPreview;
        transport.profile(profileName);profileConfirmed=true;changedState();
    }
    private static byte[] flagByte(boolean flag){return new byte[]{(byte)(flag?1:0)};}
    void setAutoStart(boolean enabled)throws Exception{vault.put("tor30_autostart",flagByte(enabled));autoStart=enabled;changedState();}
    void setBackgroundPull(boolean enabled)throws Exception{vault.put("tor26_background_pull",new byte[]{(byte)(enabled?1:0)});backgroundPull=enabled;kick();}
    void networkChanged(boolean available,boolean changed){
        boolean was=networkAvailable;networkAvailable=available;if(!running)return;
        if(!available){if(was){dropAll();transport.closePeers();attempts.clear();failures.clear();failureCounts.clear();delivery.newNetwork();}changedState();return;}
        if(!was||changed){
            delivery.newNetwork();
            if(!was){restart();return;}
            // Keep a working authenticated session on handoff; retry disconnected peers on the new network.
            for(ChatStore.Contact c:store.contacts)if(!c.isGroup()&&!connected(c))resetAttempt(c.code);
            if(!torReady&&sessions.isEmpty())restartAt=SystemClock.elapsedRealtime()+5000;
            kick();
        }else changedState();
    }
    void setEnabled(boolean enabled)throws Exception{vault.put("tor6_enabled",new byte[]{(byte)(enabled?1:0)});consent=enabled;if(!enabled){deactivate();notices.clearAlerts();}}
    void setAvatarShare(boolean enabled)throws Exception{
        vault.put("tor6_share_avatar",new byte[]{(byte)(enabled?1:0)});shareAvatar=enabled;
        if(!enabled){for(Session s:new ArrayList<>(sessions.values()))if(!s.avatarJob.isEmpty())close(s);}
        else{for(ChatStore.Contact c:store.contacts)c.avatarSent="";persist();}
        changedState();
    }
    void rotateInvite()throws Exception{
        byte[] cap=SignalCrypto.random(32);vault.put("tor6_capability",cap);inviteCap=SignalCrypto.hex(cap);Arrays.fill(cap,(byte)0);
        requests.clear();rejected.clear();saveRequests();notices.clearRequests();changedRequests();
    }
    void activate(ChatService owner){
        service=owner;if(backupBusy||running)return;if(!consent||!profileConfirmed||profileName.isEmpty())return;
        running=true;restartAt=0;delivery.newNetwork();status="Avvio rete Tor…";transport.start();timer.removeCallbacks(tick);timer.post(tick);
        if(!requestList().isEmpty())notices.request(requests.size());introAlert();changedState();
    }
    void deactivate(){
        running=false;timer.removeCallbacks(tick);restartAt=0;dropAll();transport.stop();torReady=false;onionPublished=false;onion="";status="Tor sospeso · comunicazioni bloccate";changedState();
    }
    void release(ChatService owner){if(service==owner){service=null;deactivate();}}
    void restart(){if(!backupBusy&&running){delivery.restarted();dropAll();transport.stop();torReady=false;onionPublished=false;onion="";status="Riavvio Tor…";attempts.clear();failures.clear();failureCounts.clear();restartAt=0;transport.start();changedState();}}
    void setProtection(boolean enabled){protection.enabled(enabled);if(enabled&&torReady)protection.forceUpdate(transport,this::changedState);changedState();}
    void updateProtection(){if(!protection.enabled()){error("Attiva prima la protezione.");return;}if(!torReady){error("Attendi la connessione Tor.");return;}protection.forceUpdate(transport,this::changedState);}
    private void protectionBlocked(){protection.blocked();notices.security();if(observer!=null)observer.error("Contenuto bloccato dalla protezione locale.");}
    private String screenText(String text){if(protection.badText(text)){protectionBlocked();return "YapOn · Testo o collegamento bloccato dalla protezione locale.";}return text;}
    boolean persist(){try{store.save();return true;}catch(Exception e){error("Salvataggio locale non riuscito.");return false;}}
    void setEphemeralTimer(ChatStore.Contact c,long ms){c.ephemeralTimer=ms;if(persist())cleanupEphemeral(c);changedState();}
    void cleanupEphemeral(ChatStore.Contact c){
        if(c.ephemeralTimer<=0)return;long now=System.currentTimeMillis();long cutoff=now-c.ephemeralTimer;
        boolean changed=false;Iterator<ChatStore.Message> it=c.messages.iterator();
        while(it.hasNext()){ChatStore.Message m=it.next();if(m.time<cutoff&&m.revocation==DeleteWire.NONE){it.remove();changed=true;}}
        if(changed){c.unread=0;for(ChatStore.Message m:c.messages)if(!m.out&&!m.seen)c.unread++;persist();}
    }
    void cleanupAllEphemeral(){for(ChatStore.Contact c:store.contacts)cleanupEphemeral(c);}
    private void changedState(){if(observer!=null)observer.state();if(service!=null)service.refresh();}
    private void changed(ChatStore.Contact c,boolean avatar){if(observer!=null)observer.changed(c,avatar);if(service!=null)service.refresh();}
    private void changedRequests(){if(observer!=null)observer.requests();if(service!=null)service.refresh();}
    private void incoming(ChatStore.Contact c){if(!reading(c))notifyUnread(c);changed(c,false);}
    private void notifyUnread(ChatStore.Contact c){
        ChatStore.Message latest=null;for(int i=c.messages.size()-1;i>=0;i--){ChatStore.Message m=c.messages.get(i);if(!m.out&&!m.seen&&m.revocation==DeleteWire.NONE){latest=m;break;}}
        if(latest==null||reading(c)){notices.clearMessage(c.code);return;}
        notices.message(c.code,c.unread,latest.id,c.isGroup()?groupPerson(c,latest.author)+" · "+c.name:c.name,latest.preview(),notificationPreview,effectiveSound(c));
    }
    void setNotificationPreview(boolean enabled)throws Exception{
        vault.put("notification_preview",new byte[]{(byte)(enabled?1:0)});notificationPreview=enabled;
        // Remove existing previews immediately when privacy mode changes.
        notices.clearMessageAlerts();for(ChatStore.Contact c:store.contacts)if(c.isGroup()&&c.groupState==GroupWire.PENDING)notices.groupInvite(c.code);else if(c.unread>0&&!reading(c))notifyUnread(c);
    }
    private void updateUnread(ChatStore.Contact c){c.unread=0;for(ChatStore.Message m:c.messages)if(!m.out&&!m.seen&&m.revocation==DeleteWire.NONE)c.unread++;}
    void deleteBlobIfUnused(String blob){
        if(blob==null||blob.isEmpty())return;
        if(ownAvatar!=null&&blob.equals(ownAvatar.blob))return;
        for(ChatStore.Contact c:store.contacts){if(blob.equals(c.avatar))return;for(ChatStore.Message m:c.messages)if(m.attachment()&&blob.equals(m.blob))return;}
        OpenAttachmentProvider.invalidate(blob);blobs.delete(blob);
    }
    private void removed(ChatStore.Message m){
        transferProgress.remove(m.id);if(m.attachment()){ClipboardMediaProvider.invalidate(m.blob);OpenAttachmentProvider.invalidate(m.blob);deleteBlobIfUnused(m.blob);}
        if(observer!=null)observer.removed(m.id,m.blob);
    }
    private static void rememberDeleted(ChatStore.Contact c,String id){c.deletedIds.add(id);while(c.deletedIds.size()>2000)c.deletedIds.remove(c.deletedIds.iterator().next());}
    private List<ChatStore.Contact> groups(){ArrayList<ChatStore.Contact> out=new ArrayList<>();for(ChatStore.Contact c:store.contacts)if(c.isGroup())out.add(c);return out;}
    ChatStore.Contact group(String id){try{ChatStore.Contact g=store.find(GroupWire.code(id));return g!=null&&g.isGroup()?g:null;}catch(Exception e){return null;}}
    private String groupBundle(ChatStore.Contact g){if(g.cachedGroupBundle==null){if(!g.group.extended)g.cachedGroupBundle=GroupWire.bundle(g.groupDecisions);else{Map<String,String> delta=new HashMap<>();for(Map.Entry<String,String> e:g.groupDecisions.entrySet())if(e.getKey().equals(me.code)||GroupWire.decisionState(e.getValue())==GroupWire.DECLINED)delta.put(e.getKey(),e.getValue());g.cachedGroupBundle=GroupWire.bundle(delta);}}return g.cachedGroupBundle;}
    private String groupDigest(ChatStore.Contact g){try{if(g.cachedGroupDigest==null)g.cachedGroupDigest=GroupWire.digest(groupBundle(g));return g.cachedGroupDigest;}catch(Exception e){return "";}}
    private boolean rosterRoute(ChatStore.Contact g,ChatStore.Contact peer){
        GroupWire.Member member=g.group.member(peer.code);return member!=null&&member.onion.equals(peer.onion)&&!peer.code.equals(me.code);
    }
    private boolean canGroupData(ChatStore.Contact g,ChatStore.Contact peer){return g!=null&&rosterRoute(g,peer)&&GroupWire.allowed(g.group,me.code,peer.code,g.groupState,g.memberState(peer.code));}
    private boolean routeNeeded(ChatStore.Contact p){for(ChatStore.Contact g:groups())if(rosterRoute(g,p)&&g.groupState==GroupWire.ACTIVE&&g.memberState(p.code)!=GroupWire.DECLINED)return true;return false;}
    private boolean canGroupSync(ChatStore.Contact g,ChatStore.Contact peer){
        if(!rosterRoute(g,peer)||g.groupState==GroupWire.PENDING)return false;
        // A refusal is delivered to the creator and known participants without granting private chat.
        return g.groupState==GroupWire.ACTIVE||peer.code.equals(g.group.owner)||g.memberState(peer.code)==GroupWire.ACTIVE;
    }
    private ArrayList<ChatStore.Contact> addGroupRoutes(ChatStore.Contact g){
        ArrayList<ChatStore.Contact> added=new ArrayList<>();
        if(g.groupState!=GroupWire.ACTIVE)return added;
        for(GroupWire.Member m:g.group.members.values())if(!m.code.equals(me.code)&&g.memberState(m.code)!=GroupWire.DECLINED){
            ChatStore.Contact peer=store.find(m.code);
            if(peer==null){peer=new ChatStore.Contact(m.code,m.name);peer.onion=m.onion;peer.groupOnly=true;peer.chatVisible=false;store.contacts.add(peer);added.add(peer);}
        }
        return added;
    }
    private void restoreGroupRoutes(){
        ArrayList<ChatStore.Contact> added=new ArrayList<>();for(ChatStore.Contact g:groups())added.addAll(addGroupRoutes(g));
        if(!added.isEmpty()&&!persist())store.contacts.removeAll(added);
    }
    void repairGroupRoutes(){restoreGroupRoutes();kick();}
    ChatStore.Contact createGroup(String name,List<ChatStore.Contact> selected){
        if(!torReady||onion.isEmpty()){error("Attiva Tor prima di creare il gruppo.");return null;}
        if(groups().size()>=GroupWire.MAX_GROUPS||selected.size()<2){error("Seleziona almeno 2 contatti. Massimo 32 gruppi salvati.");return null;}
        try{
            ArrayList<GroupWire.Member> members=new ArrayList<>();members.add(new GroupWire.Member(me.hex,onion,profileName));
            for(ChatStore.Contact c:selected){if(store.find(c.code)!=c||c.groupOnly||c.isGroup()||c.onion.isEmpty())throw new IllegalArgumentException();Session active=sessions.get(c.code);String sharedName=active!=null?active.link.peer.name:c.name;members.add(new GroupWire.Member(SignalCrypto.hex(SignalCrypto.parseCode(c.code)),c.onion,sharedName));}
            GroupWire.Roster roster=GroupWire.make(me,name,members);ChatStore.Contact g=new ChatStore.Contact(GroupWire.code(roster.id),roster.name);g.group=roster;g.groupState=GroupWire.ACTIVE;g.groupDecisions.put(me.code,GroupWire.decision(roster,me,GroupWire.ACTIVE));store.contacts.add(g);
            if(!persist()){store.contacts.remove(g);return null;}
            for(ChatStore.Contact c:selected){groupUnsupported.remove(c.code);if(!connected(c))group15Unsupported.remove(c.code);want(c);}changed(g,false);kick();return g;
        }catch(Exception e){error("Nome o partecipanti del gruppo non validi.");return null;}
    }
    boolean resolveGroup(ChatStore.Contact g,boolean accept){
        if(g==null||!g.isGroup()||store.find(g.code)!=g||g.groupState==GroupWire.DECLINED||accept&&g.groupState!=GroupWire.PENDING)return false;
        int previous=g.groupState;boolean visibleBefore=g.chatVisible;String old=g.groupDecisions.get(me.code);
        ArrayList<ChatStore.Contact> added=new ArrayList<>();
        try{
            if(accept){
                // Do not silently replace an already pinned address from a private chat.
                for(GroupWire.Member m:g.group.members.values())if(!me.code.equals(m.code)){ChatStore.Contact c=store.find(m.code);if(c!=null&&!c.onion.isEmpty()&&!c.onion.equals(m.onion)){error("Un partecipante ha un indirizzo Onion diverso da quello verificato. Chiedi un nuovo gruppo.");return false;}}
            }
            int next=accept?GroupWire.ACTIVE:GroupWire.DECLINED;g.groupDecisions.put(me.code,GroupWire.decision(g.group,me,next));g.invalidateGroupSync();g.groupState=next;g.chatVisible=accept;added=addGroupRoutes(g);
            if(!persist())throw new IllegalStateException();
            for(ChatStore.Contact peer:store.contacts)if(!peer.isGroup()&&rosterRoute(g,peer)){groupUnsupported.remove(peer.code);want(peer);}
            notices.clearMessage(g.code);if(!accept){for(Session session:new ArrayList<>(sessions.values()))session.cancelGroup(g);}
            changed(g,false);kick();return true;
        }catch(Exception e){g.groupState=previous;g.chatVisible=visibleBefore;if(old==null)g.groupDecisions.remove(me.code);else g.groupDecisions.put(me.code,old);g.invalidateGroupSync();store.contacts.removeAll(added);return false;}
    }
    private void groupInvite(Session session,String encoded){
        if(session.contact.groupOnly)return;
        try{
            GroupWire.Roster r=GroupWire.parse(encoded);
            if(r.extended&&!session.link.peer.groupV15||!r.owner.equals(session.contact.code)||!r.contains(me.code)||!r.member(me.code).onion.equals(onion)||!r.member(r.owner).onion.equals(session.contact.onion))return;
            ChatStore.Contact old=group(r.id);
            if(old!=null){if(old.group.hash.equals(r.hash)&&old.groupState!=GroupWire.PENDING)session.lastGroupSync.remove(r.id);return;}
            if(groups().size()>=GroupWire.MAX_GROUPS)return;
            ChatStore.Contact g=new ChatStore.Contact(GroupWire.code(r.id),r.name);g.group=r;g.groupState=GroupWire.PENDING;store.contacts.add(g);
            if(!persist()){store.contacts.remove(g);return;}notices.groupInvite(g.code);changed(g,false);
        }catch(Exception ignored){}
    }
    private boolean groupPending(ChatStore.Contact peer){
        if(peer==null||peer.isGroup()||groupUnsupported.contains(peer.code))return false;
        for(ChatStore.Contact g:groups()){
            if(g.group.extended&&group15Unsupported.contains(peer.code)||!canGroupSync(g,peer)||g.memberState(peer.code)==GroupWire.DECLINED)continue;
            if(g.groupState==GroupWire.ACTIVE&&g.group.owner.equals(me.code)&&g.memberState(peer.code)==GroupWire.PENDING)return true;
            if(!groupDigest(g).equals(g.groupSyncAcks.get(peer.code)))return true;
            if(g.groupState!=GroupWire.ACTIVE)continue;
            for(ChatStore.Message m:g.messages){
                if(m.out&&m.revocation==DeleteWire.NONE&&!m.groupDelivered.contains(peer.code)&&!m.groupFailed.contains(peer.code))return true;
                if(!m.out&&m.receiptPending&&readReceipts&&m.author.equals(peer.code))return true;
                if(m.reactionPending.contains(peer.code)&&!reactionUnsupported.contains(peer.code)&&canGroupData(g,peer))return true;
            }
            for(Set<String> targets:g.groupRevokes.values())if(targets.contains(peer.code))return true;
        }return false;
    }
    int groupTotal(ChatStore.Contact g){int n=0;if(g!=null&&g.isGroup())for(String code:g.group.members.keySet())if(!code.equals(me.code)&&g.memberState(code)!=GroupWire.DECLINED)n++;return n;}
    String groupDelivery(ChatStore.Contact g,ChatStore.Message m){
        int n=groupTotal(g),d=0,r=0;for(String code:g.group.members.keySet())if(!code.equals(me.code)&&g.memberState(code)!=GroupWire.DECLINED){if(m.groupDelivered.contains(code))d++;if(m.groupRead.contains(code))r++;}
        return d+"/"+n+" consegnati"+(readReceipts&&r>0?" · "+r+" letti":"");
    }
    String groupPerson(ChatStore.Contact g,String code){GroupWire.Member member=g.group.member(code);if(member==null)return "Partecipante";if(me.code.equals(code))return profileName;ChatStore.Contact peer=store.find(code);return peer!=null&&member.onion.equals(peer.onion)?peer.name:member.name;}
    String groupMemberStatus(ChatStore.Contact g,String code){int state=g.memberState(code);return state==GroupWire.DECLINED?"Ha lasciato / rifiutato":state==GroupWire.ACTIVE?"Partecipante":(groupUnsupported.contains(code)||g.group.extended&&group15Unsupported.contains(code))?"Aggiornamento necessario":"Invito in attesa";}
    private void groupAggregate(ChatStore.Contact g,ChatStore.Message m){
        int n=0,d=0,r=0,f=0;for(String code:g.group.members.keySet())if(!code.equals(me.code)&&g.memberState(code)!=GroupWire.DECLINED){n++;if(m.groupDelivered.contains(code))d++;if(m.groupRead.contains(code))r++;if(m.groupFailed.contains(code))f++;}
        m.delivered=n>0&&d==n;m.remoteRead=n>0&&r==n;m.declined=f>0;
    }
    private boolean groupAttempt(ChatStore.Contact g,ChatStore.Message m,String peer){
        if(m.groupAttempted.contains(peer))return true;boolean sent=m.sent;m.groupAttempted.add(peer);m.sent=true;
        if(!persist()){m.groupAttempted.remove(peer);m.sent=sent;return false;}changed(g,false);return true;
    }
    private void groupDelivered(ChatStore.Contact g,ChatStore.Message m,String peer,boolean ok){
        if(!m.groupAttempted.contains(peer)||m.revocation!=DeleteWire.NONE)return;
        if(ok&&m.groupDelivered.contains(peer)||!ok&&m.groupFailed.contains(peer))return;
        boolean oldD=m.delivered,oldRead=m.remoteRead,oldF=m.declined;LinkedHashSet<String> delivered=new LinkedHashSet<>(m.groupDelivered),failed=new LinkedHashSet<>(m.groupFailed);
        if(ok){m.groupDelivered.add(peer);m.groupFailed.remove(peer);}else if(!m.groupDelivered.contains(peer))m.groupFailed.add(peer);
        groupAggregate(g,m);if(!persist()){m.groupDelivered.clear();m.groupDelivered.addAll(delivered);m.groupFailed.clear();m.groupFailed.addAll(failed);m.delivered=oldD;m.remoteRead=oldRead;m.declined=oldF;return;}changed(g,false);
    }
    void retryGroupMessage(ChatStore.Contact g,ChatStore.Message m){
        if(!exists(g,m)||!g.isGroup()||!m.out)return;LinkedHashSet<String> old=new LinkedHashSet<>(m.groupFailed);m.groupFailed.clear();groupAggregate(g,m);if(!persist()){m.groupFailed.addAll(old);groupAggregate(g,m);return;}for(String peer:old){Session session=sessions.get(peer);if(session!=null)close(session);}retry(g);changed(g,false);
    }
    private ChatStore.Message groupMessage(ChatStore.Contact g,String id){if(g!=null)for(ChatStore.Message m:g.messages)if(m.id.equals(id))return m;return null;}
    private boolean groupSeen(ChatStore.Contact g,ChatStore.Contact peer,String wire){
        try{String id=GroupWire.localId(g.group.id,peer.code,wire);return g.deletedIds.contains(id)||g.revokedIds.contains(id)||groupMessage(g,id)!=null;}catch(Exception e){return false;}
    }
    private boolean groupReceive(ChatStore.Contact g,ChatStore.Contact peer,ChatStore.Message m,String wire){
        if(!canGroupData(g,peer))return false;
        try{String id=GroupWire.localId(g.group.id,peer.code,wire);if(groupSeen(g,peer,wire))return true;if(g.messages.size()>=2000)return false;m.id=id;m.remoteId=wire;m.author=peer.code;if(!m.attachment())m.text=screenText(m.text);if(!append(g,m))return false;incoming(g);return true;}catch(Exception e){return false;}
    }
    private void groupRevoked(Session session,ChatStore.Contact g,String wire){
        if(!canGroupData(g,session.contact))return;
        try{
            String id=GroupWire.localId(g.group.id,session.contact.code,wire);if(g.revokedIds.contains(id)){session.send(GroupWire.command("H",g.group.id,wire));return;}if(g.revokedIds.size()>=DeleteWire.MAX_REVOKED)return;
            ChatStore.Message old=groupMessage(g,id);if(old!=null&&(old.out||!old.author.equals(session.contact.code)))return;int index=old==null?-1:g.messages.indexOf(old),unread=g.unread;
            g.revokedIds.add(id);if(old!=null)g.messages.set(index,ChatStore.Message.tombstone(old,DeleteWire.CONFIRMED));updateUnread(g);
            if(!persist()){g.revokedIds.remove(id);g.unread=unread;if(old!=null)g.messages.set(index,old);return;}
            session.transfers.cancelIncoming(wire,g.group.id);session.link.discardGroupMessage(g.group.id,wire);
            if(old!=null){removed(old);notifyUnread(g);changed(g,false);}session.send(GroupWire.command("H",g.group.id,wire));
        }catch(Exception ignored){}
    }
    boolean exists(ChatStore.Contact c,ChatStore.Message m){return c!=null&&store.find(c.code)==c&&c.messages.contains(m);}
    boolean forward(ChatStore.Contact source,ChatStore.Message m,ChatStore.Contact dest){
        if(!exists(source,m)||m.revocation!=DeleteWire.NONE||dest==null||store.find(dest.code)!=dest||dest.groupOnly||(!dest.isGroup()&&dest.onion.isEmpty())||(dest.isGroup()&&dest.groupState!=GroupWire.ACTIVE)||dest.messages.size()>=2000){error("Messaggio o contatto non disponibile.");return false;}
        if(!m.attachment())return queueText(dest,m.text);
        try{
            blobs.read(m.meta(),0);ChatStore.Message copy=attachmentMessage(UUID.randomUUID().toString(),m.kind,m.name,m.mime,m.meta(),true);
            if(dest.isGroup()){copy.author=me.code;copy.remoteId=copy.id;}if(!append(dest,copy))return false;want(dest);changed(dest,false);kick();return true;
        }catch(Exception e){error("Allegato non disponibile.");return false;}
    }
    boolean deleteMessage(ChatStore.Contact c,ChatStore.Message m,boolean everyone){return deleteMessages(c,Collections.singletonList(m),everyone);}
    /** A single durable commit for the entire selection; no transfer is cancelled until it succeeds. */
    boolean deleteMessages(ChatStore.Contact c,List<ChatStore.Message> selection,boolean everyone){
        if(c==null||store.find(c.code)!=c||selection.isEmpty())return false;
        LinkedHashSet<ChatStore.Message> chosen=new LinkedHashSet<>(selection);
        boolean group=c.isGroup();
        for(ChatStore.Message m:chosen)if(!exists(c,m)||everyone&&(!m.out||m.revocation!=DeleteWire.NONE||group&&c.groupState!=GroupWire.ACTIVE))return false;
        int remoteCount=0;for(ChatStore.Message m:chosen)if(needsRemoteDelete(c,m))remoteCount++;
        if(everyone&&(group?c.groupRevokes.size():c.pendingRevokes.size())+remoteCount>2000){error("Troppe cancellazioni in attesa.");return false;}
        ArrayList<ChatStore.Message> original=new ArrayList<>(c.messages);int unread=c.unread;boolean blocked=c.revokeBlocked;
        LinkedHashSet<String> oldIds=new LinkedHashSet<>(c.deletedIds),oldQueue=new LinkedHashSet<>(c.pendingRevokes);
        LinkedHashMap<String,LinkedHashSet<String>> oldGroup=new LinkedHashMap<>(c.groupRevokes);
        for(ChatStore.Message m:chosen){
            if(everyone&&needsRemoteDelete(c,m)){
                if(group){LinkedHashSet<String> targets=new LinkedHashSet<>(m.groupAttempted);c.messages.set(c.messages.indexOf(m),ChatStore.Message.tombstone(m,DeleteWire.PENDING));c.groupRevokes.put(m.id,targets);}
                else{c.messages.set(c.messages.indexOf(m),ChatStore.Message.tombstone(m,DeleteWire.PENDING));c.pendingRevokes.add(m.id);c.revokeBlocked=false;}
            }else{c.messages.remove(m);if(!m.out)rememberDeleted(c,m.id);else if(m.revocation!=DeleteWire.NONE){c.pendingRevokes.remove(m.id);c.groupRevokes.remove(m.id);}}

        }
        updateUnread(c);
        if(!persist()){c.messages.clear();c.messages.addAll(original);c.deletedIds.clear();c.deletedIds.addAll(oldIds);c.pendingRevokes.clear();c.pendingRevokes.addAll(oldQueue);c.groupRevokes.clear();c.groupRevokes.putAll(oldGroup);c.revokeBlocked=blocked;c.unread=unread;return false;}
        Session session=sessions.get(c.code);
        for(ChatStore.Message m:chosen){
            if(group){for(Session ss:new ArrayList<>(sessions.values()))ss.cancelGroupMessage(c,m);}
            else if(session!=null){session.link.discardMessage(m.id);session.inFlight.remove(m.id);session.receiptFlight.remove(m.id);if(m.out)session.transfers.cancelOutgoing(m.id);else session.transfers.cancelIncoming(m.id);}
            if(!everyone&&m.revocation!=DeleteWire.NONE)discardDeletion(c,m.id);
            removed(m);
        }
        notifyUnread(c);changed(c,false);if(everyone&&remoteCount>0)want(c);kick();return true;
    }
    boolean retryRevocation(ChatStore.Contact c,ChatStore.Message m){
        if(!exists(c,m)||!m.out||m.revocation!=DeleteWire.UNSUPPORTED||!c.pendingRevokes.contains(m.id))return false;
        boolean old=c.revokeBlocked;m.revocation=DeleteWire.PENDING;c.revokeBlocked=false;if(!persist()){m.revocation=DeleteWire.UNSUPPORTED;c.revokeBlocked=old;return false;}
        retry(c);changed(c,false);return true;
    }
    private void revokeCapability(ChatStore.Contact c,boolean supports){
        if(c.pendingRevokes.isEmpty())return;
        boolean old=c.revokeBlocked;c.revokeBlocked=!supports;ArrayList<ChatStore.Message> modified=new ArrayList<>();
        int desired=supports?DeleteWire.PENDING:DeleteWire.UNSUPPORTED;
        for(ChatStore.Message m:c.messages)if(m.out&&c.pendingRevokes.contains(m.id)&&m.revocation!=desired){m.revocation=desired;modified.add(m);}
        if(old==c.revokeBlocked&&modified.isEmpty())return;
        if(!persist()){c.revokeBlocked=old;for(ChatStore.Message m:modified)m.revocation=old?DeleteWire.UNSUPPORTED:DeleteWire.PENDING;}
        else changed(c,false);
    }

    public void error(String message){if(observer!=null)observer.error(message);else if(running)notices.problem();}
    private void pruneMedia(){Set<String> keep=new HashSet<>(quarantine.blobs());if(ownAvatar!=null)keep.add(ownAvatar.blob);for(ChatStore.Contact c:store.contacts){keep.add(c.avatar);for(ChatStore.Message m:c.messages)if(m.attachment())keep.add(m.blob);}blobs.prune(keep);}
    static boolean pendingSend(ChatStore.Message m){return OutboxPolicy.pendingSend(m.out,m.revocation,m.delivered,m.declined);}
    static boolean needsRemoteDelete(ChatStore.Contact c,ChatStore.Message m){return OutboxPolicy.needsRemoteDelete(c.isGroup(),m.deliveryAttempted,m.sent,m.delivered,m.groupAttempted.size());}
    static boolean pendingDeletion(ChatStore.Contact c,String id){return c.isGroup()?c.groupRevokes.containsKey(id):c.pendingRevokes.contains(id);}
    static final class QueueItem{
        final ChatStore.Contact contact;final String id;final boolean deletion;final ChatStore.Message message;
        QueueItem(ChatStore.Contact c,String id,boolean deletion,ChatStore.Message m){contact=c;this.id=id;this.deletion=deletion;message=m;}
    }
    int[] queueCounts(){
        int sends=0,deletions=0;
        for(ChatStore.Contact c:store.contacts){for(ChatStore.Message m:c.messages)if(pendingSend(m))sends++;deletions+=c.isGroup()?c.groupRevokes.size():c.pendingRevokes.size();}
        return new int[]{sends,deletions};
    }
    int pendingCount(){int[] n=queueCounts();return n[0]+n[1];}
    List<QueueItem> queueItems(){
        ArrayList<QueueItem> result=new ArrayList<>();
        for(ChatStore.Contact c:store.contacts){
            HashMap<String,ChatStore.Message> byId=new HashMap<>();
            for(ChatStore.Message m:c.messages){byId.put(m.id,m);if(pendingSend(m))result.add(new QueueItem(c,m.id,false,m));}
            for(String id:c.isGroup()?c.groupRevokes.keySet():c.pendingRevokes)result.add(new QueueItem(c,id,true,byId.get(id)));
        }
        return result;
    }
    private void discardDeletion(ChatStore.Contact c,String id){
        if(c.isGroup()){for(Session s: sessions.values()){s.link.discardGroupDeletion(c.group.id,id);s.groupFlight.remove("D:"+c.code+":"+id);}}
        else{Session s=sessions.get(c.code);if(s!=null){s.link.discardDeletion(id);s.revokeFlight.remove(id);}}
    }
    /** Explicitly cancel remote deletion requests, including old entries with no visible tombstone. */
    private int cancelDeletions(ChatStore.Contact c,Collection<String> ids){
        if(store.find(c.code)!=c)return 0;
        LinkedHashSet<String> selected=new LinkedHashSet<>();for(String id:ids)if(pendingDeletion(c,id))selected.add(id);
        if(selected.isEmpty())return 0;
        ArrayList<ChatStore.Message> original=new ArrayList<>(c.messages);
        LinkedHashSet<String> old=new LinkedHashSet<>(c.pendingRevokes);LinkedHashMap<String,LinkedHashSet<String>> oldGroup=new LinkedHashMap<>(c.groupRevokes);
        for(String id:selected){c.pendingRevokes.remove(id);c.groupRevokes.remove(id);}
        c.messages.removeIf(m->m.out&&m.revocation!=DeleteWire.NONE&&selected.contains(m.id));
        if(!persist()){c.messages.clear();c.messages.addAll(original);c.pendingRevokes.clear();c.pendingRevokes.addAll(old);c.groupRevokes.clear();c.groupRevokes.putAll(oldGroup);return 0;}
        for(String id:selected)discardDeletion(c,id);
        changed(c,false);kick();return selected.size();
    }
    /** Re-resolve the queue at confirmation. Never delete an item delivered in the meantime. */
    int cancelQueueItems(List<QueueItem> items){
        LinkedHashMap<ChatStore.Contact,LinkedHashSet<ChatStore.Message>> sends=new LinkedHashMap<>();
        LinkedHashMap<ChatStore.Contact,LinkedHashSet<String>> deletes=new LinkedHashMap<>();
        for(QueueItem item:items){if(store.find(item.contact.code)!=item.contact)continue;
            if(item.deletion){if(pendingDeletion(item.contact,item.id))deletes.computeIfAbsent(item.contact,k->new LinkedHashSet<>()).add(item.id);}
            else if(exists(item.contact,item.message)&&pendingSend(item.message))sends.computeIfAbsent(item.contact,k->new LinkedHashSet<>()).add(item.message);
        }
        int count=0;cancelingQueue=true;
        try{
            for(Map.Entry<ChatStore.Contact,LinkedHashSet<ChatStore.Message>> e:sends.entrySet())if(deleteMessages(e.getKey(),new ArrayList<>(e.getValue()),false))count+=e.getValue().size();
            for(Map.Entry<ChatStore.Contact,LinkedHashSet<String>> e:deletes.entrySet())count+=cancelDeletions(e.getKey(),e.getValue());
        }finally{cancelingQueue=false;kick();}
        return count;
    }
    boolean hasPending(ChatStore.Contact c){if(c.isGroup())return false;if(introPending(c)||groupPending(c))return true;if(!c.revokeBlocked&&!c.pendingRevokes.isEmpty())return true;for(ChatStore.Message m:c.messages)if(m.revocation==DeleteWire.NONE&&(m.out&&!m.delivered&&!m.declined||m.reactionPending.contains(c.code)&&!reactionUnsupported.contains(c.code)))return true;return false;}
    boolean connected(ChatStore.Contact c){Session s=c==null?null:sessions.get(c.code);return torReady&&s!=null&&valid(s)&&s.link.alive();}
    String peerStatus(ChatStore.Contact c){
        if(c==null)return "In attesa";
        if(!consent)return "Tor sospeso";
        if(!running)return "Servizio Tor non attivo";
        if(!networkAvailable)return "Internet non disponibile · in coda";
        if(!torReady)return status;
        if(c.onion.isEmpty())return "Invito Onion necessario";
        if(connected(c))return "Connessione privata verificata";
        String phase=transport.dialPhase(c.code);
        if(!phase.isEmpty())return phase;
        if(failures.containsKey(c.code)){
            long delay=DialStatus.retryDelay(failureCounts.getOrDefault(c.code,1),hasPending(c)||c.code.equals(visible));
            long seconds=Math.max(0,(attempts.getOrDefault(c.code,0L)+delay-SystemClock.elapsedRealtime()+999)/1000);
            return failures.get(c.code)+(seconds>0?" Nuovo tentativo tra "+seconds+" s.":" Nuovo tentativo in coda.");
        }
        return "In attesa di un collegamento privato";
    }
    private DeliveryUi.State connectionState(ChatStore.Contact c){
        if(!consent)return DeliveryUi.State.PAUSED;
        if(!networkAvailable)return DeliveryUi.State.NO_NETWORK;
        if(!running||!torReady)return DeliveryUi.State.STARTING;
        return connected(c)?DeliveryUi.State.QUEUED:DeliveryUi.State.UNAVAILABLE;
    }
    boolean hasOutgoing(ChatStore.Contact c){
        if(c==null)return false;
        for(ChatStore.Message m:c.messages)if(pendingSend(m))return true;
        return false;
    }
    String peerHeader(ChatStore.Contact c){
        return DeliveryUi.header(connectionState(c),c.name,c.isGroup());
    }
    long retrySeconds(ChatStore.Contact c){
        if(c.isGroup()||connectionState(c)!=DeliveryUi.State.UNAVAILABLE||transport.dialing(c.code)||!failures.containsKey(c.code))return 0;
        return DeliveryUi.secondsUntilRetry(attempts.getOrDefault(c.code,-1L),
                DialStatus.retryDelay(failureCounts.getOrDefault(c.code,1),hasPending(c)||c.code.equals(visible)),
                SystemClock.elapsedRealtime());
    }
    String lastPeerFailure(ChatStore.Contact c){return c==null?"":failures.getOrDefault(c.code,"");}
    private void resetAttempt(String code){transport.cancelDial(code);attempts.remove(code);failures.remove(code);failureCounts.remove(code);}
    DeliveryUi.State transferState(ChatStore.Contact c,ChatStore.Message m){
        if(upgrading.equals(m.id))return DeliveryUi.State.PREPARING;
        DeliveryUi.State connection=connectionState(c);
        if(connection==DeliveryUi.State.PAUSED||connection==DeliveryUi.State.NO_NETWORK||connection==DeliveryUi.State.STARTING)return connection;
        boolean peerConnected=false;
        for(Session session:sessions.values())if(valid(session)&&session.link.alive()&&
                (c.isGroup()?rosterRoute(c,session.contact)&&canGroupData(c,session.contact)&&
                !m.groupDelivered.contains(session.contact.code)&&!m.groupFailed.contains(session.contact.code):session.contact==c)){
            peerConnected=true;
            if(m.attachment()&&m.id.equals(session.transfers.outgoingId())){
                switch(session.transfers.phase()){
                    case OFFER:case SENDING:return DeliveryUi.State.SENDING;
                    case VERIFYING:return DeliveryUi.State.CONFIRMING;
                    default:break;
                }
            }
        }
        if(peerConnected)return !m.attachment()&&m.sent?DeliveryUi.State.CONFIRMING:DeliveryUi.State.QUEUED;
        return DeliveryUi.State.UNAVAILABLE;
    }
    void retryTransfer(ChatStore.Contact c,ChatStore.Message m){
        if(!exists(c,m)||!m.out||!m.attachment()||m.delivered||m.revocation!=DeleteWire.NONE)return;
        if(c.isGroup()){if(m.declined){retryGroupMessage(c,m);return;}for(String code:c.group.members.keySet())resetAttempt(code);}
        else{
            if(m.declined){m.declined=false;m.sent=false;if(!persist()){m.declined=true;return;}}
            if(!connected(c))resetAttempt(c.code);
        }
        want(c);changed(c,false);kick();
    }
    void want(ChatStore.Contact c){if(c==null||store.find(c.code)!=c)return;if(c.isGroup()){for(ChatStore.Contact p:store.contacts)if(!p.isGroup()&&rosterRoute(c,p)&&c.memberState(p.code)!=GroupWire.DECLINED)wanted.put(p.code,SystemClock.elapsedRealtime()+90000);}else wanted.put(c.code,SystemClock.elapsedRealtime()+90000);}
    void forget(ChatStore.Contact c){if(c.isGroup()){for(Session session:new ArrayList<>(sessions.values()))session.cancelGroup(c);notices.clearMessage(c.code);changedState();return;}Session s=sessions.get(c.code);if(s!=null)close(s);resetAttempt(c.code);wanted.remove(c.code);notices.clearMessage(c.code);changedState();}
    void retry(ChatStore.Contact c){if(c.isGroup()){for(String code:c.group.members.keySet()){groupUnsupported.remove(code);group15Unsupported.remove(code);resetAttempt(code);Session ss=sessions.get(code);if(ss!=null&&(!ss.link.peer.groupV14||c.group.extended&&!ss.link.peer.groupV15))close(ss);}}else if(!connected(c))resetAttempt(c.code);want(c);kick();}
    void kick(){if(cancelingQueue)return;prepareQueuedLegacyMedia();if(!running&&consent&&profileConfirmed&&observer!=null)ChatService.ensure(context);if(running&&torReady&&networkAvailable){for(Session s:new ArrayList<>(sessions.values()))if(valid(s))s.flush();dialNext();}changedState();}
    private boolean valid(Session s){return running&&torReady&&store.find(s.contact.code)==s.contact&&s.contact.onion.equals(s.link.peer.onion);}
    private void close(Session s){if(sessions.get(s.contact.code)==s)sessions.remove(s.contact.code);String id=s.transfers.outgoingId();s.transfers.reset();s.link.close();if(!id.isEmpty())transferProgress.remove(id);for(ChatStore.Message m:s.contact.messages)if(m.out)transferProgress.remove(m.id);}
    private void dropAll(){for(Session s:new ArrayList<>(sessions.values()))close(s);}
    private final Runnable tick=new Runnable(){public void run(){
        if(!running)return;long now=SystemClock.elapsedRealtime();expireIntros();prepareQueuedLegacyMedia();
        if(networkAvailable){
            boolean busy=false;for(Session s:sessions.values())if(s.transfers.busy()||s.transfers.receiving()){busy=true;break;}
            if(restartAt!=0&&now>=restartAt)restart();
            else if(delivery.shouldRecover(now,true,torReady,onionPublished,busy))restart();
        }else delivery.shouldRecover(now,false,false,false,false);
        if(torReady&&networkAvailable){
            protection.tick(transport,ChatRuntime.this::changedState);
            for(Session s:new ArrayList<>(sessions.values())){
                if(!valid(s)||!s.link.alive()){close(s);continue;}
                if(!"-".equals(s.contact.inviteCap)&&!s.link.outbound&&!s.transfers.busy()&&!s.transfers.receiving()&&now-attempts.getOrDefault(s.contact.code,-90000L)>=23000){close(s);continue;}
                if(now-s.lastPing>=25000){s.lastPing=now;s.link.send("P");}s.publishState(false);
                s.transfers.tick();s.flush();s.publishActivity(now);
                if(s.busy()&&now-s.lastUseful>=180000){close(s);continue;}
                if(!s.busy()&&now-s.lastActivity>=60000&&!s.contact.code.equals(visible)&&!(observer!=null&&shareOnline&&watched.size()<=MAX_SESSIONS&&watched.contains(s.contact.code)))close(s);
            }
            dialNext();
        }
        changedState();timer.postDelayed(this,2000);
    }};
    private boolean backgroundRoute(ChatStore.Contact c){
        if(!"-".equals(c.inviteCap))return false;
        if(!c.groupOnly)return true;
        for(ChatStore.Contact g:groups())if(canGroupData(g,c))return true;
        return false;
    }
    private void dialNext(){
        if(!running||!torReady||!networkAvailable||!transport.canDial())return;
        long now=SystemClock.elapsedRealtime();ChatStore.Contact best=null;long oldest=Long.MAX_VALUE;int bestPriority=99;
        for(ChatStore.Contact c:store.contacts){
            if(c.isGroup()||c.onion.isEmpty()||connected(c)||transport.dialing(c.code)||c.groupOnly&&!routeNeeded(c)&&!groupPending(c))continue;
            boolean urgent=hasPending(c),focus=c.code.equals(visible),receipts=hasReceipts(c);
            boolean normal=!"-".equals(c.inviteCap)||wanted.getOrDefault(c.code,0L)>=now;
            boolean looking=observer!=null&&shareOnline&&watched.contains(c.code);
            boolean poll=!urgent&&!focus&&!receipts&&!normal&&!looking;
            int priority=urgent&&focus?0:urgent?1:focus?2:receipts?3:normal?4:looking?5:6;
            long last=attempts.getOrDefault(c.code,-1L);
            if(poll){
                if(!backgroundPull||!backgroundRoute(c)||!delivery.canProbe(now,last,failureCounts.getOrDefault(c.code,0),transport.hasDials(),sessions.size()<MAX_SESSIONS))continue;
            }else{
                long delay=failures.containsKey(c.code)?DialStatus.retryDelay(failureCounts.getOrDefault(c.code,1),urgent||focus):priority==5?60000:priority<=2?12000:23000;
                if(last>=0&&now-last<delay)continue;
            }
            if(priority<bestPriority||(priority==bestPriority&&last<oldest)){oldest=last;best=c;bestPriority=priority;}
        }
        if(best!=null&&sessions.size()>=MAX_SESSIONS){
            if(bestPriority>3)return;
            Session idle=null;for(Session s:sessions.values())if(!s.busy()&&!s.contact.code.equals(visible)&&(idle==null||s.lastActivity<idle.lastActivity))idle=s;
            if(idle==null){
                // Rotate control-only links so pending invitations or slow peers
                // cannot occupy every slot of a large group indefinitely.
                for(Session s:sessions.values())if(!s.transfers.busy()&&!s.transfers.receiving()&&!s.paging()&&now-s.openedAt>=30000&&(idle==null||s.openedAt<idle.openedAt))idle=s;
            }
            if(idle==null)return;close(idle);
        }
        if(best!=null)try{TorInvite target=new TorInvite(best.onion,SignalCrypto.hex(SignalCrypto.parseCode(best.code)),best.inviteCap);
            if(transport.connect(target)){attempts.put(best.code,now);if(bestPriority==6)delivery.probed(now);}
        }catch(Exception e){attempts.put(best.code,now);failures.put(best.code,"Invito Onion non valido. Verifica il contatto.");failureCounts.put(best.code,Math.min(16,failureCounts.getOrDefault(best.code,0)+1));}
    }

    // Introductions travel only across already approved private links, or
    // directly between two accepted members of a mutual group. No directory.
    private interface IntroMutation {void apply()throws Exception;}
    private boolean mutateIntro(IntroMutation mutation){
        byte[] before=null;
        try{before=intros.encode();mutation.apply();vault.put("veylo15_introductions",intros.encode());return true;}
        catch(Exception e){try{if(before!=null)intros=IntroBook.decode(before);}catch(Exception ignored){}return false;}
    }
    private void expireIntros(){
        if(intros==null)return;long now=System.currentTimeMillis();boolean any=false;for(IntroBook.Entry e:intros.entries.values())if(e.expired(now)){any=true;break;}
        if(any&&mutateIntro(()->intros.expire(now))){introAlert();changedRequests();}
    }
    private void introAlert(){int n=0;if(intros!=null)for(IntroBook.Entry e:intros.entries.values())if(e.action())n++;if(n>0)notices.introduction(n);else notices.clearIntroduction();}
    int introActions(){int n=0;if(intros!=null)for(IntroBook.Entry e:intros.entries.values())if(e.action())n++;return n;}
    List<IntroBook.Entry> introList(){expireIntros();ArrayList<IntroBook.Entry> list=new ArrayList<>();for(IntroBook.Entry e:intros.entries.values())if(!e.hidden)list.add(e);Collections.reverse(list);return list;}
    boolean introHistory(IntroBook.Entry e){return intros.history(e);}
    boolean introGrantQueued(IntroBook.Entry e){return intros.pendingFor(e,"G");}
    boolean dismissIntroduction(String id){
        expireIntros();IntroBook.Entry e=intros.entries.get(id);if(e==null||e.hidden)return false;
        boolean ok=mutateIntro(()->intros.dismiss(e,System.currentTimeMillis()));if(ok)introChanged();else error("Presentazione non eliminata.");return ok;
    }
    boolean clearIntroductionHistory(){
        expireIntros();boolean ok=mutateIntro(()->intros.clearHistory(System.currentTimeMillis()));if(ok)introChanged();else error("Cronologia non eliminata.");return ok;
    }
    String introName(String code){ChatStore.Contact c=store.find(code);return c!=null?c.name:"Contatto privato";}
    boolean directIntroPeer(ChatStore.Contact c){return c!=null&&store.find(c.code)==c&&!c.isGroup()&&!c.groupOnly&&!c.onion.isEmpty()&&"-".equals(c.inviteCap);}
    private boolean meshIntroPeer(ChatStore.Contact c){if(c==null||c.isGroup()||c.onion.isEmpty())return false;for(ChatStore.Contact g:groups())if(canGroupData(g,c))return true;return false;}
    private boolean introRoute(ChatStore.Contact c){return directIntroPeer(c)||meshIntroPeer(c);}
    private boolean introPending(ChatStore.Contact c){return intros!=null&&!group15Unsupported.contains(c.code)&&introRoute(c)&&intros.pending(c.code);}
    private void introChanged(){introAlert();changedRequests();kick();}
    private boolean introReady(){if(!torReady||onion.isEmpty()){error("Attiva Tor prima di procedere.");return false;}expireIntros();return true;}
    private boolean introReadyPeer(ChatStore.Contact c){if(group15Unsupported.contains(c.code)){error("Il contatto deve aggiornare l’app (versione 1.5 o successiva).");return false;}return true;}
    boolean askIntroduction(ChatStore.Contact broker){
        expireIntros();
        if(!directIntroPeer(broker)){error("Il contatto non è disponibile per una presentazione.");return false;}if(!introReadyPeer(broker))return false;
        for(IntroBook.Entry e:intros.entries.values())if(!e.hidden&&!e.direct&&e.role.equals(IntroBook.REQUESTER)&&e.broker.equals(broker.code)&&!intros.history(e)){error("Hai già una richiesta in corso con questo contatto.");return false;}
        String id=UUID.randomUUID().toString();long now=System.currentTimeMillis();
        boolean ok=mutateIntro(()->{IntroBook.Entry e=new IntroBook.Entry(id,IntroBook.REQUESTER,IntroBook.WAIT_P,now);e.broker=broker.code;e.requester=me.code;intros.add(e);intros.queue(broker.code,"W",id,"");});
        if(ok)introChanged();else error("Presentazione non salvata.");return ok;
    }
    boolean introduce(ChatStore.Contact requester,ChatStore.Contact subject,String existingId){
        expireIntros();
        if(!directIntroPeer(requester)||!directIntroPeer(subject)||requester==subject){error("I contatti non sono disponibili per la presentazione.");return false;}if(!introReadyPeer(requester)||!introReadyPeer(subject))return false;
        if(existingId==null)for(IntroBook.Entry e:intros.entries.values())if(!e.hidden&&e.role.equals(IntroBook.BROKER)&&e.requester.equals(requester.code)&&e.subject.equals(subject.code)&&!intros.history(e)){error("Questa presentazione è già in corso.");return false;}
        long now=System.currentTimeMillis();String id=existingId==null?UUID.randomUUID().toString():existingId;
        boolean ok=mutateIntro(()->{
            IntroBook.Entry e=intros.entries.get(id);
            if(existingId==null){e=new IntroBook.Entry(id,IntroBook.BROKER,IntroBook.CHOOSE,now);e.requester=requester.code;e.broker=me.code;intros.add(e);}
            if(e==null||e.hidden||!e.role.equals(IntroBook.BROKER)||!e.state.equals(IntroBook.CHOOSE)||!e.requester.equals(requester.code))throw new SecurityException();
            e.subject=subject.code;e.salt=IntroWire.salt();e.commit=IntroWire.commitment(id,IntroWire.pub(subject.code),e.salt);e.state=IntroBook.WAIT_A;
            intros.queue(e.requester,"P",id,e.commit);
        });if(ok)introChanged();else error("Presentazione non salvata.");return ok;
    }
    boolean requestGroupContact(ChatStore.Contact g,String peerCode){
        ChatStore.Contact peer=store.find(peerCode);if(g==null||!g.isGroup()||peer==null||!peer.groupOnly||!canGroupData(g,peer)||!introReady()||!introReadyPeer(peer))return false;
        String id=UUID.randomUUID().toString();long now=System.currentTimeMillis();
        boolean ok=mutateIntro(()->{IntroBook.Entry e=new IntroBook.Entry(id,IntroBook.REQUESTER,IntroBook.WAIT_GRANT,now);e.direct=true;e.broker=peer.code;e.subject=peer.code;e.requester=me.code;e.salt=IntroWire.salt();e.commit=IntroWire.commitment(id,IntroWire.pub(peer.code),e.salt);IntroWire.Request req=IntroWire.request(id,me,onion,profileName,e.broker,e.commit,now);e.request=req.raw;intros.add(e);intros.queue(peer.code,"J",id,IntroWire.proof(req,e.salt));});
        if(ok)introChanged();else error("Richiesta non salvata.");return ok;
    }
    boolean resolveIntro(String id,boolean yes){
        expireIntros();IntroBook.Entry e=intros.entries.get(id);if(e==null||!e.action())return false;
        if(yes&&e.state.equals(IntroBook.READY))return acceptIntroContact(e);
        if(yes&&e.state.equals(IntroBook.CHOOSE))return false;
        if(yes&&!introReady())return false;
        long now=System.currentTimeMillis();
        boolean ok=mutateIntro(()->{
            IntroBook.Entry current=intros.entries.get(id);if(current!=e)throw new IllegalStateException();
            if(!yes){
                intros.refuse(e);return;
            }
            if(e.state.equals(IntroBook.OFFER_A)){
                ChatStore.Contact broker=store.find(e.broker);if(!directIntroPeer(broker))throw new SecurityException();
                IntroWire.Request req=IntroWire.request(id,me,onion,profileName,e.broker,e.commit,now);e.request=req.raw;e.state=IntroBook.WAIT_GRANT;intros.queue(e.broker,"A",id,e.request);
            }else if(e.state.equals(IntroBook.OFFER_C)){
                ChatStore.Contact broker=store.find(e.broker);if(e.direct?!introRoute(broker):!directIntroPeer(broker))throw new SecurityException();
                IntroWire.Request req=IntroWire.parseRequest(e.request,now);if(!req.broker.equals(e.direct?me.code:e.broker)||!req.code.equals(e.requester))throw new SecurityException();
                ChatStore.Contact previous=store.find(req.code);if(previous!=null&&!previous.onion.isEmpty()&&!previous.onion.equals(req.onion))throw new SecurityException();
                IntroWire.Grant grant=IntroWire.grant(req,me,onion,profileName,e.salt,now);e.grant=grant.raw;e.state=IntroBook.GRANTED;intros.queue(e.broker,"G",id,e.grant);
            }else throw new IllegalStateException();
        });
        if(ok)introChanged();else error("Richiesta scaduta, non valida o non salvata.");return ok;
    }
    boolean revokeIntroGrant(String id){
        IntroBook.Entry e=intros.entries.get(id);if(e==null||e.hidden||!e.role.equals(IntroBook.SUBJECT)||!e.state.equals(IntroBook.GRANTED))return false;
        boolean ok=mutateIntro(()->intros.refuse(e));if(ok)introChanged();return ok;
    }
    private boolean acceptIntroContact(IntroBook.Entry e){
        try{
            long now=System.currentTimeMillis();IntroWire.Request req=IntroWire.parseRequest(e.request,now);IntroWire.Grant grant=IntroWire.parseGrant(e.grant,req,now);
            if(!req.code.equals(me.code)||!req.onion.equals(onion)&&torReady||!req.broker.equals(e.broker))throw new SecurityException();
            ChatStore.Contact c=store.find(grant.code);boolean fresh=c==null;
            if(fresh){c=new ChatStore.Contact(grant.code,grant.name);store.contacts.add(c);}
            if(!c.onion.isEmpty()&&!c.onion.equals(grant.onion)){if(fresh)store.contacts.remove(c);error("Indirizzo Onion diverso dal contatto già verificato.");return false;}
            String oldOnion=c.onion,oldCap=c.inviteCap,oldName=c.name;boolean oldHidden=c.groupOnly,oldVisible=c.chatVisible;
            if(fresh||c.groupOnly||!c.inviteCap.equals("-")||c.onion.isEmpty())c.inviteCap=grant.cap;
            c.onion=grant.onion;c.groupOnly=false;c.chatVisible=true;c.name=grant.name;
            if(!persist()){if(fresh)store.contacts.remove(c);else{c.onion=oldOnion;c.inviteCap=oldCap;c.name=oldName;c.groupOnly=oldHidden;c.chatVisible=oldVisible;}return false;}
            boolean saved=mutateIntro(()->e.state=IntroBook.DONE);forget(c);want(c);changed(c,true);introChanged();if(!saved)error("Contatto aggiunto; stato presentazione non salvato.");return true;
        }catch(Exception ex){error("Invito mirato scaduto o non valido.");return false;}
    }
    private boolean approveTargetedIntro(TorHandshake.Peer peer){
        if(intros==null||"-".equals(peer.cap))return false;long now=System.currentTimeMillis();
        for(IntroBook.Entry e:new ArrayList<>(intros.entries.values()))if(!e.hidden&&e.role.equals(IntroBook.SUBJECT)&&e.state.equals(IntroBook.GRANTED)&&e.requester.equals(peer.code)){
            try{
                IntroWire.Request req=IntroWire.parseRequest(e.request,now);IntroWire.Grant grant=IntroWire.parseGrant(e.grant,req,now);
                if(!grant.code.equals(me.code)||!grant.onion.equals(onion)||!grant.permits(req,peer.code,peer.onion,peer.cap,now))continue;
                ChatStore.Contact c=store.find(peer.code);boolean fresh=c==null;if(fresh){c=new ChatStore.Contact(peer.code,peer.name);store.contacts.add(c);}
                if(!c.onion.isEmpty()&&!c.onion.equals(peer.onion)){if(fresh)store.contacts.remove(c);return false;}
                String oldOnion=c.onion,oldCap=c.inviteCap,oldName=c.name;boolean oldHidden=c.groupOnly,oldVisible=c.chatVisible;
                c.onion=peer.onion;c.inviteCap="-";c.groupOnly=false;c.chatVisible=true;c.name=peer.name;
                if(!persist()){if(fresh)store.contacts.remove(c);else{c.onion=oldOnion;c.inviteCap=oldCap;c.name=oldName;c.groupOnly=oldHidden;c.chatVisible=oldVisible;}return false;}
                if(oldHidden)forget(c);
                mutateIntro(()->e.state=IntroBook.DONE);changed(c,true);introAlert();changedRequests();return true;
            }catch(Exception ignored){}
        }return false;
    }
    private void flushIntros(Session session,long now){
        if(!session.link.peer.groupV15||!introRoute(session.contact))return;int n=0;
        for(IntroBook.Out o:new ArrayList<>(intros.out.values()))if(o.peer.equals(session.contact.code)&&now-session.introFlight.getOrDefault(o.key(),-15000L)>=15000){
            IntroBook.Entry e=intros.entries.get(o.id);if(e==null||!e.direct&&!directIntroPeer(session.contact))continue;
            if(session.send(o.frame)){session.introFlight.put(o.key(),now);if(++n>=4)return;}
        }
    }
    private void introFrame(Session session,String frame){
        if(!session.link.peer.groupV15||!introRoute(session.contact))return;
        try{
            IntroWire.Event event=IntroWire.parse(frame);String peer=session.contact.code,id=event.id;long now=System.currentTimeMillis();expireIntros();
            IntroBook.Entry existing=intros.entries.get(id);
            boolean direct=directIntroPeer(session.contact);
            if(!direct&&!(event.op.equals("J")&&meshIntroPeer(session.contact)||existing!=null&&existing.direct&&meshIntroPeer(session.contact)))return;
            if(event.op.equals("K")){
                IntroBook.Out o=intros.out.get(IntroBook.Out.key(peer,id,event.body));if(o==null)return;
                if(mutateIntro(()->intros.ack(peer,id,event.body))){session.introFlight.remove(o.key());session.lastUseful=SystemClock.elapsedRealtime();if(o.op.equals("G"))changedRequests();}return;
            }
            String seen=intros.seen(peer,event);if(seen!=null){if(seen.equals(IntroWire.hash(frame)))session.send(IntroWire.event("K",id,event.op));return;}
            boolean ok=mutateIntro(()->{
                IntroFlow.receive(intros,event,peer,session.contact.onion,me.code,me.hex,direct,meshIntroPeer(session.contact),code->directIntroPeer(store.find(code)),now);
            });
            if(ok){session.send(IntroWire.event("K",id,event.op));session.lastUseful=SystemClock.elapsedRealtime();introAlert();changedRequests();}
        }catch(Exception ignored){}
    }

    private void approvePeer(TorHandshake.Peer peer,TorTransport.Decision decision){
        if(!running||!consent||!torReady||!networkAvailable){decision.answer(false);return;}
        if(peer.groupV15&&approveTargetedIntro(peer)){decision.answer(true);return;}
        ChatStore.Contact c=store.find(peer.code);if(c!=null&&!c.onion.isEmpty()){
            if(!c.onion.equals(peer.onion)){decision.answer(false);return;}
            if(!c.groupOnly){decision.answer(true);return;}
            // A group route is not permission to add a person to the address book.
            // A fresh private invite capability must follow the normal approval path.
            if("-".equals(peer.cap)){decision.answer(peer.groupV14&&(routeNeeded(c)||groupPending(c)));return;}
        }
        if(!TorInvite.sameCapability(inviteCap,peer.cap)){decision.answer(false);return;}
        // No background auto-trust: record a verified request then release the handshake worker.
        expireRequests();if(rejected.containsKey(peer.code)||requests.containsKey(peer.code)||requests.size()>=MAX_REQUESTS){decision.answer(false);return;}
        Request r=new Request(peer.code,peer.onion,peer.name,peer.cap,System.currentTimeMillis());requests.put(r.code,r);
        if(!saveRequests()){requests.remove(r.code);decision.answer(false);return;}
        decision.answer(false);notices.request(requests.size());changedRequests();
    }
    private void loadRequests()throws Exception {
        byte[] raw=vault.get("tor10_requests");if(raw==null)return;
        JSONObject data=new JSONObject(new String(raw,StandardCharsets.UTF_8));
        if(!TorInvite.sameCapability(inviteCap,data.optString("cap","-")))return;
        JSONArray list=data.getJSONArray("pending");
        for(int i=0;i<list.length()&&requests.size()<MAX_REQUESTS;i++){
            JSONObject j=list.getJSONObject(i);Request r=new Request(j.getString("code"),j.getString("onion"),j.getString("name"),j.getString("cap"),j.getLong("time"));
            ChatStore.Contact c=store.find(r.code);
            if((c==null||c.onion.isEmpty()||c.groupOnly&&c.onion.equals(r.onion))&&TorInvite.sameCapability(inviteCap,r.cap))requests.put(r.code,r);
        }
        JSONArray denied=data.optJSONArray("denied");if(denied!=null)for(int i=0;i<denied.length()&&rejected.size()<128;i++){JSONObject j=denied.getJSONObject(i);rejected.put(j.getString("code"),j.getLong("time"));}
        expireRequests();
    }
    private boolean saveRequests(){
        try{
            JSONArray a=new JSONArray(),d=new JSONArray();for(Request r:requests.values())a.put(new JSONObject().put("code",r.code).put("onion",r.onion).put("name",r.name).put("cap",r.cap).put("time",r.time));
            for(Map.Entry<String,Long> r:rejected.entrySet())d.put(new JSONObject().put("code",r.getKey()).put("time",r.getValue()));
            vault.put("tor10_requests",SignalCrypto.bytes(new JSONObject().put("cap",inviteCap).put("pending",a).put("denied",d).toString()));return true;
        }catch(Exception e){return false;}
    }
    private void expireRequests(){long now=System.currentTimeMillis();boolean removed=requests.values().removeIf(r->now-r.time>REQUEST_TTL||!TorInvite.sameCapability(inviteCap,r.cap));removed|=rejected.values().removeIf(t->now-t>REQUEST_TTL);if(removed)saveRequests();}
    List<Request> requestList(){expireRequests();return new ArrayList<>(requests.values());}
    boolean accept(Request r){
        expireRequests();if(requests.get(r.code)!=r||!TorInvite.sameCapability(inviteCap,r.cap))return false;
        ChatStore.Contact c=store.find(r.code);boolean fresh=c==null;
        if(fresh){c=new ChatStore.Contact(r.code,r.name);store.contacts.add(c);}
        if(!c.onion.isEmpty()&&!c.onion.equals(r.onion)){if(fresh)store.contacts.remove(c);return false;}
        String old=c.onion,oldName=c.name;boolean hidden=c.groupOnly,visibleBefore=c.chatVisible;c.groupOnly=false;c.chatVisible=true;c.onion=r.onion;c.name=r.name;
        if(!persist()){c.onion=old;c.name=oldName;c.groupOnly=hidden;c.chatVisible=visibleBefore;if(fresh)store.contacts.remove(c);return false;}
        if(hidden)forget(c);requests.remove(r.code);saveRequests();if(requests.isEmpty())notices.clearRequests();else notices.request(requests.size());want(c);changed(c,true);changedRequests();kick();return true;
    }
    void reject(Request r){if(requests.get(r.code)!=r)return;requests.remove(r.code);rejected.put(r.code,System.currentTimeMillis());while(rejected.size()>128)rejected.remove(rejected.keySet().iterator().next());saveRequests();if(requests.isEmpty())notices.clearRequests();else notices.request(requests.size());changedRequests();}
    private void connectedPeer(TorTransport.Link candidate){
        ChatStore.Contact c=store.find(candidate.peer.code);
        if(!running||!consent||!torReady||!networkAvailable||c==null||!c.onion.equals(candidate.peer.onion)||c.groupOnly&&(!candidate.peer.groupV14||!routeNeeded(c)&&!groupPending(c))){candidate.close();return;}
        Session existing=sessions.get(c.code);
        if(existing!=null){
            boolean preferOutbound=me.code.compareTo(c.code)<0;
            // Each connection is already mutually authenticated. A duplicate connection
            // must not abort a transfer just because it has the preferred direction.
            if(existing.link.alive()&&"-".equals(c.inviteCap)&&(existing.transfers.busy()||existing.transfers.receiving())){candidate.close();return;}
            if(existing.link.alive()&&(!candidate.outbound||"-".equals(c.inviteCap))&&(existing.link.outbound==preferOutbound||candidate.outbound!=preferOutbound)){candidate.close();return;}close(existing);
        }
        if(sessions.size()>=MAX_SESSIONS){
            Session idle=null;for(Session s:sessions.values())if(!s.busy()&&(idle==null||s.lastActivity<idle.lastActivity))idle=s;
            if(idle==null){candidate.close();return;}close(idle);
        }
        String oldName=c.name,oldCap=c.inviteCap;c.name=candidate.peer.name;if(candidate.outbound)c.inviteCap="-";
        if(!persist()){c.name=oldName;c.inviteCap=oldCap;candidate.close();return;}
        if(candidate.peer.reactionV16)reactionUnsupported.remove(c.code);else reactionUnsupported.add(c.code);if(candidate.peer.groupV14)groupUnsupported.remove(c.code);else groupUnsupported.add(c.code);if(candidate.peer.groupV15)group15Unsupported.remove(c.code);else group15Unsupported.add(c.code);Session s=new Session(c,candidate);sessions.put(c.code,s);attempts.put(c.code,SystemClock.elapsedRealtime());failures.remove(c.code);failureCounts.remove(c.code);
        if(!candidate.outbound&&"-".equals(c.inviteCap)&&me.code.compareTo(c.code)>0)transport.cancelDial(c.code);revokeCapability(c,candidate.peer.deleteV13);if(!candidate.peer.statusV11)discardReceipts(c);s.publishState(true);s.publishActivityPermission(true);changed(c,!oldName.equals(c.name));changedState();s.flush();
    }
    boolean react(ChatStore.Contact c,ChatStore.Message m,int emoji){
        if(!exists(c,m)||m.revocation!=DeleteWire.NONE||!ReactionWire.valid(emoji)||c.groupOnly||c.isGroup()&&c.groupState!=GroupWire.ACTIVE||m.ownReactionRevision==Long.MAX_VALUE)return false;
        int previous=m.ownReaction;long revision=m.ownReactionRevision;LinkedHashSet<String> pending=new LinkedHashSet<>(m.reactionPending);
        m.ownReaction=emoji==previous?0:emoji;m.ownReactionRevision++;m.reactionPending.clear();
        if(c.isGroup()){for(String code:c.group.members.keySet())if(!code.equals(me.code)&&c.memberState(code)!=GroupWire.DECLINED)m.reactionPending.add(code);}
        else m.reactionPending.add(c.code);
        if(!persist()){m.ownReaction=previous;m.ownReactionRevision=revision;m.reactionPending.clear();m.reactionPending.addAll(pending);return false;}
        want(c);changed(c,false);kick();return true;
    }
    private ReactionWire.Packet reactionPacket(ChatStore.Contact c,ChatStore.Message m){
        return new ReactionWire.Packet(false,c.isGroup()?c.group.id:"-",c.isGroup()?m.author:"-",c.isGroup()?m.remoteId:m.id,m.ownReactionRevision,m.ownReaction);
    }
    private void reactionFrame(Session session,String frame){
        if(!session.link.peer.reactionV16||!valid(session))return;
        try{
            ReactionWire.Packet p=ReactionWire.parse(frame);ChatStore.Contact c=p.group.equals("-")?session.contact:group(p.group);
            if(c==null||(!c.isGroup()?(c.groupOnly||!"-".equals(c.inviteCap)):(!canGroupData(c,session.contact)||c.group.member(p.author)==null)))return;
            String id=c.isGroup()&&!p.author.equals(me.code)?GroupWire.localId(c.group.id,p.author,p.id):p.id;
            ChatStore.Message m=groupMessage(c,id);
            if(m==null||m.revocation!=DeleteWire.NONE){if(!p.ack&&(c.deletedIds.contains(id)||c.revokedIds.contains(id)||m!=null))session.send(p.receipt().frame());return;}
            if(c.isGroup()&&(!m.author.equals(p.author)||!m.remoteId.equals(p.id)))return;
            String peer=session.contact.code;session.lastUseful=SystemClock.elapsedRealtime();
            if(p.ack){
                if(m.ownReactionRevision==p.state.revision&&m.ownReaction==p.state.emoji&&m.reactionPending.remove(peer)){
                    if(!persist())m.reactionPending.add(peer);else changed(c,false);
                }return;
            }
            ReactionWire.State old=m.reactions.get(peer);
            if(!p.state.newerThan(old)){session.send(p.receipt().frame());return;}
            if(old==null&&m.reactions.size()>=4096)return;
            m.reactions.put(peer,p.state);
            if(!persist()){if(old==null)m.reactions.remove(peer);else m.reactions.put(peer,old);return;}
            session.send(p.receipt().frame());changed(c,false);
        }catch(Exception ignored){}
    }
    boolean queueText(ChatStore.Contact c,String text){
        if(c==null||store.find(c.code)!=c||c.groupOnly||c.isGroup()&&c.groupState!=GroupWire.ACTIVE||text.isEmpty()||c.messages.size()>=2000||SignalCrypto.bytes(text).length>4096){error("Messaggio non valido o limite conversazione raggiunto.");return false;}
        ChatStore.Message m=new ChatStore.Message(UUID.randomUUID().toString(),text,true,false,System.currentTimeMillis());
        if(c.isGroup()){m.author=me.code;m.remoteId=m.id;}
        if(!append(c,m))return false;want(c);changed(c,false);kick();return true;
    }
    /** Main-thread all-or-nothing share commit. Staged encrypted blobs are owned by the caller until success. */
    boolean queueShared(ChatStore.Contact c,List<String> texts,List<ShareRules.Attachment> files){
        if(backupBusy||c==null||store.find(c.code)!=c||c.groupOnly||c.isGroup()&&c.groupState!=GroupWire.ACTIVE||!ShareRules.capacity(c.messages.size(),texts.size(),files.size()))return false;
        ArrayList<ChatStore.Message> batch=new ArrayList<>();
        for(String t:texts){if(t==null||t.isEmpty()||SignalCrypto.bytes(t).length>ShareRules.FRAME_TEXT)return false;batch.add(new ChatStore.Message(UUID.randomUUID().toString(),t,true,false,System.currentTimeMillis()));}
        for(ShareRules.Attachment f:files)batch.add(attachmentMessage(UUID.randomUUID().toString(),f.kind,f.name,f.mime,f.meta,true));
        if(c.isGroup())for(ChatStore.Message m:batch){m.author=me.code;m.remoteId=m.id;}
        boolean visibleBefore=c.chatVisible;c.chatVisible=true;c.messages.addAll(batch);
        if(!persist()){c.messages.removeAll(batch);c.chatVisible=visibleBefore;return false;}
        // Persistence is the ownership boundary. UI/connection failures cannot roll back committed blobs.
        try{want(c);changed(c,false);kick();}catch(RuntimeException ignored){}
        return true;
    }
    private boolean append(ChatStore.Contact c,ChatStore.Message m){
        boolean was=c.chatVisible;int unread=c.unread;c.chatVisible=true;c.messages.add(m);if(!m.out&&!m.seen)c.unread=Math.min(2000,c.unread+1);
        if(!persist()){c.messages.remove(m);c.chatVisible=was;c.unread=unread;return false;}return true;
    }
    public void card(String target,String text){queueText(store.find(target),text);}
    private ChatStore.Message attachmentMessage(String id,String kind,String name,String mime,BlobStore.Meta meta,boolean out){
        ChatStore.Message m=new ChatStore.Message(id,name,out,!out,System.currentTimeMillis());m.kind=kind;m.name=FileWire.safeName(name);m.mime=FileWire.safeMime(mime);m.blob=meta.blob;m.hash=meta.hash;m.size=meta.size;return m;
    }
    public void imported(String t,String purpose,String name,String mime,BlobStore.Meta meta){
        if(purpose.equals("OWN_AVATAR")){
            try{vault.put("own_avatar",SignalCrypto.bytes(meta.blob+":"+meta.size+":"+meta.hash));}
            catch(Exception e){blobs.delete(meta.blob);error("Foto profilo non salvata.");return;}
            BlobStore.Meta old=ownAvatar;ownAvatar=meta;for(Session s:new ArrayList<>(sessions.values()))if(!s.avatarJob.isEmpty())close(s);
            for(ChatStore.Contact c:store.contacts)c.avatarSent="";persist();if(old!=null)blobs.delete(old.blob);changed(null,true);kick();return;
        }
        ChatStore.Contact c=store.find(t);if(c==null||c.groupOnly||c.isGroup()&&c.groupState!=GroupWire.ACTIVE){blobs.delete(meta.blob);return;}
        // A stale picker result from an earlier version cannot change a peer's profile.
        if(purpose.equals("LOCAL_AVATAR")){blobs.delete(meta.blob);return;}
        if(LocationPacket.MIME.equals(mime)&&(!"FILE".equals(purpose)||!validLocation(meta))){blobs.delete(meta.blob);error("Posizione non valida.");return;}
        if(c.messages.size()>=2000){blobs.delete(meta.blob);error("Limite conversazione raggiunto.");return;}
        ChatStore.Message item=attachmentMessage(UUID.randomUUID().toString(),purpose,name,mime,meta,true);if(c.isGroup()){item.author=me.code;item.remoteId=item.id;}
        if(!append(c,item)){blobs.delete(meta.blob);return;}
        want(c);changed(c,false);kick();
    }
    private boolean validLocation(BlobStore.Meta meta){
        try{
            LocationPacket p=LocationPacket.decode(blobs.small(meta,LocationPacket.MAX));
            if(p.image.length>0){
                BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(p.image,0,p.image.length,o);
                if(o.outWidth!=LocationPacket.WIDTH||o.outHeight!=LocationPacket.HEIGHT||!("image/png".equals(o.outMimeType)||"image/jpeg".equals(o.outMimeType)))return false;
            }
            return true;
        }catch(Exception|OutOfMemoryError e){return false;}
    }
    private final class Session implements TransferEngine.Link{
        final ChatStore.Contact contact;final TorTransport.Link link;final TransferEngine transfers;
        final Map<String,Long> inFlight=new HashMap<>(),receiptFlight=new HashMap<>(),revokeFlight=new HashMap<>();long lastPing,lastActivity,lastUseful,localStatusAt=-30000,remoteStatusAt=-1;String lastStatus="";boolean remoteKnown,remoteReceipts,remotePresence,remoteOpen;
        String avatarJob="",avatarJobHash="",groupTransfer="",groupTransferId="";
        boolean remoteActivityAllowed;
        long activityPreferenceAt=-1;
        final Map<String,ActivityWire.Pulse> remoteActivity=new HashMap<>(),advertisedActivity=new HashMap<>();
        boolean allowedActivity(String scope){
            if(scope.equals("-"))return !contact.groupOnly&&"-".equals(contact.inviteCap);
            ChatStore.Contact g=group(scope);return groupCompatible(g)&&canGroupData(g,contact);
        }
        boolean activityRoute(){return allowedActivity("-")||backgroundRoute(contact);}
        void publishActivityPermission(boolean force){
            if(!link.peer.activityV28||!valid(this)||!activityRoute())return;
            long now=SystemClock.elapsedRealtime();if(force||!ActivityWire.fresh(activityPreferenceAt,now,20000)){
                link.activityPermission(shareActivity);activityPreferenceAt=now;
            }
        }
        void publishActivity(long now){
            if(!link.peer.activityV28||!valid(this)||!activityRoute())return;
            publishActivityPermission(false);
            remoteActivity.entrySet().removeIf(e->!e.getValue().active(now)||!allowedActivity(e.getKey()));
            if(!shareActivity||!remoteActivityAllowed){link.clearActivity();advertisedActivity.clear();return;}
            Map<String,Integer> desired=new HashMap<>();
            if(observer!=null&&!visible.isEmpty()){
                ChatStore.Contact c=store.find(visible);
                if(c!=null){String scope=c.isGroup()?c.group.id:"-";
                    if((c.isGroup()||c==contact)&&allowedActivity(scope)){
                        if(recordScope.equals(visible))desired.put(scope,ActivityWire.RECORDING);
                        else if(typingScope.equals(visible)&&ActivityWire.fresh(typedAt,now,ActivityWire.TYPING_TTL))desired.put(scope,ActivityWire.TYPING);
                    }
                }
            }
            String sending=transfers.outgoingId();
            if(!sending.isEmpty()&&!sending.equals(avatarJob)){
                ChatStore.Contact dest=sending.equals(groupTransferId)?store.find(groupTransfer):contact;
                if(dest!=null){String scope=dest.isGroup()?dest.group.id:"-";
                    if(allowedActivity(scope)&&!desired.containsKey(scope))desired.put(scope,ActivityWire.ATTACHMENT);
                }
            }
            for(String scope:new ArrayList<>(advertisedActivity.keySet()))if(!desired.containsKey(scope)){
                if(allowedActivity(scope))link.activityPulse(scope,ActivityWire.NONE,now);
                else link.clearActivity();
                advertisedActivity.remove(scope);
            }
            for(Map.Entry<String,Integer> e:desired.entrySet()){
                ActivityWire.Pulse old=advertisedActivity.get(e.getKey());
                if(old==null||old.due(e.getValue(),now))if(link.activityPulse(e.getKey(),e.getValue(),now))advertisedActivity.put(e.getKey(),new ActivityWire.Pulse(e.getValue(),now));
            }
        }
        void activityFrame(String data){
            if(!link.peer.activityV28||!activityRoute())return;
            if(data.startsWith("Y P ")){
                boolean enabled=data.endsWith("1");if(remoteActivityAllowed==enabled)return;
                remoteActivityAllowed=enabled;
                if(!enabled){remoteActivity.clear();advertisedActivity.clear();link.clearActivity();}
                else publishActivity(SystemClock.elapsedRealtime());
            }else{
                String scope=ActivityWire.scope(data);
                if(!ActivityWire.allowed(shareActivity,remoteActivityAllowed,allowedActivity(scope)))return;
                int kind=ActivityWire.kind(data);long now=SystemClock.elapsedRealtime();ActivityWire.Pulse old=remoteActivity.get(scope);
                if(kind==ActivityWire.NONE){if(remoteActivity.remove(scope)==null)return;}
                else {remoteActivity.put(scope,new ActivityWire.Pulse(kind,now));if(old!=null&&old.kind==kind&&old.active(now))return;}
            }
            if(observer!=null)observer.state();
        }
        final Map<String,Long> introFlight=new HashMap<>();
        final Map<String,Long> lastGroupInvite=new HashMap<>(),lastGroupSync=new HashMap<>(),groupFlight=new HashMap<>();
        final long openedAt=SystemClock.elapsedRealtime();
        final GroupWire.Assembly incomingRoster=new GroupWire.Assembly(),incomingSync=new GroupWire.Assembly();
        GroupWire.Parts rosterPages,syncPages;int rosterIndex,syncIndex;
        boolean paging(){return rosterPages!=null||syncPages!=null;}
        boolean groupCompatible(ChatStore.Contact g){return g!=null&&link.peer.groupV14&&(!g.group.extended||link.peer.groupV15);}
        // At most a few pages each scheduler tick; one active stream per kind
        // prevents control queue overflow and keeps memory bounded.
        void sendPages(ChatStore.Contact g,boolean roster,long now){
            if(!groupCompatible(g)||!g.group.extended)return;
            try{
                GroupWire.Parts pages=roster?rosterPages:syncPages;
                if(pages==null){
                    pages=new GroupWire.Parts(roster?"B":"C",g.group.id,roster?g.group.encoded:groupBundle(g));
                    if(roster){rosterPages=pages;rosterIndex=0;}else{syncPages=pages;syncIndex=0;}
                }
                if(!pages.id.equals(g.group.id))return;
                int index=roster?rosterIndex:syncIndex;
                for(int i=0;i<4&&index<pages.total;i++){if(!send(pages.frame(index)))break;index++;lastUseful=now;}
                if(roster)rosterIndex=index;else syncIndex=index;
                if(index==pages.total){
                    if(roster){rosterPages=null;lastGroupInvite.put(g.group.id,now);}else{syncPages=null;lastGroupSync.put(g.group.id,now);}
                }
            }catch(Exception e){if(roster)rosterPages=null;else syncPages=null;}
        }
        void continuePages(long now){
            if(rosterPages!=null){ChatStore.Contact g=group(rosterPages.id);if(!groupCompatible(g)||!canGroupSync(g,contact)||g.groupState!=GroupWire.ACTIVE||g.memberState(contact.code)!=GroupWire.PENDING)rosterPages=null;else sendPages(g,true,now);}
            if(syncPages!=null){ChatStore.Contact g=group(syncPages.id);if(!groupCompatible(g)||!canGroupSync(g,contact)||g.memberState(contact.code)==GroupWire.DECLINED)syncPages=null;else sendPages(g,false,now);}
        }
        Session(ChatStore.Contact c,TorTransport.Link l){contact=c;link=l;transfers=new TransferEngine(blobs,this);lastUseful=lastActivity=lastPing=SystemClock.elapsedRealtime();}
        boolean busy(){return transfers.busy()||transfers.receiving()||hasPending(contact)||(link.peer.statusV11&&hasReceipts(contact)&&(!remoteKnown||remoteReceipts));}
        public boolean send(String data){
            if(!valid(this))return false;
            String id=data.startsWith("M ")?data.substring(2,38):data.startsWith("F O ")?data.substring(4,40):"";
            ChatStore.Message outgoing=null;
            if(!id.isEmpty())for(ChatStore.Message m:contact.messages)if(m.out&&m.id.equals(id)){
                outgoing=m;
                if(!m.deliveryAttempted){m.deliveryAttempted=true;if(!persist()){m.deliveryAttempted=false;return false;}}
                break;
            }
            if(!link.send(data))return false;
            if(outgoing!=null&&!outgoing.sent){outgoing.sent=true;if(!persist())outgoing.sent=false;else changed(contact,false);}
            return true;
        }
        void publishState(boolean force){
            if(!link.peer.statusV11||!valid(this))return;
            long now=SystemClock.elapsedRealtime();String state=StatusWire.state(readReceipts,shareOnline&&!contact.groupOnly&&"-".equals(contact.inviteCap),observer!=null);
            if(force||!state.equals(lastStatus)||now-localStatusAt>=20000){link.discardQueuedStatus();if(link.send(state)){lastStatus=state;localStatusAt=now;}}
        }
        void statusFrame(String data){
            if(!link.peer.statusV11)return;
            if(data.startsWith("S ")){
                remoteKnown=true;remoteReceipts=data.charAt(2)=='1';remotePresence=data.charAt(4)=='1';remoteOpen=data.charAt(6)=='1';remoteStatusAt=SystemClock.elapsedRealtime();
                if(!remoteReceipts){link.discardQueuedReceipts();discardReceipts(contact);for(ChatStore.Contact g:groups())if(rosterRoute(g,contact)){ArrayList<ChatStore.Message> old=new ArrayList<>();for(ChatStore.Message m:g.messages)if(m.receiptPending&&m.author.equals(contact.code)){m.receiptPending=false;old.add(m);}if(!old.isEmpty()&&!persist())for(ChatStore.Message m:old)m.receiptPending=true;}}
                changedState();return;
            }
            if(contact.groupOnly||!"-".equals(contact.inviteCap))return;String id=data.substring(2);
            if(data.startsWith("R ")){
                if(!StatusWire.canShareReceipt(readReceipts,remoteKnown,remoteReceipts))return;
                for(ChatStore.Message m:contact.messages)if(m.out&&m.revocation==DeleteWire.NONE&&m.id.equals(id)&&m.delivered){
                    if(!m.remoteRead){m.remoteRead=true;if(!persist()){m.remoteRead=false;return;}changed(contact,false);}
                    send("Q "+id);return;
                }
            }else if(data.startsWith("Q ")){
                for(ChatStore.Message m:contact.messages)if(!m.out&&m.id.equals(id)&&m.receiptPending){m.receiptPending=false;if(!persist())m.receiptPending=true;else {receiptFlight.remove(id);lastUseful=SystemClock.elapsedRealtime();}return;}
            }
        }
        void flushReceipts(long now){
            if(!link.peer.statusV11||!StatusWire.canShareReceipt(readReceipts,remoteKnown,remoteReceipts))return;int n=0;
            for(ChatStore.Message m:contact.messages)if(!m.out&&m.receiptPending&&now-receiptFlight.getOrDefault(m.id,-20000L)>=15000){
                if(!send("R "+m.id))break;receiptFlight.put(m.id,now);if(++n>=4)break;
            }
        }
        void revokeFrame(String data){
            if(!link.peer.deleteV13||contact.groupOnly||!"-".equals(contact.inviteCap))return;
            String id=data.substring(2);
            if(data.startsWith("H ")){
                if(!contact.pendingRevokes.contains(id))return;ChatStore.Message tomb=null;
                for(ChatStore.Message m:contact.messages)if(m.out&&m.id.equals(id)&&m.revocation!=DeleteWire.NONE){tomb=m;break;}
                int before=tomb==null?0:tomb.revocation;
                LinkedHashSet<String> old=new LinkedHashSet<>(contact.pendingRevokes);contact.pendingRevokes.remove(id);if(tomb!=null)tomb.revocation=DeleteWire.CONFIRMED;
                if(!persist()){contact.pendingRevokes.clear();contact.pendingRevokes.addAll(old);if(tomb!=null)tomb.revocation=before;return;}
                revokeFlight.remove(id);lastUseful=SystemClock.elapsedRealtime();changed(contact,false);return;
            }
            ChatStore.Message original=null;int index=-1;
            for(int i=0;i<contact.messages.size();i++){ChatStore.Message m=contact.messages.get(i);if(m.id.equals(id)){original=m;index=i;break;}}
            if(!DeleteWire.permits(original!=null,original!=null&&original.out))return;
            if(contact.revokedIds.contains(id)){transfers.cancelIncoming(id);send(DeleteWire.ack(id));return;}
            // Never silently evict confirmed remote revocations; refuse new ones at the hard quota.
            if(contact.revokedIds.size()>=DeleteWire.MAX_REVOKED)return;
            int unread=contact.unread;contact.revokedIds.add(id);
            if(original!=null)contact.messages.set(index,ChatStore.Message.tombstone(original,DeleteWire.CONFIRMED));updateUnread(contact);
            if(!persist()){contact.revokedIds.remove(id);contact.unread=unread;if(original!=null)contact.messages.set(index,original);return;}
            transfers.cancelIncoming(id);link.discardMessage(id);receiptFlight.remove(id);
            if(original!=null){removed(original);notifyUnread(contact);changed(contact,false);}
            lastUseful=SystemClock.elapsedRealtime();send(DeleteWire.ack(id));
        }
        void flushRevokes(long now){
            if(contact.pendingRevokes.isEmpty())return;
            if(!link.peer.deleteV13){if(!contact.revokeBlocked)revokeCapability(contact,false);return;}
            if(contact.revokeBlocked)revokeCapability(contact,true);
            int n=0;for(String id:contact.pendingRevokes)if(now-revokeFlight.getOrDefault(id,-15000L)>=15000){
                if(!send(DeleteWire.request(id)))break;revokeFlight.put(id,now);if(++n>=4)break;
            }
        }
        void cancelGroupMessage(ChatStore.Contact g,ChatStore.Message m){
            if(!rosterRoute(g,contact)||!m.out&&!m.author.equals(contact.code))return;String wire=m.out?m.id:m.remoteId;if(wire.isEmpty())return;
            if(m.out&&groupTransfer.equals(g.code)&&groupTransferId.equals(wire)){transfers.cancelOutgoing(wire);groupTransfer=groupTransferId="";}
            if(!m.out&&m.author.equals(contact.code))transfers.cancelIncoming(wire,g.group.id);
            link.discardGroupMessage(g.group.id,wire);groupFlight.remove(g.code+":"+wire);
        }
        void cancelGroup(ChatStore.Contact g){
            if(!rosterRoute(g,contact))return;if(groupTransfer.equals(g.code)){transfers.cancelOutgoing(groupTransferId);link.discardGroupMessage(g.group.id,groupTransferId);groupTransfer=groupTransferId="";}
            transfers.cancelIncomingGroup(g.group.id);link.discardGroup(g.group.id);if(rosterPages!=null&&rosterPages.id.equals(g.group.id))rosterPages=null;if(syncPages!=null&&syncPages.id.equals(g.group.id))syncPages=null;
        }
        void mergeGroupSync(ChatStore.Contact g,String bundle)throws Exception{
                    if(g.groupState==GroupWire.PENDING&&!contact.code.equals(g.group.owner))return;
                    LinkedHashMap<String,String> before=new LinkedHashMap<>(g.groupDecisions),after=new LinkedHashMap<>(before);
                    for(String decision:GroupWire.unpack(bundle)){
                        String member=GroupWire.validateDecision(g.group,decision);int next=GroupWire.decisionState(decision);
                        if(member.equals(me.code))continue;
                        if(GroupWire.mayMerge(GroupWire.decisionState(after.get(member)),next))after.put(member,decision);
                    }
                    if(!after.equals(before)){
                        g.groupDecisions.clear();g.groupDecisions.putAll(after);g.invalidateGroupSync();
                        for(ChatStore.Message m:g.messages)if(m.out&&m.revocation==DeleteWire.NONE)groupAggregate(g,m);
                        if(!persist()){g.groupDecisions.clear();g.groupDecisions.putAll(before);g.invalidateGroupSync();for(ChatStore.Message m:g.messages)if(m.out&&m.revocation==DeleteWire.NONE)groupAggregate(g,m);return;}
                        changed(g,false);
                        for(String member:after.keySet())if(GroupWire.decisionState(after.get(member))==GroupWire.DECLINED){Session other=sessions.get(member);if(other!=null)other.cancelGroup(g);}
                    }
                    send(GroupWire.syncAck(g.group.id,GroupWire.digest(bundle)));lastUseful=SystemClock.elapsedRealtime();return;
        }
        void groupFrame(String data){
            if(!link.peer.groupV14)return;
            try{
                if(GroupWire.partControl(data)){
                    if(!link.peer.groupV15)return;
                    GroupWire.Part part=GroupWire.Part.parse(data);
                    if(part.type.equals("B")){
                        if(contact.groupOnly||!"-".equals(contact.inviteCap))return;
                        ChatStore.Contact old=group(part.id);
                        if(old!=null){if(old.group.hash.equals(part.hash)&&old.group.owner.equals(contact.code)&&old.groupState!=GroupWire.PENDING)lastGroupSync.remove(part.id);return;}
                        String roster=incomingRoster.add(part);if(roster!=null){GroupWire.Roster parsed=GroupWire.parse(roster);if(parsed.extended&&parsed.id.equals(part.id))groupInvite(this,roster);}
                    }else{
                        ChatStore.Contact g=group(part.id);if(!groupCompatible(g)||!g.group.extended||!rosterRoute(g,contact)||g.groupState==GroupWire.PENDING&&!contact.code.equals(g.group.owner))return;
                        String bundle=incomingSync.add(part);if(bundle!=null)mergeGroupSync(g,bundle);
                    }
                    return;
                }
                String[] parts=data.split(" ",5);String op=parts[1];
                if(op.equals("I")){GroupWire.Roster legacy=GroupWire.parse(parts[2]);if(!legacy.extended)groupInvite(this,parts[2]);return;}
                ChatStore.Contact g=group(parts[2]);if(!groupCompatible(g)||!rosterRoute(g,contact))return;
                if(op.equals("S")){if(!g.group.extended)mergeGroupSync(g,parts[3]);return;}
                if(op.equals("Y")){
                    if(!canGroupSync(g,contact)||!parts[3].equals(groupDigest(g)))return;
                    String before=g.groupSyncAcks.put(contact.code,parts[3]);if(!persist()){if(before==null)g.groupSyncAcks.remove(contact.code);else g.groupSyncAcks.put(contact.code,before);}else lastUseful=SystemClock.elapsedRealtime();return;
                }
                if(!canGroupData(g,contact))return;
                String mid=parts[3];ChatStore.Message m=groupMessage(g,mid);
                switch(op){
                    case "T":
                        ChatStore.Message msg=new ChatStore.Message(mid,parts[4],false,true,System.currentTimeMillis());
                        if(groupReceive(g,contact,msg,mid)){send(GroupWire.command("K",g.group.id,mid));lastUseful=SystemClock.elapsedRealtime();}break;
                    case "K":
                        if(m!=null&&m.out&&!m.attachment()){groupDelivered(g,m,contact.code,true);groupFlight.remove(g.code+":"+mid);lastUseful=SystemClock.elapsedRealtime();}break;
                    case "R":
                        if(m!=null&&m.out&&m.revocation==DeleteWire.NONE&&m.groupDelivered.contains(contact.code)&&StatusWire.canShareReceipt(readReceipts,remoteKnown,remoteReceipts)){
                            if(!m.groupRead.contains(contact.code)){m.groupRead.add(contact.code);groupAggregate(g,m);if(!persist()){m.groupRead.remove(contact.code);groupAggregate(g,m);return;}changed(g,false);}
                            send(GroupWire.command("Q",g.group.id,mid));}
                        break;
                    case "Q":
                        ChatStore.Message incoming=groupMessage(g,GroupWire.localId(g.group.id,contact.code,mid));if(incoming!=null&&!incoming.out&&incoming.receiptPending&&contact.code.equals(incoming.author)){
                            incoming.receiptPending=false;if(!persist())incoming.receiptPending=true;else{groupFlight.remove("R:"+g.code+":"+mid);lastUseful=SystemClock.elapsedRealtime();}}
                        break;
                    case "D":groupRevoked(this,g,mid);break;
                    case "H":
                        LinkedHashSet<String> targets=g.groupRevokes.get(mid);if(targets==null||!targets.contains(contact.code))break;
                        LinkedHashSet<String> old=new LinkedHashSet<>(targets);targets.remove(contact.code);int prior=m==null?0:m.revocation;
                        if(targets.isEmpty()){g.groupRevokes.remove(mid);if(m!=null&&m.out)m.revocation=DeleteWire.CONFIRMED;}
                        if(!persist()){g.groupRevokes.put(mid,old);if(m!=null)m.revocation=prior;}else{groupFlight.remove("D:"+g.code+":"+mid);lastUseful=SystemClock.elapsedRealtime();changed(g,false);}break;
                }
            }catch(Exception ignored){}
        }
        void flushGroups(long now){
            if(!link.peer.groupV14)return;int budget=0;continuePages(now);
            for(ChatStore.Contact g:groups()){
                if(!groupCompatible(g)||!canGroupSync(g,contact)||g.memberState(contact.code)==GroupWire.DECLINED)continue;
                if(g.group.owner.equals(me.code)&&g.groupState==GroupWire.ACTIVE&&g.memberState(contact.code)==GroupWire.PENDING&&now-lastGroupInvite.getOrDefault(g.group.id,-20000L)>=20000){
                    if(g.group.extended){if(rosterPages==null)sendPages(g,true,now);}else if(send(GroupWire.invite(g.group)))lastGroupInvite.put(g.group.id,now);
                }
                String digest=groupDigest(g);
                if(!digest.equals(g.groupSyncAcks.get(contact.code))&&now-lastGroupSync.getOrDefault(g.group.id,-15000L)>=15000){
                    if(g.group.extended){if(syncPages==null&&rosterPages==null)sendPages(g,false,now);}else if(send(GroupWire.sync(g.group,groupBundle(g))))lastGroupSync.put(g.group.id,now);
                }
                if(!canGroupData(g,contact))continue;
                for(Map.Entry<String,LinkedHashSet<String>> e:g.groupRevokes.entrySet())if(e.getValue().contains(contact.code)){
                    String key="D:"+g.code+":"+e.getKey();if(now-groupFlight.getOrDefault(key,-15000L)>=15000&&send(GroupWire.command("D",g.group.id,e.getKey()))){groupFlight.put(key,now);if(++budget>=8)return;}
                }
                for(ChatStore.Message m:g.messages){
                    if(m.out&&m.revocation==DeleteWire.NONE&&!m.attachment()&&!m.groupDelivered.contains(contact.code)&&!m.groupFailed.contains(contact.code)){
                        String key=g.code+":"+m.id;if(now-groupFlight.getOrDefault(key,-15000L)>=15000&&groupAttempt(g,m,contact.code)&&send(GroupWire.text(g.group.id,m.id,m.text))){groupFlight.put(key,now);if(++budget>=8)return;}
                    }else if(!m.out&&m.receiptPending&&m.author.equals(contact.code)&&StatusWire.canShareReceipt(readReceipts,remoteKnown,remoteReceipts)){
                        String key="R:"+g.code+":"+m.remoteId;if(now-groupFlight.getOrDefault(key,-15000L)>=15000&&send(GroupWire.command("R",g.group.id,m.remoteId))){groupFlight.put(key,now);if(++budget>=8)return;}
                    }
                }
            }
        }
        boolean startGroupTransfer(){
            if(!link.peer.groupV14)return false;
            for(ChatStore.Contact g:groups())if(groupCompatible(g)&&canGroupData(g,contact))for(ChatStore.Message m:g.messages)if(m.out&&m.revocation==DeleteWire.NONE&&m.attachment()&&!m.groupDelivered.contains(contact.code)&&!m.groupFailed.contains(contact.code)){
                try{if(!prepareMedia(g,m))continue;if(!groupAttempt(g,m,contact.code))return false;groupTransfer=g.code;groupTransferId=m.id;lastUseful=SystemClock.elapsedRealtime();transfers.start(new TransferEngine.Job(m.id,m.kind,m.name,m.mime,m.meta(),g.group.id));return true;}catch(Exception e){groupTransfer=groupTransferId="";groupDelivered(g,m,contact.code,false);}
            }return false;
        }
        final LinkedHashMap<String,Long> reactionFlight=new LinkedHashMap<>();
        void flushReactions(long now){
            if(!link.peer.reactionV16)return;int n=0;
            ArrayList<ChatStore.Contact> destinations=new ArrayList<>(groups());if(!contact.groupOnly&&"-".equals(contact.inviteCap))destinations.add(contact);
            for(ChatStore.Contact c:destinations){if(c.isGroup()&&!canGroupData(c,contact))continue;for(ChatStore.Message m:c.messages){
                if(m.revocation!=DeleteWire.NONE||m.ownReactionRevision<1||!m.reactionPending.contains(contact.code))continue;
                if(m.out&&(!c.isGroup()&&!m.delivered||c.isGroup()&&!m.groupDelivered.contains(contact.code)))continue;
                String key=c.code+":"+m.id+":"+m.ownReactionRevision;
                if(now-reactionFlight.getOrDefault(key,-10000L)<10000)continue;
                if(send(reactionPacket(c,m).frame())){reactionFlight.put(key,now);if(reactionFlight.size()>512)reactionFlight.remove(reactionFlight.keySet().iterator().next());if(++n>=4)return;}
            }}
        }
        void callFrame(String data){
            try{
                if(data.startsWith("PART:")){
                    String rest=data.substring(5);
                    int c1=rest.indexOf(':'),c2=rest.indexOf(':',c1+1),c3=rest.indexOf(':',c2+1);
                    int idx=Integer.parseInt(rest.substring(0,c1)),total=Integer.parseInt(rest.substring(c1+1,c2));
                    String payload=rest.substring(c3+1);
                    String key=contact.code+"_csig";
                    String[] parts=partBuffers.get(key);
                    if(parts==null||parts.length!=total){parts=new String[total];partBuffers.put(key,parts);}
                    parts[idx-1]=payload;
                    for(String p:parts)if(p==null)return;
                    StringBuilder sb=new StringBuilder();for(String p:parts)sb.append(p);
                    partBuffers.remove(key);
                    String reassembled=sb.toString();
                    if(reassembled.startsWith("CSIG:"))callFrame(reassembled.substring(5));
                    return;
                }
                if(data.startsWith("OFFER:")){
                    String[]parts=data.split(":",3);
                    boolean vid="1".equals(parts[1]);
                    String sdp=CallManager.decompressSdp(parts[2]);
                    String offerData=vid?"1 "+sdp:"0 "+sdp;
                    if(callManager!=null){callManager.handleOffer(offerData);callSession=Session.this;}
                    else{initCallManager();callManager.contactCode=contact.code;callSession=Session.this;callManager.handleOffer(offerData);}
                    return;
                }
                if(data.startsWith("ANSWER:")){
                    String[]parts=data.split(":",3);
                    boolean vid="1".equals(parts[1]);
                    String sdp=CallManager.decompressSdp(parts[2]);
                    if(callManager!=null)callManager.handleAnswer(vid?"1 "+sdp:"0 "+sdp);
                    return;
                }
                if(data.startsWith("ICE:")){
                    String rest=data.substring(4);// idx:mid:sdp
                    int c1=rest.indexOf(':');int c2=rest.indexOf(':',c1+1);
                    String idx=rest.substring(0,c1),mid=rest.substring(c1+1,c2),sdp=rest.substring(c2+1);
                    if(callManager!=null)callManager.handleIce(idx+" "+mid+" "+sdp);
                    return;
                }
                if(data.startsWith("AUDIO:")){if(callManager!=null)callManager.handleAudio(data.substring(6));return;}
                if(data.startsWith("DIRECT:")){if(callManager!=null)callManager.handleDirect(data.substring(7));return;}
                if(data.equals("END")){if(callManager!=null)callManager.handleEnd();return;}
                if(data.equals("BUSY")){if(callManager!=null)callManager.handleBusy();return;}
            }catch(Exception e){android.util.Log.e("YapOn","callFrame error",e);}
        }
        void frame(String data){
            if(data.startsWith("M ")&&data.length()>39&&data.substring(39).startsWith("CSIG:")){callFrame(data.substring(44));return;}
            if(ActivityWire.control(data)){activityFrame(data);return;}
            if(ReactionWire.control(data)){lastActivity=SystemClock.elapsedRealtime();reactionFrame(this,data);return;}
            if(IntroWire.control(data)){lastActivity=SystemClock.elapsedRealtime();introFrame(this,data);flush();return;}
            if(GroupWire.isControl(data)){lastActivity=SystemClock.elapsedRealtime();groupFrame(data);flush();return;}
            if(DeleteWire.isControl(data)){lastActivity=SystemClock.elapsedRealtime();revokeFrame(data);return;}
            if(StatusWire.isControl(data)){statusFrame(data);return;}
            lastActivity=SystemClock.elapsedRealtime();
            if(data.startsWith("F ")){transfers.frame(data);if(data.startsWith("F K ")||data.startsWith("F N ")||data.startsWith("F E "))flush();return;}
            if(contact.groupOnly||!"-".equals(contact.inviteCap))return;
            if(data.startsWith("A ")){ack(data.substring(2));return;}
            if(data.startsWith("M ")){String id=data.substring(2,38);if(receiveText(id,data.substring(39)))send("A "+id);}
            flush();
        }
        boolean receiveText(String id,String text){
            if(SignalCrypto.bytes(text).length>4096)return false;
            if(contact.deletedIds.contains(id)||contact.revokedIds.contains(id))return true;
            for(ChatStore.Message m:contact.messages)if(m.id.equals(id))return !m.out;
            if(contact.messages.size()>=2000)return false;
            if(!append(contact,new ChatStore.Message(id,screenText(text),false,true,System.currentTimeMillis())))return false;lastUseful=SystemClock.elapsedRealtime();incoming(contact);return true;
        }
        void ack(String id){for(ChatStore.Message m:contact.messages)if(m.out&&m.id.equals(id)&&!m.delivered&&!m.attachment()){m.delivered=true;m.sent=true;if(!persist())m.delivered=false;else {inFlight.remove(id);lastUseful=SystemClock.elapsedRealtime();}changed(contact,false);break;}}
        void flush(){
            if(!valid(this)||!link.alive())return;long now=SystemClock.elapsedRealtime();flushReactions(now);flushIntros(this,now);flushGroups(now);if(!contact.groupOnly&&"-".equals(contact.inviteCap))flushRevokes(now);if(contact.groupOnly||!"-".equals(contact.inviteCap)){startTransfer();return;}int sent=0;flushReceipts(now);
            for(ChatStore.Message m:contact.messages){if(!m.out||m.revocation!=DeleteWire.NONE||m.delivered||m.attachment()||m.declined||now-inFlight.getOrDefault(m.id,-15000L)<15000)continue;
                if(send("M "+m.id+" "+m.text)){inFlight.put(m.id,now);lastActivity=now;if(++sent>=4)break;}else break;}
            startTransfer();
        }
        void startTransfer(){
            if(transfers.busy())return;
            if(startGroupTransfer()||contact.groupOnly||!"-".equals(contact.inviteCap))return;
            for(ChatStore.Message m:contact.messages)if(m.out&&m.revocation==DeleteWire.NONE&&m.attachment()&&!m.delivered&&!m.declined){try{if(!prepareMedia(contact,m))continue;lastUseful=SystemClock.elapsedRealtime();transfers.start(new TransferEngine.Job(m.id,m.kind,m.name,m.mime,m.meta()));return;}catch(Exception e){m.declined=true;if(!persist()){m.declined=false;return;}}}
            if(shareAvatar&&ownAvatar!=null&&!ownAvatar.hash.equals(contact.avatarSent)){lastUseful=SystemClock.elapsedRealtime();avatarJob=UUID.randomUUID().toString();avatarJobHash=ownAvatar.hash;transfers.start(new TransferEngine.Job(avatarJob,"AVATAR","avatar.jpg","image/jpeg",ownAvatar));}
        }
        public boolean canOffer(FileWire f){return valid(this)&&!quarantine.contains(contact.code,f)&&(f.group.isEmpty()?!contact.groupOnly&&"-".equals(contact.inviteCap):groupCompatible(group(f.group))&&canGroupData(group(f.group),contact));}
        public boolean alreadyReceived(FileWire f){return f.group.isEmpty()?alreadyDirect(f.id):canGroupData(group(f.group),contact)&&groupSeen(group(f.group),contact,f.id);}
        public void offered(FileWire f,Runnable accept,Runnable decline){
            ChatStore.Contact dest=f.group.isEmpty()?contact:group(f.group);if(canOffer(f)&&dest!=null&&dest.messages.size()<2000)accept.run();else decline.run();
        }
        private boolean alreadyDirect(String id){if(contact.groupOnly||!"-".equals(contact.inviteCap))return false;if(contact.deletedIds.contains(id)||contact.revokedIds.contains(id))return true;for(ChatStore.Message m:contact.messages)if(!m.out&&m.id.equals(id))return true;return false;}
        public boolean alreadyReceived(String id){return alreadyDirect(id);}
        public void inspect(FileWire f,BlobStore.Meta meta,java.util.function.Consumer<DeepScanner.Result> done){
            protection.inspect(blobs,f,meta,done,ChatRuntime.this::changedState);
        }
        public boolean quarantined(FileWire f,BlobStore.Meta meta,DeepScanner.Result result){
            if(!canOffer(f))return false;
            boolean retained=quarantine.add(contact.code,f,meta,result);
            protection.blocked();notices.security();changedState();
            if(observer!=null)observer.error(retained?"Allegato isolato nella quarantena antivirus.":"Allegato bloccato ed eliminato (quarantena non disponibile).");
            return retained;
        }
        public boolean received(FileWire f,BlobStore.Meta meta){
            if(!canOffer(f))return false;
            if(!f.group.isEmpty()){
                ChatStore.Contact g=group(f.group);if(groupSeen(g,contact,f.id))return false;
                if(f.kind.equals("PHOTO")){try{byte[] first=blobs.read(meta,0);if(first.length<3||(first[0]&255)!=255||(first[1]&255)!=216||(first[2]&255)!=255)return false;}catch(Exception e){return false;}}
                if(LocationPacket.MIME.equals(f.mime)&&!validLocation(meta))return false;
                return groupReceive(g,contact,attachmentMessage(f.id,f.kind,f.name,f.mime,meta,false),f.id);
            }
            if(contact.deletedIds.contains(f.id)||contact.revokedIds.contains(f.id))return false;ChatStore.Contact c=contact;
            if(f.kind.equals("AVATAR")){
                try{byte[] bytes=blobs.small(meta,FileWire.AVATAR_LIMIT);BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);if(o.outWidth<=0||o.outHeight<=0||o.outWidth>512||o.outHeight>512||!"image/jpeg".equals(o.outMimeType))return false;}catch(Exception e){return false;}
                String old=c.avatar,oldHash=c.avatarHash;long oldSize=c.avatarSize;LinkedHashSet<String> ids=new LinkedHashSet<>(c.deletedIds);c.avatar=meta.blob;c.avatarHash=meta.hash;c.avatarSize=meta.size;c.deletedIds.add(f.id);while(c.deletedIds.size()>2000)c.deletedIds.remove(c.deletedIds.iterator().next());
                if(!persist()){c.avatar=old;c.avatarHash=oldHash;c.avatarSize=oldSize;c.deletedIds.clear();c.deletedIds.addAll(ids);return false;}blobs.delete(old);changed(c,true);return true;
            }
            if(c.messages.size()>=2000)return false;for(ChatStore.Message old:c.messages)if(old.id.equals(f.id))return false;
            if(f.kind.equals("PHOTO")){try{byte[] first=blobs.read(meta,0);if(first.length<3||(first[0]&255)!=255||(first[1]&255)!=216||(first[2]&255)!=255)return false;}catch(Exception e){return false;}}
            if(LocationPacket.MIME.equals(f.mime)&&(!"FILE".equals(f.kind)||!validLocation(meta)))return false;
            if(!append(c,attachmentMessage(f.id,f.kind,f.name,f.mime,meta,false)))return false;incoming(c);return true;
        }
        public void finished(String id,boolean ok){
            transferProgress.remove(id);lastUseful=SystemClock.elapsedRealtime();
            if(id.equals(groupTransferId)){ChatStore.Contact g=store.find(groupTransfer);groupTransfer=groupTransferId="";ChatStore.Message m=groupMessage(g,id);if(m!=null){groupDelivered(g,m,contact.code,ok);if(!reading(g)&&(m.delivered||m.declined))transferNotice(g.code,m.delivered);}return;}
            if(id.equals(avatarJob)){if(ok){String old=contact.avatarSent;contact.avatarSent=avatarJobHash;if(!persist())contact.avatarSent=old;}avatarJob=avatarJobHash="";return;}
            for(ChatStore.Message m:contact.messages)if(m.out&&m.attachment()&&m.id.equals(id)){m.delivered=ok;if(ok)m.sent=true;m.declined=!ok;if(!persist()){m.delivered=false;m.declined=false;}else if(!reading(contact))transferNotice(contact.code,ok);break;}changed(contact,false);
        }
        long lastUiProgress;
        public void progress(String id,long done,long total){lastActivity=SystemClock.elapsedRealtime();if(!id.equals(transfers.outgoingId())){lastUseful=lastActivity;return;}if(done>transferProgress.getOrDefault(id,-1L))lastUseful=lastActivity;transferProgress.put(id,done);if(observer!=null&&(done==total||lastActivity-lastUiProgress>=125)){lastUiProgress=lastActivity;observer.progress(id,done,total);}}
    }
}
