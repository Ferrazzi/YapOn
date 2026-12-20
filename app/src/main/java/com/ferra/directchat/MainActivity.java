package com.ferra.directchat;

import android.app.*;
import android.content.*;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.content.res.Configuration;
import android.graphics.*;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import java.io.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;
import java.text.SimpleDateFormat;

public final class MainActivity extends Activity {
    private final Handler timer=new Handler(Looper.getMainLooper());
    private ChatRuntime runtime;private Vault vault;private SignalCrypto me;private ChatStore store;
    private ChatStore.Contact displayed;
    private boolean running,resumed,profileDialogShowing,updateChecked;
    private YapOnMenu actionMenu;private AlertDialog requestDialog;private File qrCapture;private static final int QR_IMAGE=607,QR_CAMERA=608,GALLERY_PERMISSION=609,NOTIFICATION_PERMISSION=610,AV_IMPORT=613,SETUP_NOTIFICATIONS=620,SETUP_MIC=621,SETUP_GALLERY=622,SETUP_LOCATION=623,RINGTONE_APP=640,RINGTONE_CONTACT=641;
    private SetupWizard setup;private boolean setupReview,setupSaving,setupPermissionPending,setupChosen,wizardRestoring;private String wizardRestoreError;private EditText setupName;
    private static final String[] SETUP_TITLES={"Il tuo profilo","Antivirus locale","La tua privacy","Permessi Android","Connettiti in privato"};
    private EditText shortCodeInput;private String shortCodeDraft="";
    private AttachmentGallery attachmentGallery;private boolean galleryPermissionPending;
    private int screen=0,previousScreen=0,settingsReturn=0,introReturn=0;
    private static final int CHATS=0, CONTACTS=1, PROFILE=2, ADD=3, PRIVACY=4, PROTECTION=5, QUARANTINE=6, SETTINGS=7, NOTIFICATIONS=8, NETWORK=9, MAPS=10, PERMISSIONS=11, ABOUT=12, INTRODUCTIONS=13, OUTBOX=14, BACKUP=15, CALLS=16;
    private static final int BACKUP_CREATE=630,BACKUP_OPEN=631,WALLPAPER_IMAGE=650;
    private ProgressBar backupBar;private TextView backupLabel,backupInfo;private View backupActions;
    private int outboxReturn=CHATS,outboxLimit=100;
    private LinearLayout outboxRows;private TextView outboxBadge;
    private final Runnable outboxRefresh=()->{if(resumed&&screen==OUTBOX&&outboxRows!=null)fillOutbox();};
    private boolean night;
    private int headerColor,mint,violet,warning,danger;
    private ImageView profileQr;
    private TextView profileQrHint;
    private String qrIdentity="";
    private TextView connectionChip,requestBadge,introBadge;
    private ScrollView introScroll;
    private final Runnable introRefresh=()->{if(resumed&&screen==INTRODUCTIONS&&this.picker==null&&introScroll!=null)fillIntroductions();};
    private ChatStore.Contact ringtoneContact;
    private final Map<String,String> drafts=new HashMap<>();
    private String composerContact="",playingMessage="";
    private final Map<String,Glyph> playButtons=new HashMap<>();
    private final Map<String,WaveformSeekBar> playBars=new HashMap<>();
    private final Map<String,TextView> speedButtons=new HashMap<>();
    private final Map<String,ChatStore.Message> audioMessages=new HashMap<>();
    private final Map<String,AudioWaveform.Result> audioAnalysis=new LinkedHashMap<String,AudioWaveform.Result>(16,.75f,true){protected boolean removeEldestEntry(Map.Entry<String,AudioWaveform.Result> e){return size()>64;}};
    private final Set<String> audioJobs=new HashSet<>(),seeking=new HashSet<>();
    private final java.util.concurrent.ThreadPoolExecutor audioWorker=new java.util.concurrent.ThreadPoolExecutor(1,1,0,java.util.concurrent.TimeUnit.SECONDS,new java.util.concurrent.ArrayBlockingQueue<>(8));
    private final Map<String,View> messageViews=new LinkedHashMap<>();
    private final Map<String,TextView> onlineLabels=new HashMap<>();
    private int historyLimit=250;private String notificationMessage="",lastRenderedMessage="";
    private boolean pendingLatest,historyScrollTop;private int messageRenderGeneration;
    private final Runnable visibleScan=this::scanVisibleMessages;
    private final Map<String,TextView> playLabels=new HashMap<>();
    private final Map<String,String> playDefaultLabels=new HashMap<>();
    private final Runnable audioTick=new Runnable(){public void run(){if(!running)return;updateAudioUi();if(!playingMessage.isEmpty())timer.postDelayed(this,250);}};
    private LinearLayout root,body,messageList,normalChatHeader,selectionHeader;
    private final LinkedHashSet<String> selectedIds=new LinkedHashSet<>();
    private ScrollView messageScroll;
    private TextView statusView,nodeView,chatTitle,protectionStatus,quarantineStatus;
    private EditText composer;private DynamicComposer dynamicComposer;private boolean videoCompose;private final List<String> recentEmoji=new ArrayList<>();
    private int bg,surface,ink,muted,edge,accent,accentText,bubble,secondary,chatBg;
    private LinearLayout contactRows;private EditText filterInput;private String contactFilter="";
    private boolean fatal,screenPrivate=true;
    private BlobStore blobs;private MediaActions media;
    private Map<String,Long> transferProgress;
    private final Map<String,TextView> progressViews=new HashMap<>();
    private final Map<String,ProgressBar> transferBars=new HashMap<>();
    private final android.util.LruCache<String,Bitmap> thumbs=new android.util.LruCache<String,Bitmap>(16*1024*1024){@Override protected int sizeOf(String key,Bitmap b){return b.getByteCount();}};
    private final Map<String,List<java.lang.ref.WeakReference<ImageView>>> loadingThumbs=new HashMap<>();

    private final ChatRuntime.Observer observer=new ChatRuntime.Observer(){
        public void state(){if(resumed){updateStatus();if(screen==BACKUP)updateBackupUi();if(wizardRestoring){if(!runtime.backupBusy&&!runtime.backupRestart&&wizardRestoreError==null&&!runtime.backupStatus.isEmpty())wizardRestoreError=runtime.backupStatus;render();}}}
        public void changed(ChatStore.Contact c,boolean avatar){
            if(!resumed||setup!=null)return;
            if(screen==OUTBOX&&picker==null){timer.removeCallbacks(outboxRefresh);timer.postDelayed(outboxRefresh,100);updateStatus();return;}
            if(avatar&&(c==null||displayed==c||displayed==null)&&screen!=INTRODUCTIONS&&picker==null)refreshAvatarUi();
            if(c==displayed&&c!=null)updateContactTitle(c);
            if(displayed==null||displayed==c)scheduleChatRefresh();
            updateStatus();
        }
        public void progress(String id,long done,long total){if(resumed&&progressViews.containsKey(id))refreshTransferStatus();}
        public void requests(){if(resumed&&setup==null){if(screen==INTRODUCTIONS){timer.removeCallbacks(introRefresh);timer.postDelayed(introRefresh,80);}else if(screen==ADD&&picker==null&&(requestDialog==null||!requestDialog.isShowing()))render();else updateRequestBadge();}}
        public void error(String msg){if(resumed)showError(msg);}
        public void removed(String id,String blob){if(id.equals(playingMessage))stopAudio();if(blob!=null&&!blob.isEmpty()){thumbs.evictAll();audioAnalysis.remove(blob);}}
    };
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        try{
            runtime=ChatRuntime.get(this);vault=runtime.vault;store=runtime.store;me=runtime.me;blobs=runtime.blobs;transferProgress=runtime.transferProgress;
            byte[] screenChoice=vault.get("private_screen");screenPrivate=screenChoice==null||screenChoice.length!=1||screenChoice[0]!=0;applyScreenPrivacy();
            media=new MediaActions(this,blobs,runtime,b);InviteShareProvider.prune(this);
            if(b!=null){String pending=b.getString("qrCapture","");if(pending.matches("[0-9a-f-]{36}\\.jpg"))qrCapture=new File(CaptureProvider.dir(this),pending);
                displayed=store.find(b.getString("displayedContact",""));screen=b.getInt("screen",0);previousScreen=b.getInt("previousScreen",0);settingsReturn=b.getInt("settingsReturn",CHATS);introReturn=b.getInt("introReturn",CHATS);}
            if(SetupWizard.required(runtime.profileConfirmed,runtime.profileName)){
                try{setup=SetupWizard.decode(vault.get(SetupWizard.KEY));}catch(Exception e){setup=new SetupWizard();}
                if(setup.step==0&&setup.name.isEmpty())setup.name=runtime.profileName;
            }
            render();
        }catch(Exception|LinkageError e){fatal=true;TextView v=new TextView(this);v.setPadding(dp(24),dp(40),dp(24),dp(24));v.setText("YapOn non può inizializzarsi.\n"+e.getClass().getSimpleName());setContentView(v);}
    }
    @Override protected void onStart(){super.onStart();if(fatal)return;media.resume();running=true;updateAudioUi();}
    @Override protected void onResume(){
        super.onResume();if(fatal)return;resumed=true;runtime.attach(observer);
        if(attachmentGallery==null){if(!setupPermissionPending)render();}else {runtime.visible(screen==CHATS?displayed:null);if(!galleryPermissionPending)attachmentGallery.resumeGallery();}
        ensureService();handleIncomingIntent(getIntent());media.resumePendingMic();if(screen==OUTBOX&&outboxRows!=null)fillOutbox();askNotificationPermission();scheduleVisibleScan();
        if(!updateChecked&&runtime.updateCheck&&runtime.profileConfirmed){updateChecked=true;try{int vc=getPackageManager().getPackageInfo(getPackageName(),0).versionCode;AppUpdater.check(this,vc,true);}catch(Exception ignored){}}
    }
    @Override protected void onPause(){if(!fatal&&media!=null&&media.isRecording())media.finishRecord(false);closeActionMenu();saveSetupDraftQuietly();resumed=false;timer.removeCallbacks(visibleScan);timer.removeCallbacks(introRefresh);if(runtime!=null)runtime.detach(observer);if(attachmentGallery!=null)attachmentGallery.suspendGallery();super.onPause();}
    @Override protected void onStop(){super.onStop();if(fatal)return;if(!galleryPermissionPending)closeAttachmentGallery();running=false;media.stop();timer.removeCallbacks(audioTick);playingMessage="";if(requestDialog!=null){requestDialog.dismiss();requestDialog=null;}updateAudioUi();}
    @Override protected void onDestroy(){if(dynamicComposer!=null)dynamicComposer.dispose();closeActionMenu();closeAttachmentGallery();timer.removeCallbacks(visibleScan);timer.removeCallbacks(introRefresh);audioWorker.shutdownNow();if(!fatal){runtime.detach(observer);media.destroy();}super.onDestroy();}
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);if(resumed&&!fatal)handleIncomingIntent(i);}
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);closeAttachmentGallery();if(!fatal)render();}
    private void handleIncomingIntent(Intent i){
        if(i==null||setup!=null||!runtime.profileConfirmed||runtime.backupBusy)return;
        if(Intent.ACTION_VIEW.equals(i.getAction())&&i.getData()!=null&&"veylo".equals(i.getData().getScheme())){
            String raw=i.getDataString();setIntent(new Intent(this,MainActivity.class).setAction(Intent.ACTION_MAIN));
            try{TorInvite invite=InviteLink.parse(raw);closeAttachmentGallery();importInvite(invite);}catch(Exception e){showError("Link invito non valido o firma errata.");}
            return;
        }
        if("OPEN_CHAT".equals(i.getAction())){String code=i.getStringExtra("contact");i.setAction(Intent.ACTION_MAIN);i.removeExtra("contact");if(code!=null){ChatStore.Contact c=store.find(code);if(c!=null){closeAttachmentGallery();openContact(c.code,c.name);}}return;}
        handleNotification(i);
    }
    private void handleNotification(Intent i){
        if(i==null||!runtime.profileConfirmed||!ChatNotifications.authenticated(this,i))return;String action=i.getAction();
        if(ChatNotifications.OPEN_CHAT.equals(action)){ChatStore.Contact c=store.find(i.getStringExtra("contact_code"));String id=i.getStringExtra("message_id");i.setAction(Intent.ACTION_MAIN);i.removeExtra("contact_code");i.removeExtra("message_id");i.removeExtra("private_route");i.setData(null);if(c!=null){closeAttachmentGallery();notificationMessage="";if(id!=null)for(ChatStore.Message m:c.messages)if(!m.out&&m.id.equals(id)){notificationMessage=id;break;}openContact(c.code,c.name);}}
        else if(ChatNotifications.OPEN_OUTBOX.equals(action)){i.setAction(Intent.ACTION_MAIN);i.removeExtra("private_route");openOutbox();}
        else if(ChatNotifications.OPEN_INTROS.equals(action)){i.setAction(Intent.ACTION_MAIN);closeAttachmentGallery();showIntroductions();}
        else if(ChatNotifications.OPEN_REQUESTS.equals(action)){i.setAction(Intent.ACTION_MAIN);closeAttachmentGallery();showRequests();}
    }
    private void ensureService(){if(!runtime.backupBusy&&(setup==null||setupReview)&&runtime.profileConfirmed&&!runtime.profileName.isEmpty()&&runtime.consent&&resumed&&!runtime.running)ChatService.ensure(this);}
    private void askNotificationPermission(){
        if(setup!=null||android.os.Build.VERSION.SDK_INT<33||!runtime.profileConfirmed||checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==android.content.pm.PackageManager.PERMISSION_GRANTED)return;
        if(getPreferences(MODE_PRIVATE).getBoolean("notification_asked_v1",false))return;
        getPreferences(MODE_PRIVATE).edit().putBoolean("notification_asked_v1",true).apply();
        requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},NOTIFICATION_PERMISSION);
    }
    private void mapSettings(){
        if(setup!=null){
            dialogBuilder().setTitle("Mappe offline incluse").setMessage(BuiltinAtlas.coverage(this)+"\n"+BuiltinAtlas.size(this)+"\n\nLa cartografia è inclusa nell’APK. Nessun download o importazione; le posizioni restano sul dispositivo fino all’invio volontario. Il dettaglio stradale dipende dalla copertura.").setPositiveButton("OK",null).setNeutralButton("Anteprima",(d,w)->openAtlasViewer(42.5,12.5,false)).show();
            return;
        }
        if(!isSettingsPage(screen)){settingsReturn=screen;screen=MAPS;}else screen=MAPS;
        render();
    }
    private void notificationContent(){
        String[] options={"Privata — solo nuovo messaggio","Completa — nome e messaggio"};
        dialogBuilder().setTitle("Contenuto delle notifiche").setSingleChoiceItems(options,runtime.notificationPreview?1:0,(d,w)->{
            d.dismiss();boolean full=w==1;if(full==runtime.notificationPreview)return;
            if(full)dialogBuilder().setTitle("Mostrare le anteprime?").setMessage("Il nome del mittente e il contenuto del messaggio saranno visibili nelle notifiche. Android e le app autorizzate ad accedere alle notifiche potrebbero leggerli. La schermata di blocco segue le impostazioni del telefono.").setPositiveButton("Attiva",(x,y)->changeNotificationPreview(true)).setNegativeButton("Annulla",null).show();
            else changeNotificationPreview(false);
        }).setNegativeButton("Chiudi",null).show();
    }
    private void changeNotificationPreview(boolean full){try{runtime.setNotificationPreview(full);render();}catch(Exception e){showError("Impostazione non salvata.");}}
    private String channelStatus(String id){try{NotificationChannel c=getSystemService(NotificationManager.class).getNotificationChannel(id);return c!=null&&c.getImportance()==NotificationManager.IMPORTANCE_NONE?"Nascosto":"Gestisci visibilità";}catch(Exception e){return "Gestisci visibilità";}}
    private void notificationChannel(String id){try{startActivity(new Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()).putExtra(android.provider.Settings.EXTRA_CHANNEL_ID,id));}catch(Exception e){notificationSettings();}}
    private void notificationSettings(){try{startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,getPackageName()));}catch(Exception e){showError("Impostazioni notifiche non disponibili.");}}
    private boolean batteryExempt(){try{return getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName());}catch(Exception e){return false;}}
    private void pickAutoBackupInterval(){
        String[] labels={"Disattivato","Giornaliero","Settimanale","Mensile"};
        dialogBuilder().setTitle("Frequenza backup automatico").setSingleChoiceItems(labels,runtime.autoBackupInterval,(d,w)->{
            try{runtime.setAutoBackupInterval(w);d.dismiss();render();}catch(Exception e){showError("Impostazione non salvata.");}
        }).setNegativeButton("Annulla",null).show();
    }
    private void batterySettings(){
        boolean exempt=batteryExempt();
        dialogBuilder().setTitle("Ricezione a schermo spento").setMessage(exempt?"YapOn è escluso dall’ottimizzazione standard della batteria. Android o il produttore possono comunque applicare altri limiti.":"Per mantenere la rete Tor in ascolto senza un server di notifiche, consenti a YapOn di usare la rete in background anche a schermo spento. Potrebbe aumentare il consumo della batteria.")
            .setPositiveButton(exempt?"Impostazioni app":"Consenti in Android",(d,w)->{
                try{if(exempt)startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));
                else startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,Uri.parse("package:"+getPackageName())));}
                catch(Exception e){try{startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));}catch(Exception ignored){showError("Apri le impostazioni batteria di Android.");}}
            }).setNegativeButton("Chiudi",null).show();
    }
    private void askConsent(){dialogBuilder().setTitle("Rete Tor sospesa").setMessage("La chat non usa Internet diretto. Attiva Tor per comunicare anche in background.").setPositiveButton("Attiva Tor",(d,w)->setTorEnabled(true)).setNegativeButton("Non ora",null).show();}
    private void setTorEnabled(boolean value){try{runtime.setEnabled(value);if(value)ensureService();else ChatService.halt(this);render();}catch(Exception e){showError("Impostazione non salvata.");}}
    private void connect(ChatStore.Contact c){runtime.want(c);runtime.kick();}
    private void flush(){runtime.kick();}
    private boolean persist(){return runtime.persist();}
    private void send(){
        if(displayed==null||composer==null)return;
        String t=composer.getText().toString().trim();if(t.isEmpty())return;
        if(!runtime.queueText(displayed,t))return;composer.setText("");drafts.remove(displayed.code);
        // Keep the composer focused; do not hide the IME after send.
        composer.requestFocus();
        if(!runtime.consent)askConsent();else ensureService();scheduleChatRefresh();
    }
    private void showRequests(){
        if(requestDialog!=null&&requestDialog.isShowing())return;
        List<ChatRuntime.Request> pending=runtime.requestList();
        if(pending.isEmpty()){dialogBuilder().setTitle("Richieste ricevute").setMessage("Nessuna richiesta in attesa. Le nuove richieste arrivano anche in background quando Tor è attivo.").setPositiveButton("OK",null).show();return;}
        LinearLayout list=new LinearLayout(this);list.setOrientation(LinearLayout.VERTICAL);list.setPadding(dp(16),dp(8),dp(16),dp(8));
        for(ChatRuntime.Request r:pending){
            LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.HORIZONTAL);card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(14),dp(14),dp(14),dp(14));card.setBackground(outline(surface,edge,14));
            View av=contactAvatarForName(r.name,14);layout(card,av,48,48);horizontalGap(card,12);
            LinearLayout info=new LinearLayout(this);info.setOrientation(LinearLayout.VERTICAL);
            info.addView(label(r.name,16,ink,true),new LinearLayout.LayoutParams(-1,-2));
            TextView code=label(Alias.shortCode(r.code),12,muted,false);info.addView(code,new LinearLayout.LayoutParams(-1,-2));
            card.addView(info,new LinearLayout.LayoutParams(0,-2,1));
            horizontalGap(card,8);
            TextView accept=action("Accetta",true,()->{if(requestDialog!=null)requestDialog.dismiss();if(runtime.accept(r)){ChatStore.Contact c=store.find(r.code);if(c!=null)openContact(c.code,c.name);}else showError("Richiesta scaduta o non salvata.");});
            accept.setTextSize(13);accept.setPadding(dp(14),dp(8),dp(14),dp(8));layout(card,accept,-2,-2);
            card.setOnClickListener(v->{if(requestDialog!=null)requestDialog.dismiss();
                requestDialog=dialogBuilder().setTitle("Richiesta privata").setMessage(r.name+" vuole scriverti.\nImpronta: "+Alias.shortCode(r.code)+"\n\nAccetta solo se hai condiviso personalmente il tuo invito.")
                    .setPositiveButton("Accetta",(x,y)->{if(runtime.accept(r)){ChatStore.Contact c=store.find(r.code);if(c!=null)openContact(c.code,c.name);}else showError("Richiesta scaduta o non salvata.");})
                    .setNegativeButton("Rifiuta",(x,y)->{runtime.reject(r);if(screen==ADD)render();}).setNeutralButton("Dopo",null).show();});
            layout(list,card,-1,-2);gap(list,8);
        }
        ScrollView scroll=new ScrollView(this);scroll.addView(list);
        requestDialog=dialogBuilder().setTitle("Richieste ricevute ("+pending.size()+")").setView(scroll).setNegativeButton("Chiudi",null).show();
    }
    private View contactAvatarForName(String name,int textSp){
        int size=dp(48);android.graphics.Bitmap bmp=android.graphics.Bitmap.createBitmap(size,size,android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas cv=new android.graphics.Canvas(bmp);android.graphics.Paint p=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFF5B8DEF);cv.drawCircle(size/2f,size/2f,size/2f,p);
        if(name!=null&&!name.isEmpty()){p.setColor(Color.WHITE);p.setTextSize(dp(textSp));p.setTextAlign(android.graphics.Paint.Align.CENTER);p.setTypeface(Typeface.DEFAULT_BOLD);cv.drawText(name.substring(0,1).toUpperCase(),size/2f,size/2f-((p.descent()+p.ascent())/2),p);}
        ImageView iv=new ImageView(this);iv.setImageBitmap(bmp);iv.setScaleType(ImageView.ScaleType.CENTER_CROP);return iv;
    }
    AlertDialog.Builder dialogBuilder(){return VeyloDialogs.builder(this,screenPrivate);}
    private void showError(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private int dp(float x){return (int)(x*getResources().getDisplayMetrics().density+0.5f);}
    private static int hex(String h){return Color.parseColor(h);}
    private void colors(){
        night=(getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        bg=hex(night?"#101D29":"#F7F9FA");surface=hex(night?"#192936":"#FFFFFF");ink=hex(night?"#EAF2F5":"#15243C");
        muted=hex(night?"#A9BBC4":"#52656D");edge=hex(night?"#30424E":"#E3E9EA");
        headerColor=hex(night?"#102B37":"#006E72");accent=hex(night?"#48D2C7":"#007D81");accentText=Color.WHITE;
        mint=hex(night?"#25464B":"#C9F0E7");int defaultBubble=hex(night?"#1F4D4B":"#C9F0E7");int customBubble=night?runtime.bubbleDark:runtime.bubbleLight;bubble=customBubble!=-1?customBubble:defaultBubble;secondary=hex(night?"#24353F":"#E6EEEF");
        chatBg=hex(night?"#142832":"#DFEDEE");violet=hex(night?"#C1B5FF":"#6453A8");warning=hex(night?"#41365D":"#E7E1F7");danger=hex(night?"#FF9390":"#B32631");
        getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
        getWindow().getDecorView().setSystemUiVisibility(night?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }
    private GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private GradientDrawable outline(int color,int border,int radius){GradientDrawable d=shape(color,radius);d.setStroke(dp(1),border);return d;}
    private GradientDrawable corners(int color,float tl,float tr,float br,float bl){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadii(new float[]{dp(tl),dp(tl),dp(tr),dp(tr),dp(br),dp(br),dp(bl),dp(bl)});return d;}
    private int primaryFill(){return hex(night?"#006D70":"#007D81");}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private TextView label(String t,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setTextColor(color);v.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));v.setIncludeFontPadding(true);return v;
    }
    private TextView action(String text,boolean primary,Runnable run){
        TextView v=label(text,15,primary?accentText:accent,true);v.setGravity(Gravity.CENTER);v.setPadding(dp(15),dp(12),dp(15),dp(12));
        v.setBackground(shape(primary?primaryFill():mint,12));v.setMinHeight(dp(48));v.setOnClickListener(w->run.run());return v;
    }
    private Glyph iconButton(String kind,int color,boolean filled,String desc,Runnable run){
        Glyph g=new Glyph(this,kind,color);g.setContentDescription(desc);g.setBackground(shape(filled?primaryFill():Color.TRANSPARENT,filled?30:12));g.setOnClickListener(v->run.run());return g;
    }
    private TextView avatar(String name,int size){
        String n=name.trim();String initials="V";
        if(!n.isEmpty()){String[] words=n.split("\\s+");String first=new String(Character.toChars(words[0].codePointAt(0)));initials=first;if(words.length>1)initials+=new String(Character.toChars(words[words.length-1].codePointAt(0)));initials=initials.toUpperCase(Locale.ROOT);}
        int idx=Math.floorMod(name.hashCode(),5);
        int[] fills=night?new int[]{0xff244C4B,0xff473F57,0xff51413A,0xff29445B,0xff46514A}:new int[]{0xffC9F0E7,0xffE8DFF4,0xffF8DFD2,0xffDDEAF6,0xffE2E9D1};
        int[] inks=night?new int[]{0xff92EADF,0xffD9C6FF,0xffF4CCB4,0xffC5E1FF,0xffDAE8B4}:new int[]{0xff005F61,0xff614B88,0xff854D32,0xff285A7E,0xff526337};
        TextView v=label(initials,size,inks[idx],true);v.setGravity(Gravity.CENTER);v.setBackground(shape(fills[idx],60));return v;
    }
    private String lastSeenText(long ms){
        if(ms<=0)return "";Calendar today=Calendar.getInstance(),other=Calendar.getInstance();other.setTimeInMillis(ms);
        String time=new SimpleDateFormat("HH:mm",Locale.ITALIAN).format(new Date(ms));
        if(today.get(Calendar.YEAR)==other.get(Calendar.YEAR)&&today.get(Calendar.DAY_OF_YEAR)==other.get(Calendar.DAY_OF_YEAR))return "Ultimo accesso oggi alle "+time;
        today.add(Calendar.DAY_OF_YEAR,-1);if(today.get(Calendar.YEAR)==other.get(Calendar.YEAR)&&today.get(Calendar.DAY_OF_YEAR)==other.get(Calendar.DAY_OF_YEAR))return "Ultimo accesso ieri alle "+time;
        return "Ultimo accesso "+new SimpleDateFormat("dd/MM/yy",Locale.ITALIAN).format(new Date(ms))+" alle "+time;
    }
    private String listTime(long ms){
        if(ms<=0)return "";Calendar today=Calendar.getInstance(),other=Calendar.getInstance();other.setTimeInMillis(ms);
        if(today.get(Calendar.YEAR)==other.get(Calendar.YEAR)&&today.get(Calendar.DAY_OF_YEAR)==other.get(Calendar.DAY_OF_YEAR))return new SimpleDateFormat("HH:mm",Locale.ITALIAN).format(new Date(ms));
        today.add(Calendar.DAY_OF_YEAR,-1);if(today.get(Calendar.YEAR)==other.get(Calendar.YEAR)&&today.get(Calendar.DAY_OF_YEAR)==other.get(Calendar.DAY_OF_YEAR))return "Ieri";
        return new SimpleDateFormat("dd/MM",Locale.ITALIAN).format(new Date(ms));
    }
    private void layout(LinearLayout parent,View view,int w,int h){parent.addView(view,new LinearLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h)));}
    private void gap(LinearLayout parent,int n){layout(parent,new View(this),1,n);}
    private void horizontalGap(LinearLayout parent,int n){layout(parent,new View(this),n,1);}
    private void line(LinearLayout p){View v=new View(this);v.setBackgroundColor(edge);p.addView(v,new LinearLayout.LayoutParams(-1,dp(1)));}
    private ImageView mark(){ImageView im=new ImageView(this);im.setImageResource(R.drawable.yapon_mark);im.setScaleType(ImageView.ScaleType.FIT_CENTER);return im;}
    private TextView centered(String t,int size,int c,boolean bold){TextView v=label(t,size,c,bold);v.setGravity(Gravity.CENTER);return v;}
    private void scrollBody(int pad){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);body=column();body.setPadding(dp(pad),dp(8),dp(pad),dp(16));scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    }
    private void titleBar(String title,Runnable back){
        LinearLayout h=row();h.setBackgroundColor(bg);h.setPadding(dp(6),0,dp(12),0);
        layout(h,iconButton("back",ink,false,"Indietro",back),48,54);h.addView(label(title,20,ink,true),new LinearLayout.LayoutParams(0,-2,1));layout(root,h,-1,56);
    }
    private void render(){
        closeActionMenu();captureSetupName();setupName=null;
        timer.removeCallbacks(deferredChatRefresh);timer.removeCallbacks(introRefresh);timer.removeCallbacks(outboxRefresh);introScroll=null;outboxRows=null;outboxBadge=null;
        if(displayed!=null&&(displayed.groupOnly||displayed.isGroup()&&displayed.groupState!=GroupWire.ACTIVE))displayed=null;
        if(resumed)runtime.visible(setup==null&&picker==null&&screen==CHATS?displayed:null);
        if(shortCodeInput!=null){shortCodeDraft=shortCodeInput.getText().toString();shortCodeInput=null;}
        playButtons.clear();playBars.clear();playLabels.clear();playDefaultLabels.clear();speedButtons.clear();audioMessages.clear();seeking.clear();messageViews.clear();
        if(composer!=null&&!composerContact.isEmpty()){String draft=composer.getText().toString();if(draft.isEmpty())drafts.remove(composerContact);else drafts.put(composerContact,draft);}
        if(media!=null&&media.isRecording()&&(displayed==null||screen!=CHATS||setup!=null||picker!=null||!media.recordingTarget().equals(displayed.code)))media.finishRecord(false);
        if(dynamicComposer!=null){dynamicComposer.dispose();dynamicComposer=null;}
        onlineLabels.clear();timer.removeCallbacks(visibleScan);colors();statusView=nodeView=chatTitle=protectionStatus=quarantineStatus=null;messageList=null;messageScroll=null;normalChatHeader=selectionHeader=null;selectedIds.clear();lastRenderedMessage="";pendingLatest=false;historyScrollTop=false;messageRenderGeneration++;composer=null;composerContact="";contactRows=null;filterInput=null;profileQr=null;profileQrHint=null;qrIdentity="";connectionChip=requestBadge=introBadge=null;
        root=column();root.setFocusableInTouchMode(true);root.setBackgroundColor(bg);setContentView(root);root.requestFocus();
        if(runtime.backupBusy){screen=BACKUP;renderBackup();return;}
        if(setup!=null||SetupWizard.required(runtime.profileConfirmed,runtime.profileName)){if(setup==null)setup=new SetupWizard();renderSetup();return;}
        if(picker!=null){renderContactPicker();return;}
        if(screen==ADD){renderAdd();return;}
        if(screen==INTRODUCTIONS){renderIntroductions();return;}
        if(screen==OUTBOX){renderOutbox();return;}
        if(screen==SETTINGS){renderSettings();return;}
        if(screen==BACKUP){renderBackup();return;}
        if(screen==PRIVACY){renderPrivacy();return;}
        if(screen==NOTIFICATIONS){renderNotifications();return;}
        if(screen==NETWORK){renderNetwork();return;}
        if(screen==MAPS){renderMapSettings();return;}
        if(screen==PERMISSIONS){renderPermissions();return;}
        if(screen==ABOUT){renderAbout();return;}
        if(screen==PROTECTION){renderProtection();return;}
        if(screen==QUARANTINE){renderQuarantine();return;}
        if(screen==CALLS&&false){renderCallsScreen();return;}
        if(displayed!=null){renderChat();return;}
        if(screen==PROFILE){titleBar("Il mio profilo",()->{screen=CHATS;render();});scrollBody(20);renderProfile();return;}
        LinearLayout h=row();h.setBackgroundColor(bg);h.setPadding(dp(16),0,dp(3),0);
        TextView word=label(getString(R.string.app_name),26,accent,true);word.setTypeface(Typeface.create("sans-serif-bold",Typeface.BOLD));h.addView(word,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout chip=row();chip.setPadding(dp(6),0,dp(8),0);chip.setBackground(shape(night?0xff1A3D3E:0xffE0F5F5,16));
        layout(chip,new Glyph(this,"shield",accent),18,26);connectionChip=label("",10,accent,true);connectionChip.setSingleLine(true);layout(chip,connectionChip,-2,26);connectionChip.setGravity(Gravity.CENTER_VERTICAL);chip.setContentDescription("Stato rete Tor");chip.setOnClickListener(v->openNetwork());layout(h,chip,-2,28);
        Glyph overflow=iconButton("more",ink,false,"Menu YapOn",()->{});overflow.setOnClickListener(v->homeMenu(v));layout(h,overflow,43,48);layout(root,h,-1,58);
        LinearLayout search=row();search.setPadding(dp(8),0,dp(12),0);search.setBackground(shape(secondary,24));layout(search,new Glyph(this,"search",muted),34,43);
        filterInput=new EditText(this);filterInput.setTextSize(15);filterInput.setTextColor(ink);filterInput.setHintTextColor(muted);filterInput.setSingleLine(true);filterInput.setHint(screen==CHATS?"Cerca una chat":"Cerca un contatto");filterInput.setBackgroundColor(Color.TRANSPARENT);filterInput.setPadding(0,0,0,0);filterInput.setText(contactFilter);search.addView(filterInput,new LinearLayout.LayoutParams(0,dp(44),1));
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,dp(44));sp.setMargins(dp(15),dp(8),dp(15),dp(4));root.addView(search,sp);
        requestBadge=action("",false,this::showRequests);LinearLayout.LayoutParams badgeParams=new LinearLayout.LayoutParams(-1,-2);badgeParams.setMargins(dp(15),dp(4),dp(15),dp(2));root.addView(requestBadge,badgeParams);introBadge=action("",false,this::showIntroductions);LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(-1,-2);ip.setMargins(dp(15),dp(2),dp(15),dp(2));root.addView(introBadge,ip);updateRequestBadge();
        outboxBadge=action("",false,this::openOutbox);LinearLayout.LayoutParams op=new LinearLayout.LayoutParams(-1,-2);op.setMargins(dp(15),dp(2),dp(15),dp(2));root.addView(outboxBadge,op);updateOutboxBadge();
        FrameLayout content=new FrameLayout(this);ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);body=column();body.setPadding(0,dp(2),0,dp(78));scroll.addView(body);content.addView(scroll,new FrameLayout.LayoutParams(-1,-1));root.addView(content,new LinearLayout.LayoutParams(-1,0,1));contactRows=body;
        if(screen==CALLS)renderCallsList(body);else renderContacts(screen==CHATS);
        if(screen==CHATS||screen==CONTACTS){String fabLabel=screen==CHATS?"Nuova chat":"Nuovo contatto";Glyph fabIcon=new Glyph(this,screen==CHATS?"chat":"plus",Color.WHITE);GradientDrawable fabBg=new GradientDrawable();fabBg.setColor(primaryFill());fabBg.setCornerRadius(dp(16));fabIcon.setBackground(fabBg);fabIcon.setElevation(dp(4));fabIcon.setContentDescription(fabLabel);fabIcon.setOnClickListener(v->{if(screen==CHATS)openContactsForChat();else addContact();});FrameLayout.LayoutParams f=new FrameLayout.LayoutParams(dp(56),dp(56),Gravity.BOTTOM|Gravity.RIGHT);f.setMargins(0,0,dp(16),dp(16));content.addView(fabIcon,f);}
        LinearLayout bottomBar=row();bottomBar.setBackgroundColor(bg);bottomBar.setElevation(dp(4));
        String[] names={"Chat","Contatti","Chiamate","Profilo"};String[] icons={"chat","contacts","phone","profile"};int[] screens={CHATS,CONTACTS,CALLS,PROFILE};
        for(int i=0;i<names.length;i++){final int scr=screens[i];LinearLayout tab=column();tab.setGravity(Gravity.CENTER);tab.setPadding(0,dp(6),0,dp(6));int color=screen==scr?accent:muted;
            if(screen==scr){GradientDrawable pill=new GradientDrawable();pill.setColor(night?0xff1A3D3E:0xffE0F5F5);pill.setCornerRadius(dp(16));Glyph ico=new Glyph(this,icons[i],color);ico.setBackground(pill);layout(tab,ico,56,32);}
            else{Glyph ico=new Glyph(this,icons[i],color);layout(tab,ico,32,32);}
            if(scr==CALLS&&runtime.missedCalls>0){TextView badge=label(String.valueOf(runtime.missedCalls),9,Color.WHITE,true);badge.setGravity(Gravity.CENTER);badge.setPadding(dp(4),0,dp(4),0);badge.setMinWidth(dp(16));badge.setBackground(shape(danger,8));layout(tab,badge,-2,-2);}
            layout(tab,centered(names[i],12,color,screen==scr),-1,20);tab.setContentDescription(names[i]);tab.setSelected(screen==scr);tab.setOnClickListener(v->{screen=scr;contactFilter="";if(scr==CALLS)runtime.missedCalls=0;render();});bottomBar.addView(tab,new LinearLayout.LayoutParams(0,-2,1));}
        View topLine=new View(this);topLine.setBackgroundColor(edge);root.addView(topLine,new LinearLayout.LayoutParams(-1,dp(1)));root.addView(bottomBar,-1,-2);
        filterInput.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence t,int a,int c,int after){}public void onTextChanged(CharSequence t,int a,int b,int c){contactFilter=t.toString();if(contactRows!=null){contactRows.removeAllViews();if(screen==CALLS)renderCallsList(contactRows);else renderContacts(screen==CHATS);}}public void afterTextChanged(android.text.Editable e){}});
        updateStatus();
    }
    private void closeActionMenu(){YapOnMenu old=actionMenu;actionMenu=null;if(old!=null)old.dismiss();}
    private YapOnMenu newActionMenu(){closeActionMenu();actionMenu=new YapOnMenu(this,screenPrivate);return actionMenu;}
    private void homeMenu(View anchor){
        newActionMenu()
            .add("settings","Impostazioni",this::openSettings)
            .add("profile","Il mio profilo",()->{screen=PROFILE;render();})
            .divider()
            .add("inbox","In coda",this::openOutbox)
            .add("inbox","Richieste ricevute",this::showRequests)
            .add("contacts","Presentazioni private",this::showIntroductions)
            .add("person_add","Nuovo contatto",this::addContact)
            .show(anchor);
    }
    private void captureSetupName(){if(setup!=null&&setupName!=null)setup.name=setupName.getText().toString();}
    private void saveSetupDraftQuietly(){
        if(setup==null||setupReview||setupSaving)return;
        captureSetupName();try{vault.put(SetupWizard.KEY,setup.encode());}catch(Exception ignored){}
    }
    private boolean saveSetupDraft(){
        if(setupReview)return true;
        try{vault.put(SetupWizard.KEY,setup.encode());return true;}catch(Exception e){showError("Configurazione non salvata. Riprova.");return false;}
    }
    private void openSetupReview(){
        if(setup!=null)return;
        closeAttachmentGallery();stopAudio();setupReview=true;setup=new SetupWizard();
        setup.name=runtime.profileName;setup.antivirus=runtime.protection.enabled();setup.strict=runtime.protection.strict();
        setup.notificationPreview=runtime.notificationPreview;setup.readReceipts=runtime.readReceipts;setup.online=runtime.shareOnline;setup.activity=runtime.shareActivity;setup.autoStart=runtime.autoStart;
        setup.screenPrivate=screenPrivate;setup.shareAvatar=runtime.shareAvatar;setup.tor=runtime.consent;render();
    }
    private void renderSetupChoice(){
        if(wizardRestoring){renderWizardRestore();return;}
        LinearLayout top=row();top.setPadding(dp(12),dp(2),dp(16),dp(2));
        layout(top,mark(),38,38);horizontalGap(top,7);top.addView(label(getString(R.string.app_name),23,ink,true),new LinearLayout.LayoutParams(0,-2,1));
        layout(root,top,-1,56);scrollBody(20);gap(body,30);
        Glyph icon=new Glyph(this,"shield",accent);icon.setBackground(shape(mint,22));layout(body,icon,72,72);gap(body,18);
        layout(body,label("Benvenuto in YapOn",27,ink,true),-1,-2);gap(body,8);
        layout(body,label(getString(R.string.app_tagline),16,accent,true),-1,-2);gap(body,8);
        layout(body,label("Crea un nuovo profilo per iniziare, oppure ripristina un backup completo da un'installazione precedente.",15,muted,false),-1,-2);gap(body,28);
        LinearLayout card1=row();card1.setPadding(dp(16),dp(18),dp(16),dp(18));card1.setBackground(outline(surface,edge,16));
        layout(card1,new Glyph(this,"profile",accent),40,40);horizontalGap(card1,14);
        LinearLayout text1=column();layout(text1,label("Nuovo profilo",18,ink,true),-1,-2);layout(text1,label("Scegli un nome e configura le preferenze",13,muted,false),-1,-2);
        card1.addView(text1,new LinearLayout.LayoutParams(0,-2,1));layout(card1,new Glyph(this,"chevron",muted),24,24);
        card1.setOnClickListener(v->{setupChosen=true;render();});layout(body,card1,-1,-2);gap(body,12);
        LinearLayout card2=row();card2.setPadding(dp(16),dp(18),dp(16),dp(18));card2.setBackground(outline(surface,edge,16));
        layout(card2,new Glyph(this,"lock",accent),40,40);horizontalGap(card2,14);
        LinearLayout text2=column();layout(text2,label("Ripristina backup",18,ink,true),-1,-2);layout(text2,label("Chat, contatti, allegati e profilo da file locale",13,muted,false),-1,-2);
        card2.addView(text2,new LinearLayout.LayoutParams(0,-2,1));layout(card2,new Glyph(this,"chevron",muted),24,24);
        card2.setOnClickListener(v->wizardPickBackup());layout(body,card2,-1,-2);gap(body,12);
        java.io.File autoFile=ChatRuntime.autoBackupFile(this);
        if(autoFile.exists()){
            LinearLayout card3=row();card3.setPadding(dp(16),dp(18),dp(16),dp(18));card3.setBackground(outline(mint,edge,16));
            layout(card3,new Glyph(this,"refresh",accent),40,40);horizontalGap(card3,14);
            LinearLayout text3=column();layout(text3,label("Recupera profilo salvato",18,ink,true),-1,-2);
            String date=new SimpleDateFormat("dd MMM yyyy · HH:mm",Locale.ITALIAN).format(new Date(autoFile.lastModified()));
            layout(text3,label("Backup automatico del "+date,13,muted,false),-1,-2);
            card3.addView(text3,new LinearLayout.LayoutParams(0,-2,1));layout(card3,new Glyph(this,"chevron",muted),24,24);
            card3.setOnClickListener(v->wizardRestoreAutoBackup(autoFile));layout(body,card3,-1,-2);gap(body,12);
        }
        gap(body,8);
        wizardNote("info","Backup cifrato","Il backup è protetto dalla chiave del portachiavi Android. Funziona solo sulla stessa installazione e non è leggibile da altri.");
    }
    private void renderWizardRestore(){
        LinearLayout top=row();top.setPadding(dp(12),dp(2),dp(16),dp(2));
        if(!runtime.backupBusy&&!runtime.backupRestart)layout(top,iconButton("back",ink,false,"Indietro",()->{wizardRestoring=false;wizardRestoreError=null;render();}),42,48);
        layout(top,mark(),38,38);horizontalGap(top,7);top.addView(label(getString(R.string.app_name),23,ink,true),new LinearLayout.LayoutParams(0,-2,1));
        layout(root,top,-1,56);scrollBody(20);gap(body,40);
        boolean failed=wizardRestoreError!=null;boolean success=runtime.backupRestart;boolean busy=runtime.backupBusy;
        String glyph=success?"shield":failed?"info":"lock";int iconColor=success?accent:failed?danger:accent;int iconBg=success?mint:failed?hex(night?"#3D1A1A":"#FDEAEA"):mint;
        Glyph g=new Glyph(this,glyph,iconColor);g.setBackground(shape(iconBg,22));layout(body,g,72,72);gap(body,20);
        if(success){
            layout(body,centered("Ripristino completato",24,accent,true),-1,-2);gap(body,10);
            layout(body,centered("Chat, contatti, allegati e profilo ripristinati con successo.",15,muted,false),-1,-2);gap(body,24);
            layout(body,centered("YapOn si riavvierà automaticamente.",14,ink,true),-1,-2);
        }else if(failed){
            layout(body,centered("Ripristino non riuscito",24,danger,true),-1,-2);gap(body,12);
            TextView err=label(wizardRestoreError,15,danger,false);err.setGravity(Gravity.CENTER);err.setPadding(dp(16),dp(14),dp(16),dp(14));err.setBackground(shape(hex(night?"#3D1A1A":"#FDEAEA"),14));layout(body,err,-1,-2);gap(body,20);
            layout(body,centered("I dati attuali non sono stati modificati.",14,muted,false),-1,-2);gap(body,24);
            layout(body,action("Riprova con un altro file",false,this::wizardPickBackup),-1,50);gap(body,10);
            layout(body,action("Torna indietro",false,()->{wizardRestoring=false;wizardRestoreError=null;render();}),-1,46);
        }else if(busy){
            layout(body,centered("Ripristino in corso",24,ink,true),-1,-2);gap(body,12);
            layout(body,centered(runtime.backupStatus,15,muted,false),-1,-2);gap(body,16);
            ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(100);bar.setProgress(runtime.backupPercent);
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));layout(body,bar,-1,10);gap(body,8);
            layout(body,centered(runtime.backupPercent+"%",14,accent,true),-1,-2);gap(body,20);
            wizardNote("lock","Non chiudere l'app","Il ripristino potrebbe richiedere diversi minuti a seconda della dimensione del backup.");
        }
    }
    private void wizardPickBackup(){
        if(runtime.backupBusy)return;
        try{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_LOCAL_ONLY,true);i.setType("*/*");startActivityForResult(i,BACKUP_OPEN);}catch(Exception e){showError("Gestore dei file non disponibile.");}
    }
    private void wizardRestoreAutoBackup(java.io.File file){
        if(runtime.backupBusy)return;
        wizardRestoring=true;render();
        if(!runtime.startFileRestore(file)){wizardRestoring=false;wizardRestoreError="Ripristino non disponibile.";render();}
    }
    private void renderSetup(){
        SetupWizard w=setup;
        if(w.step==0&&!setupReview&&!setupChosen){renderSetupChoice();return;}
        LinearLayout top=row();top.setPadding(dp(12),dp(2),dp(16),dp(2));
        if(w.step>0||setupReview||setupChosen)layout(top,iconButton("back",ink,false,"Indietro",this::setupBack),42,48);
        layout(top,mark(),38,38);horizontalGap(top,7);top.addView(label(getString(R.string.app_name),23,ink,true),new LinearLayout.LayoutParams(0,-2,1));
        layout(top,label((w.step+1)+" di "+SetupWizard.PAGES,13,muted,true),-2,-2);layout(root,top,-1,56);
        LinearLayout steps=row();steps.setPadding(dp(20),0,dp(20),dp(8));
        for(int i=0;i<SetupWizard.PAGES;i++){
            View bar=new View(this);bar.setBackground(shape(i<=w.step?accent:edge,4));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(5),1);if(i>0)p.leftMargin=dp(5);steps.addView(bar,p);
        }
        layout(root,steps,-1,-2);scrollBody(20);gap(body,6);
        String[] glyph={"profile","shield","lock","contacts","globe"};
        Glyph g=new Glyph(this,glyph[w.step],accent);g.setBackground(shape(mint,18));layout(body,g,62,62);gap(body,15);
        layout(body,label(SETUP_TITLES[w.step],27,ink,true),-1,-2);gap(body,6);
        switch(w.step){
            case 0:
                layout(body,label(getString(R.string.app_tagline),16,accent,true),-1,-2);gap(body,8);
                wizardDescription("Scegli come apparire ai tuoi contatti. Non serve un numero di telefono né un account su un server.");
                gap(body,20);layout(body,label("Nome visualizzato",14,ink,true),-1,-2);gap(body,7);
                LinearLayout field=row();field.setPadding(dp(9),0,dp(10),0);field.setBackground(outline(surface,edge,12));layout(field,new Glyph(this,"profile",muted),34,48);
                setupName=new EditText(this);setupName.setSingleLine(true);setupName.setTextSize(17);setupName.setTextColor(ink);setupName.setHintTextColor(muted);setupName.setBackgroundColor(Color.TRANSPARENT);setupName.setHint("Il tuo pseudonimo");setupName.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);setupName.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(60)});setupName.setText(w.name);setupName.setSelection(setupName.length());setupName.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NEXT);setupName.setOnEditorActionListener((v,id,event)->{if(id==android.view.inputmethod.EditorInfo.IME_ACTION_NEXT){setupNext();return true;}return false;});field.addView(setupName,new LinearLayout.LayoutParams(0,dp(54),1));layout(body,field,-1,54);gap(body,18);
                wizardNote("shield","Un’identità privata","Usa uno pseudonimo. Il nome sarà condiviso solo con i contatti autorizzati. Potrai aggiungere una foto profilo più avanti.");
                break;
            case 1:
                wizardDescription("Controlla i contenuti ricevuti direttamente sul telefono, prima di renderli disponibili in chat.");gap(body,15);
                wizardToggle("shield","Antivirus", "Scansiona allegati e link. Le firme pubbliche si aggiornano tramite Tor.",w.antivirus,value->{w.antivirus(value);saveSetupDraftQuietly();render();},true);
                wizardToggle("lock","Modalità rigorosa","Isola anche eseguibili e contenuti attivi, inclusi alcuni file legittimi.",w.strict,value->{w.strict=value;saveSetupDraftQuietly();},w.antivirus);
                gap(body,8);wizardNote("info","Scansione privata","Nessun file o hash locale viene inviato a servizi antivirus. I file sospetti o non leggibili vengono isolati. Nessun antivirus può rilevare tutte le minacce.");
                break;
            case 2:
                wizardDescription("Decidi quali informazioni vuoi rendere visibili. Puoi cambiare queste scelte in qualsiasi momento.");gap(body,12);
                wizardToggle("chat","Notifiche private","Mostra soltanto che è arrivato un messaggio, senza nome né contenuto.",!w.notificationPreview,value->{w.notificationPreview=!value;saveSetupDraftQuietly();},true);
                wizardToggle("chat","Conferme di lettura","Invia e ricevi conferme quando un messaggio è stato letto.",w.readReceipts,value->{w.readReceipts=value;saveSetupDraftQuietly();},true);
                wizardToggle("profile","Stato online","Mostra ai contatti quando usi YapOn e consente di vedere il loro stato.",w.online,value->{w.online=value;saveSetupDraftQuietly();},true);
                wizardToggle("chat","Indicatori di attività","Mostra e ricevi gli stati di scrittura, registrazione e invio, solo tra contatti che li attivano.",w.activity,value->{w.activity=value;saveSetupDraftQuietly();},true);
                wizardToggle("lock","Blocca screenshot","Protegge la schermata da screenshot e registrazioni consentite dal sistema.",w.screenPrivate,value->{w.screenPrivate=value;saveSetupDraftQuietly();},true);
                wizardToggle("image","Condividi foto profilo","Quando scegli una foto, consentine l’invio ai contatti autorizzati.",w.shareAvatar,value->{w.shareAvatar=value;saveSetupDraftQuietly();},true);
                gap(body,4);wizardNote("info","Notifiche complete","Disattivando le notifiche private, il nome del mittente e il testo possono comparire anche fuori dall’app.");
                break;
            case 3:
                wizardDescription("Concedi soltanto i permessi che vuoi usare. Si applicano subito; puoi continuare senza autorizzarli e attivarli dopo.");gap(body,12);
                wizardPermission("chat","Notifiche","Avvisi per messaggi, allegati e sicurezza.",notificationPermissionStatus(),SETUP_NOTIFICATIONS);
                wizardPermission("mic","Microfono","Registra messaggi vocali quando lo richiedi.",granted(android.Manifest.permission.RECORD_AUDIO)?"Consentito":"Non consentito",SETUP_MIC);
                int gallery=GalleryAccess.access(this);
                wizardPermission("image","Foto della galleria","Mostra le foto recenti nel pannello allegati.",gallery==GalleryAccess.FULL?"Consentito":gallery==GalleryAccess.PARTIAL?"Foto selezionate":"Non consentito",SETUP_GALLERY);
                wizardPermission("location","Posizione","Condividi le coordinate solo su tua richiesta; mappe offline.",granted(android.Manifest.permission.ACCESS_FINE_LOCATION)?"Precisa":granted(android.Manifest.permission.ACCESS_COARSE_LOCATION)?"Approssimativa":"Non consentito",SETUP_LOCATION);
                gap(body,4);wizardNote("shield","Accessi limitati","Fotocamera, rubrica e documenti usano i selettori del sistema. Non serve autorizzare tutta la rubrica o l’archivio.");
                break;
            default:
                wizardDescription("Tor collega i dispositivi senza un server centrale di messaggistica. Non sono previste connessioni chat fuori da Tor.");gap(body,12);
                wizardToggle("globe","Attiva rete Tor","Mantiene la ricezione e gli invii in background. Spegnendola, la chat resta offline.",w.tor,value->{w.tor=value;saveSetupDraftQuietly();render();},true);
                wizardToggle("refresh","Avvio automatico","Riprendi la ricezione dopo il primo sblocco del telefono e dopo gli aggiornamenti, senza aprire YapOn.",w.autoStart,value->{w.autoStart=value;saveSetupDraftQuietly();},w.tor);
                boolean exempt=false;try{exempt=getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName());}catch(Exception ignored){}
                wizardSettingsRow("info","Attività in background",exempt?"Ottimizzazione batteria esclusa":"Verifica le restrizioni batteria","Impostazioni",this::batterySettings);
                gap(body,8);layout(body,label("Backup automatico",16,ink,true),-1,-2);gap(body,5);
                String[] freqLabels={"Disattivato","Giornaliero","Settimanale","Mensile"};
                wizardSettingsRow("lock","Backup profilo",freqLabels[runtime.autoBackupInterval]+" · salva chat, contatti e allegati automaticamente","Modifica",this::pickAutoBackupInterval);
                gap(body,10);layout(body,label("Riepilogo",16,ink,true),-1,-2);gap(body,7);
                LinearLayout summary=column();summary.setPadding(dp(14),dp(12),dp(14),dp(12));summary.setBackground(outline(surface,edge,14));
                wizardSummary(summary,"Profilo",w.name);wizardSummary(summary,"Antivirus",w.antivirus?(w.strict?"Rigoroso":"Attivo"):"Disattivato");
                wizardSummary(summary,"Notifiche",w.notificationPreview?"Complete":"Private");wizardSummary(summary,"Stato online",w.online?"Visibile":"Nascosto");wizardSummary(summary,"Conferme lettura",w.readReceipts?"Attive":"Disattivate");wizardSummary(summary,"Indicatori attività",w.activity?"Attivi":"Disattivati");wizardSummary(summary,"Tor",w.tor?"Attivo":"Sospeso");wizardSummary(summary,"Avvio automatico",w.tor&&w.autoStart?"Attivo":"Disattivato");
                String[] abLabels={"Disattivato","Giornaliero","Settimanale","Mensile"};wizardSummary(summary,"Backup automatico",abLabels[runtime.autoBackupInterval]);
                layout(body,summary,-1,-2);gap(body,8);wizardDescription("Android può sospendere il servizio o bloccarlo dopo un arresto forzato. Tor riduce l’esposizione dei dati, ma non garantisce anonimato assoluto.");
                break;
        }
        gap(body,14);
        LinearLayout footer=column();footer.setPadding(dp(20),dp(10),dp(20),dp(14));footer.setBackgroundColor(bg);
        layout(footer,action(w.step==SetupWizard.PAGES-1?(setupReview?"Salva configurazione":"Entra in YapOn"):"Continua",true,this::setupNext),-1,52);
        if(w.step==SetupWizard.PAGES-1&&!setupReview){gap(footer,5);layout(footer,action("Condividi il tuo profilo",false,this::share),-1,46);}
        if(setupReview&&w.step==0){gap(footer,5);layout(footer,action("Annulla",false,this::cancelSetupReview),-1,46);}
        layout(root,footer,-1,-2);
    }
    private void wizardDescription(String text){layout(body,label(text,15,muted,false),-1,-2);}
    private void wizardNote(String icon,String title,String desc){
        LinearLayout box=row();box.setGravity(Gravity.TOP);box.setPadding(dp(12),dp(12),dp(12),dp(12));box.setBackground(shape(secondary,14));layout(box,new Glyph(this,icon,accent),32,35);horizontalGap(box,8);LinearLayout text=column();layout(text,label(title,14,ink,true),-1,-2);layout(text,label(desc,13,muted,false),-1,-2);box.addView(text,new LinearLayout.LayoutParams(0,-2,1));layout(body,box,-1,-2);
    }
    private void wizardToggle(String icon,String title,String desc,boolean checked,java.util.function.Consumer<Boolean> change,boolean enabled){
        LinearLayout box=row();box.setPadding(dp(10),dp(12),dp(10),dp(12));box.setBackground(outline(surface,edge,14));layout(box,new Glyph(this,icon,enabled?accent:muted),35,42);horizontalGap(box,7);LinearLayout text=column();layout(text,label(title,16,ink,true),-1,-2);layout(text,label(desc,13,muted,false),-1,-2);box.addView(text,new LinearLayout.LayoutParams(0,-2,1));
        Switch sw=new Switch(this);sw.setChecked(checked);sw.setShowText(false);sw.setEnabled(enabled);sw.setContentDescription(title);layout(box,sw,-2,48);sw.setOnCheckedChangeListener((button,value)->change.accept(value));box.setAlpha(enabled?1f:.62f);box.setOnClickListener(v->{if(enabled)sw.setChecked(!sw.isChecked());});layout(body,box,-1,-2);gap(body,8);
    }
    private void wizardPermission(String icon,String title,String details,String status,int request){
        wizardSettingsRow(icon,title,details+"\n"+status,status.equals("Non consentito")?"Consenti":"Gestisci",()->requestSetupPermission(request));
    }
    private void wizardSettingsRow(String icon,String title,String details,String button,Runnable click){
        LinearLayout box=row();box.setPadding(dp(9),dp(10),dp(9),dp(10));box.setBackground(outline(surface,edge,14));layout(box,new Glyph(this,icon,accent),34,42);horizontalGap(box,6);LinearLayout text=column();layout(text,label(title,15,ink,true),-1,-2);TextView desc=label(details,12,muted,false);layout(text,desc,-1,-2);box.addView(text,new LinearLayout.LayoutParams(0,-2,1));horizontalGap(box,3);TextView a=action(button,false,click);a.setTextSize(12);a.setPadding(dp(9),dp(6),dp(9),dp(6));layout(box,a,-2,46);box.setOnClickListener(v->click.run());layout(body,box,-1,-2);gap(body,8);
    }
    private void wizardSummary(LinearLayout parent,String key,String value){LinearLayout r=row();r.setPadding(0,dp(3),0,dp(3));r.addView(label(key,13,muted,false),new LinearLayout.LayoutParams(0,-2,1));TextView t=label(value,13,ink,true);t.setMaxWidth(dp(156));t.setGravity(Gravity.RIGHT);layout(r,t,-2,-2);layout(parent,r,-1,-2);}
    private boolean granted(String p){return checkSelfPermission(p)==android.content.pm.PackageManager.PERMISSION_GRANTED;}
    private String notificationPermissionStatus(){
        return getSystemService(NotificationManager.class).areNotificationsEnabled()?"Consentito":"Non consentito";
    }
    private void appPermissionSettings(){
        try{startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}catch(Exception e){showError("Apri i permessi YapOn nelle impostazioni Android.");}
    }
    private void requestSetupPermission(int code){
        if(setupPermissionPending||setupSaving)return;
        String[] permissions;
        switch(code){
            case SETUP_NOTIFICATIONS:
                if(Build.VERSION.SDK_INT<33||granted(android.Manifest.permission.POST_NOTIFICATIONS)){notificationSettings();return;}
                permissions=new String[]{android.Manifest.permission.POST_NOTIFICATIONS};break;
            case SETUP_MIC:
                if(granted(android.Manifest.permission.RECORD_AUDIO)){appPermissionSettings();return;}
                permissions=new String[]{android.Manifest.permission.RECORD_AUDIO};break;
            case SETUP_GALLERY:
                if(GalleryAccess.access(this)==GalleryAccess.FULL){appPermissionSettings();return;}
                permissions=GalleryAccess.permissions();break;
            case SETUP_LOCATION:
                if(granted(android.Manifest.permission.ACCESS_FINE_LOCATION)||granted(android.Manifest.permission.ACCESS_COARSE_LOCATION)){appPermissionSettings();return;}
                permissions=new String[]{android.Manifest.permission.ACCESS_FINE_LOCATION,android.Manifest.permission.ACCESS_COARSE_LOCATION};break;
            default:return;
        }
        String asked="setup_permission_"+code;
        boolean rationale=false;for(String p:permissions)rationale|=shouldShowRequestPermissionRationale(p);
        if(getPreferences(MODE_PRIVATE).getBoolean(asked,false)&&!rationale&&!(code==SETUP_GALLERY&&GalleryAccess.access(this)==GalleryAccess.PARTIAL)){appPermissionSettings();return;}
        getPreferences(MODE_PRIVATE).edit().putBoolean(asked,true).apply();
        setupPermissionPending=true;saveSetupDraftQuietly();
        try{requestPermissions(permissions,code);}catch(Exception e){setupPermissionPending=false;showError("Permesso non disponibile.");}
    }
    private void setupNext(){
        if(setup==null||setupSaving||setupPermissionPending)return;
        captureSetupName();
        if(setup.step==0){
            try{setup.name=Alias.name(setup.name);}catch(Exception e){if(setupName!=null){setupName.setError("Inserisci un nome valido (1–60 caratteri)");setupName.requestFocus();}return;}
            if(setupName!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(setupName.getWindowToken(),0);setupName=null;
        }
        if(setup.step==SetupWizard.PAGES-1){finishSetup();return;}
        int previous=setup.step;setup.next();if(!saveSetupDraft()){setup.step=previous;return;}render();
    }
    private void setupBack(){
        if(setup==null||setupSaving||setupPermissionPending)return;captureSetupName();
        if(setup.step==0){if(setupReview)cancelSetupReview();else if(setupChosen){setupChosen=false;render();}else{saveSetupDraftQuietly();finish();}return;}
        int old=setup.step;setup.back();if(!saveSetupDraft()){setup.step=old;return;}render();
    }
    private void cancelSetupReview(){if(setupSaving)return;setup=null;setupName=null;setupReview=false;render();handleIncomingIntent(getIntent());}
    private void finishSetup(){
        if(setupSaving||setup==null)return;setupSaving=true;SetupWizard w=setup;
        try{
            w.validate();
            // The wizard is the one place to ask: skipping notifications must not trigger a later automatic popup.
            if(!getPreferences(MODE_PRIVATE).edit().putBoolean("notification_asked_v1",true).commit())throw new IllegalStateException("Preferenze notifiche");
            if(setupReview){
                if(runtime.readReceipts!=w.readReceipts)runtime.setReadReceipts(w.readReceipts);
                if(runtime.shareOnline!=w.online)runtime.setShareOnline(w.online);
                if(runtime.shareActivity!=w.activity)runtime.setShareActivity(w.activity);
                if(runtime.autoStart!=w.autoStart)runtime.setAutoStart(w.autoStart);
                if(runtime.shareAvatar!=w.shareAvatar)runtime.setAvatarShare(w.shareAvatar);
                if(runtime.notificationPreview!=w.notificationPreview)runtime.setNotificationPreview(w.notificationPreview);
                if(runtime.protection.enabled()!=w.antivirus||runtime.protection.strict()!=w.strict){
                    runtime.protection.configureForSetup(w.antivirus,w.strict);runtime.setProtection(w.antivirus);
                }
                vault.put("private_screen",new byte[]{(byte)(w.screenPrivate?1:0)});
                if(!w.name.equals(runtime.profileName))runtime.setProfile(w.name);
                if(runtime.consent!=w.tor)runtime.setEnabled(w.tor);
            }else runtime.finishFirstSetup(w);
            screenPrivate=w.screenPrivate;applyScreenPrivacy();
            boolean review=setupReview;setup=null;setupName=null;setupReview=false;setupSaving=false;
            if(!w.tor)ChatService.halt(this);else ensureService();
            if(!review){displayed=null;screen=CHATS;}
            render();handleIncomingIntent(getIntent());
        }catch(Exception e){setupSaving=false;showError("Configurazione non completata. Riprova a salvare.");}
    }

    private void renderContacts(boolean chats){
        ArrayList<ChatStore.Contact> ordered=new ArrayList<>(store.contacts);
        ordered.sort(chats?(a,b)->Long.compare(b.last(),a.last()):(a,b)->a.name.compareToIgnoreCase(b.name));
        onlineLabels.clear();ArrayList<String> watch=new ArrayList<>();String q=contactFilter.trim().toLowerCase(Locale.ROOT);int visible=0;
        for(ChatStore.Contact c:ordered){
            if(c.groupOnly||c.isGroup()&&(!chats||c.groupState==GroupWire.DECLINED)||chats&&!c.chatVisible&&!c.isGroup())continue;
            String shortCode=c.isGroup()?"":Alias.shortCode(c.code);
            if(!q.isEmpty()&&!c.name.toLowerCase(Locale.ROOT).contains(q)&&!shortCode.contains(q)&&!(q.matches("[0-9-]+")&&ShortCodeFormat.digits(shortCode).contains(ShortCodeFormat.digits(q)))&&!(chats&&c.preview().toLowerCase(Locale.ROOT).contains(q)))continue;
            visible++;if(!c.isGroup()&&watch.size()<12)watch.add(c.code);
            LinearLayout item=row();item.setPadding(dp(15),dp(11),dp(15),dp(11));item.setMinimumHeight(dp(72));
            layout(item,contactAvatar(c,20),51,51);horizontalGap(item,13);
            LinearLayout details=column();LinearLayout title=row();
            TextView name=label(c.name,17,ink,true);name.setSingleLine(true);name.setEllipsize(TextUtils.TruncateAt.END);
            title.addView(name,new LinearLayout.LayoutParams(0,-2,1));horizontalGap(title,8);
            if(chats&&c.last()>0)layout(title,label(listTime(c.last()),11,c.unread>0?accent:muted,c.unread>0),-2,-2);
            if(!chats)layout(title,new Glyph(this,"chevron",muted),21,21);
            layout(details,title,-1,-2);gap(details,4);
            LinearLayout lower=row();String activity=chats?runtime.contactActivity(c):"";
            if(!activity.isEmpty()){TextView actLabel=label(activity,14,0xFF2E9E5A,false);actLabel.setSingleLine(true);actLabel.setEllipsize(TextUtils.TruncateAt.END);lower.addView(actLabel,new LinearLayout.LayoutParams(0,-2,1));}
            else{String previewText=chats?c.preview():(c.onion.isEmpty()?"Invito Onion necessario":Alias.shortCode(c.code));
            ChatStore.Message last=chats&&!c.messages.isEmpty()?c.messages.get(c.messages.size()-1):null;
            if(last!=null&&last.out&&last.revocation==DeleteWire.NONE){TextView mark=label(messageMark(last),13,messageMarkColor(last),true);mark.setContentDescription(messageMarkDescription(last));layout(lower,mark,-2,-2);horizontalGap(lower,4);}
            if(last!=null&&last.attachment()&&last.revocation==DeleteWire.NONE){layout(lower,new Glyph(this,LocationPacket.MIME.equals(last.mime)?"location":last.kind.equals("PHOTO")?"image":last.kind.equals("AUDIO")?"audio":"file",muted),19,19);horizontalGap(lower,4);}
            TextView preview=label(previewText,14,c.unread>0?ink:muted,false);preview.setSingleLine(true);preview.setEllipsize(TextUtils.TruncateAt.END);lower.addView(preview,new LinearLayout.LayoutParams(0,-2,1));}
            if(chats&&c.unread>0){horizontalGap(lower,7);TextView unread=centered(c.unread>99?"99+":String.valueOf(c.unread),11,Color.WHITE,true);unread.setMinWidth(dp(21));unread.setPadding(dp(5),0,dp(5),0);unread.setBackground(shape(primaryFill(),20));layout(lower,unread,-2,21);}
            else{TextView onlineBadge=label("●",11,accent,true);onlineBadge.setContentDescription("Online");onlineBadge.setVisibility(!c.isGroup()&&runtime.online(c)?View.VISIBLE:View.GONE);onlineLabels.put(c.code,onlineBadge);layout(lower,onlineBadge,-2,-2);}
            layout(details,lower,-1,-2);item.addView(details,new LinearLayout.LayoutParams(0,-2,1));
            item.setOnClickListener(v->{contactFilter="";openContact(c.code,c.name);});item.setOnLongClickListener(v->{contactMenu(v,c);return true;});
            layout(body,item,-1,-2);
        }
        runtime.watchContacts(watch);
        if(visible==0){LinearLayout empty=column();empty.setGravity(Gravity.CENTER);empty.setPadding(dp(28),dp(52),dp(28),dp(18));Glyph glyph=new Glyph(this,chats?"chat":"contacts",accent);glyph.setBackground(shape(mint,44));layout(empty,glyph,80,80);gap(empty,16);
            layout(empty,centered(!q.isEmpty()?"Nessun risultato":chats?"Le tue chat iniziano qui":"Aggiungi un contatto",21,ink,true),-1,-2);gap(empty,8);layout(empty,centered(!q.isEmpty()?"Prova un altro nome o codice.":"Condividi il tuo invito privato o aggiungi quello di un amico.",14,muted,false),-1,-2);gap(empty,20);
            if(q.isEmpty()){layout(empty,action("Mostra il mio invito",false,()->{screen=PROFILE;render();}),-1,-2);}layout(body,empty,-1,-2);}
    }

    private void renderProfile(){
        body.setGravity(Gravity.CENTER_HORIZONTAL);gap(body,7);
        FrameLayout avatarBox=new FrameLayout(this);View av=photoAvatar(runtime.profileName,38,runtime.ownAvatar);avatarBox.addView(av,new FrameLayout.LayoutParams(dp(112),dp(112),Gravity.TOP|Gravity.CENTER_HORIZONTAL));
        Glyph cam=iconButton("camera",Color.WHITE,true,"Modifica foto",()->chooseAvatar("","OWN_AVATAR"));FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(dp(37),dp(37),Gravity.BOTTOM|Gravity.RIGHT);avatarBox.addView(cam,cp);av.setOnClickListener(v->chooseAvatar("","OWN_AVATAR"));layout(body,avatarBox,120,120);gap(body,7);
        LinearLayout nameRow=row();nameRow.setGravity(Gravity.CENTER);layout(nameRow,label(runtime.profileName,24,ink,true),-2,-2);layout(nameRow,iconButton("edit",accent,false,"Modifica pseudonimo",()->editProfile(false)),40,40);layout(body,nameRow,-1,-2);gap(body,12);
        LinearLayout card=column();card.setGravity(Gravity.CENTER_HORIZONTAL);card.setPadding(dp(13),dp(15),dp(13),dp(14));card.setBackground(outline(surface,edge,18));
        layout(card,centered("Il tuo codice",13,muted,true),-1,-2);gap(card,4);
        TextView fingerprint=centered(Alias.shortCode(me.code),23,accent,true);fingerprint.setTextIsSelectable(true);layout(card,fingerprint,-1,-2);gap(card,4);
        layout(card,centered("Per riconoscerti, non per cercarti su Internet.",12,muted,false),-1,-2);gap(card,5);
        layout(card,action("Copia codice",false,()->copyPrivate(Alias.shortCode(me.code))),-1,-2);gap(card,12);
        layout(card,centered("Invito privato",18,ink,true),-1,-2);gap(card,8);
        FrameLayout qrWrap=new FrameLayout(this);qrWrap.setBackground(shape(Color.WHITE,8));profileQr=new ImageView(this);profileQr.setScaleType(ImageView.ScaleType.FIT_CENTER);profileQr.setContentDescription("Codice QR dell'invito privato");qrWrap.addView(profileQr,new FrameLayout.LayoutParams(-1,-1));profileQrHint=centered("Attendi Tor per generare il QR",14,hex("#52656D"),true);profileQrHint.setPadding(dp(16),0,dp(16),0);qrWrap.addView(profileQrHint,new FrameLayout.LayoutParams(-1,-1));qrWrap.setOnClickListener(v->share());layout(card,qrWrap,184,184);gap(card,12);
        LinearLayout buttons=row();TextView a=action("Condividi invito",true,this::share),b=action("Rigenera invito",false,this::rotateInvite);a.setTextSize(13);b.setTextSize(13);a.setPadding(dp(6),dp(9),dp(6),dp(9));b.setPadding(dp(6),dp(9),dp(6),dp(9));buttons.addView(a,new LinearLayout.LayoutParams(0,-2,1));horizontalGap(buttons,8);buttons.addView(b,new LinearLayout.LayoutParams(0,-2,1));layout(card,buttons,-1,-2);gap(card,9);
        layout(card,centered("Condividilo solo con una persona fidata.",11,muted,false),-1,-2);layout(body,card,-1,-2);gap(body,16);
        settingRow(body,"shield","Verifica la mia identità",Alias.shortCode(me.code),this::myIdentity);line(body);
        gap(body,10);layout(body,centered("YapOn 3.3",12,muted,false),-1,-2);updateStatus();
    }
    private boolean isSettingsPage(int page){return page==SETTINGS||page==PRIVACY||page==PROTECTION||page==QUARANTINE||page==NOTIFICATIONS||page==NETWORK||page==MAPS||page==PERMISSIONS||page==ABOUT||page==BACKUP;}
    private void openSettings(){if(!isSettingsPage(screen))settingsReturn=screen;screen=SETTINGS;render();}
    private void openNetwork(){if(!isSettingsPage(screen))settingsReturn=screen;screen=NETWORK;render();}
    private void settingsPage(int page){if(!isSettingsPage(screen))settingsReturn=screen;screen=page;render();}
    private void settingsBack(){if(screen==QUARANTINE)screen=PROTECTION;else if(screen==SETTINGS)screen=isSettingsPage(settingsReturn)?CHATS:settingsReturn;else screen=SETTINGS;render();}
    private void settingsHeader(String title){titleBar(title,this::settingsBack);scrollBody(18);}
    private LinearLayout settingsCard(LinearLayout parent){
        LinearLayout c=column();c.setPadding(dp(9),dp(3),dp(9),dp(3));c.setBackground(outline(surface,edge,15));layout(parent,c,-1,-2);gap(parent,14);return c;
    }
    private void sectionTitle(String title){layout(body,label(title,13,accent,true),-1,-2);gap(body,6);}
    private void renderSettings(){
        settingsHeader("Impostazioni");
        LinearLayout profile=row();profile.setPadding(dp(12),dp(12),dp(12),dp(12));profile.setBackground(outline(surface,edge,16));
        layout(profile,photoAvatar(runtime.profileName,22,runtime.ownAvatar),51,51);horizontalGap(profile,11);LinearLayout text=column();layout(text,label(runtime.profileName,19,ink,true),-1,-2);layout(text,label("Profilo e identità",13,muted,false),-1,-2);profile.addView(text,new LinearLayout.LayoutParams(0,-2,1));layout(profile,new Glyph(this,"chevron",muted),29,36);profile.setOnClickListener(v->{displayed=null;screen=PROFILE;render();});layout(body,profile,-1,-2);gap(body,16);
        sectionTitle("Privacy e sicurezza");LinearLayout privacy=settingsCard(body);
        settingRow(privacy,"lock","Privacy","Conferme, online, attività, screenshot",()->settingsPage(PRIVACY));line(privacy);
        settingRow(privacy,"shield","Antivirus",runtime.protection.enabled()?"Attivo · firme e quarantena":"Disattivato",()->settingsPage(PROTECTION));line(privacy);
        settingRow(privacy,"chat","Notifiche",runtime.notificationPreview?"Anteprime complete":"Anteprime private",()->settingsPage(NOTIFICATIONS));
        sectionTitle("Connessione e dispositivo");LinearLayout device=settingsCard(body);
        settingRow(device,"globe","Rete Tor e background",runtime.consent?(runtime.torReady?"Tor connesso":"Tor in attesa"):"Tor sospeso",this::openNetwork);line(device);
        settingRow(device,"contacts","Permessi Android","Microfono, foto, posizione e notifiche",()->settingsPage(PERMISSIONS));
        sectionTitle("Archiviazione");LinearLayout storage=settingsCard(body);
        settingRow(storage,"lock","Backup e ripristino","Chat, contatti e allegati · file locale cifrato",()->settingsPage(BACKUP));line(storage);
        String[] abNames={"Disattivato","Giornaliero","Settimanale","Mensile"};
        settingRow(storage,"refresh","Backup automatico",abNames[runtime.autoBackupInterval]+(runtime.lastBackup>0?" · ultimo: "+new SimpleDateFormat("dd MMM",Locale.ITALIAN).format(new Date(runtime.lastBackup)):""),this::pickAutoBackupInterval);
        sectionTitle("Aggiornamento");LinearLayout upd=settingsCard(body);
        switchRow(upd,"refresh","Controlla aggiornamenti all'avvio",runtime.updateCheck,()->{try{runtime.setUpdateCheck(!runtime.updateCheck);}catch(Exception e){showError("Impostazione non salvata.");}});line(upd);
        settingRow(upd,"download","Controlla ora","Verifica se è disponibile una nuova versione",()->{try{int vc=getPackageManager().getPackageInfo(getPackageName(),0).versionCode;AppUpdater.check(this,vc,false);}catch(Exception ignored){}});
        sectionTitle("Configurazione");LinearLayout config=settingsCard(body);
        settingRow(config,"edit","Configurazione guidata","Riapri il wizard e rivedi le preferenze",this::openSetupReview);line(config);
        settingRow(config,"info","Informazioni e diagnostica","Versione, fonti cartografiche, connessione",()->settingsPage(ABOUT));
        if(displayed!=null){final ChatStore.Contact current=displayed;sectionTitle("Chat corrente");LinearLayout chat=settingsCard(body);
            settingRow(chat,"trash","Cancella chat","Rimuovi la cronologia locale",()->deleteChat(current,false),danger);line(chat);settingRow(chat,"profile",current.isGroup()?"Abbandona gruppo":"Elimina contatto","Rimuovi la conversazione",()->deleteChat(current,true),danger);
        }
        layout(body,centered("YapOn 3.3",12,muted,false),-1,-2);
    }
    private void renderBackup(){
        titleBar("Backup e ripristino",()->{if(!runtime.backupBusy)settingsBack();});scrollBody(18);
        LinearLayout hero=settingsCard(body);hero.setGravity(Gravity.CENTER_HORIZONTAL);hero.setPadding(dp(16),dp(22),dp(16),dp(22));
        Glyph icon=new Glyph(this,"lock",accent);icon.setBackground(shape(mint,24));layout(hero,icon,64,64);gap(hero,12);
        layout(hero,centered("Il tuo archivio privato",20,ink,true),-1,-2);gap(hero,7);
        layout(hero,centered("Chat, contatti, gruppi, avatar e allegati in un unico file compresso e cifrato.",14,muted,false),-1,-2);gap(hero,16);
        backupLabel=centered("",14,ink,true);layout(hero,backupLabel,-1,-2);gap(hero,8);
        backupBar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);backupBar.setMax(100);
        backupBar.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));layout(hero,backupBar,-1,8);
        backupInfo=centered("",12,muted,false);gap(hero,10);layout(hero,backupInfo,-1,-2);
        LinearLayout operations=column();backupActions=operations;
        layout(operations,action("Crea backup",true,()->chooseBackup(false)),-1,50);gap(operations,10);
        layout(operations,action("Ripristina da file",false,()->chooseBackup(true)),-1,50);layout(body,operations,-1,-2);gap(body,18);
        wizardNote("shield","Solo questa installazione","La chiave rimane nel portachiavi Android. Il file non è leggibile da altri utenti e non funziona dopo disinstallazione, cancellazione dei dati o su un altro telefono. Nessun caricamento in rete.");
        gap(body,10);layout(body,label("Il ripristino sostituisce le chat e gli allegati attuali. I messaggi ancora in coda nel backup potranno essere reinviati. Le impostazioni di privacy restano quelle attuali.",13,muted,false),-1,-2);
        updateBackupUi();
    }
    private void updateBackupUi(){
        if(backupLabel==null||backupBar==null||backupInfo==null||backupActions==null)return;
        backupLabel.setText(runtime.backupStatus.isEmpty()?"Pronto per il backup":runtime.backupStatus);
        backupBar.setVisibility(runtime.backupBusy?View.VISIBLE:View.GONE);backupBar.setProgress(runtime.backupPercent);
        backupActions.setVisibility(runtime.backupBusy?View.GONE:View.VISIBLE);
        backupInfo.setText(runtime.lastBackup==0?"Nessun backup creato":("Ultimo backup: "+new SimpleDateFormat("dd MMM yyyy · HH:mm",Locale.ITALIAN).format(new Date(runtime.lastBackup))));
    }
    private void chooseBackup(boolean restore){
        if(runtime.backupBusy)return;
        Runnable picker=()->{try{
            Intent i=new Intent(restore?Intent.ACTION_OPEN_DOCUMENT:Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_LOCAL_ONLY,true);
            i.setType(restore?"*/*":"application/octet-stream");
            if(!restore)i.putExtra(Intent.EXTRA_TITLE,"YapOn-backup-"+new SimpleDateFormat("yyyy-MM-dd_HHmm",Locale.ROOT).format(new Date())+".yapbackup");
            startActivityForResult(i,restore?BACKUP_OPEN:BACKUP_CREATE);
        }catch(Exception e){showError("Gestore dei file non disponibile.");}};
        if(restore)dialogBuilder().setTitle("Ripristinare il backup?").setMessage("La cronologia, i contatti e gli allegati attuali verranno sostituiti solo dopo la verifica completa del file. La connessione sarà sospesa temporaneamente; al termine dovrai riaprire YapOn.").setNegativeButton("Annulla",null).setPositiveButton("Scegli file",(d,w)->picker.run()).show();
        else picker.run();
    }
    private void renderPrivacy(){
        settingsHeader("Privacy");sectionTitle("Informazioni condivise");LinearLayout card=settingsCard(body);
        switchRow(card,"chat","Conferme di lettura",runtime.readReceipts,()->{try{runtime.setReadReceipts(!runtime.readReceipts);render();}catch(Exception e){showError("Impostazione non salvata.");}});
        layout(card,label("Se disattivate, non invii e non ricevi nuove conferme di lettura.",12,muted,false),-1,-2);gap(card,8);line(card);
        switchRow(card,"profile","Mostra stato online",runtime.shareOnline,()->{try{runtime.setShareOnline(!runtime.shareOnline);render();}catch(Exception e){showError("Impostazione non salvata.");}});
        layout(card,label("Mostra quando usi YapOn e consente di vedere lo stato dei contatti.",12,muted,false),-1,-2);gap(card,8);line(card);
        switchRow(card,"chat","Indicatori di attività",runtime.shareActivity,()->{try{runtime.setShareActivity(!runtime.shareActivity);render();}catch(Exception e){showError("Impostazione non salvata.");}});
        layout(card,label("Mostra quando scrivi, registri o invii un allegato. Ricevi gli indicatori solo dai contatti che li hanno attivati.",12,muted,false),-1,-2);gap(card,8);line(card);
        switchRow(card,"image","Condivisione avatar",runtime.shareAvatar,this::toggleAvatarShare);
        sectionTitle("Protezione personale");LinearLayout security=settingsCard(body);
        settingRow(security,"lock","Protezione dello schermo",screenPrivate?"Screenshot bloccati":"Screenshot consentiti",this::toggleScreenPrivacy);line(security);
        settingRow(security,"shield","Verifica contatto","Confronta l’identità di un contatto",this::pickIdentity);line(security);
        settingRow(security,"qr","La mia identità",Alias.shortCode(me.code),this::myIdentity);
        layout(body,label("Tor riduce le informazioni esposte. Non garantisce anonimato assoluto.",12,muted,false),-1,-2);
    }
    private void renderNotifications(){
        settingsHeader("Notifiche");LinearLayout c=settingsCard(body);
        settingRow(c,"chat","Contenuto notifiche",runtime.notificationPreview?"Completa · mittente e messaggio":"Privata · senza mittente né testo",this::notificationContent);line(c);
        switchRow(c,"file","Avvisi trasferimenti",runtime.transferAlerts,()->{try{runtime.setTransferAlerts(!runtime.transferAlerts);render();}catch(Exception e){showError("Impostazione non salvata.");}});line(c);
        settingRow(c,"chat","Suono notifiche",ringtoneName(runtime.notificationSoundUri),this::pickAppNotificationSound);line(c);
        settingRow(c,"shield","Stato connessione Tor",channelStatus(ChatNotifications.SERVICE_CHANNEL)+" · gestisci nel sistema",()->notificationChannel(ChatNotifications.SERVICE_CHANNEL));line(c);
        settingRow(c,"chat","Avvisi messaggi privati",channelStatus(ChatNotifications.MESSAGE_CHANNEL),()->notificationChannel(ChatNotifications.MESSAGE_CHANNEL));line(c);
        settingRow(c,"chat","Messaggi con anteprima",channelStatus(ChatNotifications.PREVIEW_CHANNEL),()->notificationChannel(ChatNotifications.PREVIEW_CHANNEL));line(c);
        settingRow(c,"info","Notifiche Android",notificationPermissionStatus()+" · suoni e canali",this::notificationSettings);
        wizardNote("lock","Notifiche private","La modalità privata nasconde il nome e il contenuto. Toccando un avviso si apre la conversazione.");
    }
    private void openOutbox(){
        if(screen!=OUTBOX){outboxReturn=screen;outboxLimit=100;}
        closeAttachmentGallery();if(composer!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(composer.getWindowToken(),0);stopAudio();screen=OUTBOX;render();
    }
    private void backOutbox(){screen=outboxReturn==OUTBOX?CHATS:outboxReturn;render();}
    private void updateOutboxBadge(){if(outboxBadge==null)return;int n=runtime.pendingCount();outboxBadge.setText(n==1?"1 operazione in coda":n+" operazioni in coda");outboxBadge.setVisibility(n==0?View.GONE:View.VISIBLE);}
    private void renderOutbox(){titleBar("In coda",this::backOutbox);scrollBody(16);outboxRows=body;fillOutbox();}
    private void fillOutbox(){
        if(outboxRows==null||screen!=OUTBOX)return;
        outboxRows.removeAllViews();
        List<ChatRuntime.QueueItem> all=runtime.queueItems();ArrayList<ChatRuntime.QueueItem> sends=new ArrayList<>(),deletes=new ArrayList<>();
        for(ChatRuntime.QueueItem item:all)(item.deletion?deletes:sends).add(item);
        if(all.isEmpty()){LinearLayout empty=settingsCard(outboxRows);layout(empty,centered("Nessuna operazione in coda",18,ink,true),-1,-2);gap(empty,8);layout(empty,centered("Non hai invii o cancellazioni in attesa.",14,muted,false),-1,-2);return;}
        outboxSection("Invii in attesa",sends,false);
        outboxSection("Cancellazioni remote",deletes,true);
        layout(outboxRows,label("Le operazioni restano sul tuo telefono. Annullare interrompe i tentativi futuri, ma non può ritirare dati o richieste già ricevuti.",13,muted,false),-1,-2);
    }
    private void outboxSection(String title,List<ChatRuntime.QueueItem> items,boolean deletion){
        if(items.isEmpty())return;
        LinearLayout heading=row();heading.setGravity(Gravity.CENTER_VERTICAL);heading.addView(label(title+" · "+items.size(),17,ink,true),new LinearLayout.LayoutParams(0,-2,1));
        if(items.size()>1){TextView all=label("Annulla tutti",13,danger,true);all.setPadding(dp(10),dp(12),dp(4),dp(12));all.setOnClickListener(v->confirmQueueCancellation(new ArrayList<>(items),deletion));layout(heading,all,-2,-2);}
        layout(outboxRows,heading,-1,-2);gap(outboxRows,6);
        LinearLayout card=settingsCard(outboxRows);
        for(int i=0;i<Math.min(items.size(),outboxLimit);i++){
            ChatRuntime.QueueItem item=items.get(i);if(i>0)line(card);
            LinearLayout r=row();r.setGravity(Gravity.CENTER_VERTICAL);Glyph g=new Glyph(this,deletion?"trash":item.message!=null&&item.message.attachment()?"file":"chat",accent);layout(r,g,34,48);horizontalGap(r,8);
            LinearLayout details=column();TextView name=label(item.contact.name,15,ink,true);name.setSingleLine(true);name.setEllipsize(TextUtils.TruncateAt.END);layout(details,name,-1,-2);
            String preview=deletion?(item.message==null?"Richiesta senza avviso in chat":item.contact.revokeBlocked?"Destinatario da aggiornare":"In attesa di conferma"):(item.message==null?"Messaggio":item.message.preview());
            TextView desc=label(preview,13,muted,false);desc.setMaxLines(2);desc.setEllipsize(TextUtils.TruncateAt.END);layout(details,desc,-1,-2);r.addView(details,new LinearLayout.LayoutParams(0,-2,1));
            TextView cancel=label("Annulla",14,danger,true);cancel.setGravity(Gravity.CENTER);cancel.setPadding(dp(10),0,dp(8),0);cancel.setContentDescription((deletion?"Annulla cancellazione":"Annulla invio")+" a "+item.contact.name);cancel.setOnClickListener(v->confirmQueueCancellation(Collections.singletonList(item),deletion));layout(r,cancel,-2,48);
            r.setMinimumHeight(dp(64));layout(card,r,-1,-2);
        }
        if(items.size()>outboxLimit){gap(card,4);layout(card,action("Mostra altri",false,()->{outboxLimit+=100;fillOutbox();}),-1,-2);}
        gap(outboxRows,12);
    }
    private void confirmQueueCancellation(List<ChatRuntime.QueueItem> items,boolean deletion){
        if(items.isEmpty())return;String title=deletion?"Annulla cancellazione":"Annulla invio";
        if(items.size()>1)title=deletion?"Annulla "+items.size()+" cancellazioni":"Annulla "+items.size()+" invii";
        String note=deletion?"La richiesta non verrà più ritentata e il relativo avviso sarà rimosso. Non ripristina dati già cancellati sul destinatario.":"I messaggi o allegati non verranno più inviati e spariranno dalla chat. Se il destinatario aveva già ricevuto il contenuto, la sua copia potrebbe rimanere.";
        dialogBuilder().setTitle(title+"?").setMessage(note).setPositiveButton("Conferma",(d,w)->{
            int done=runtime.cancelQueueItems(items);if(screen==OUTBOX)fillOutbox();else clearSelection();
            if(done!=items.size())showError("Annullate "+done+" di "+items.size()+" operazioni: alcune potrebbero essere già state completate.");
        }).setNegativeButton("Indietro",null).show();
    }
    private void renderNetwork(){
        settingsHeader("Rete Tor e background");LinearLayout statusCard=row();statusCard.setPadding(dp(12),dp(10),dp(12),dp(10));statusCard.setBackground(shape(mint,14));layout(statusCard,new Glyph(this,"shield",accent),34,38);nodeView=label("",15,accent,true);statusCard.addView(nodeView,new LinearLayout.LayoutParams(0,-2,1));layout(body,statusCard,-1,-2);gap(body,12);
        LinearLayout c=settingsCard(body);
        switchRow(c,"globe","Rete Tor attiva",runtime.consent,()->setTorEnabled(!runtime.consent));line(c);
        settingRow(c,"refresh","Riavvia connessione","Riconnessione Tor",()->{if(!runtime.consent){askConsent();return;}if(runtime.running)runtime.restart();else ensureService();updateStatus();});line(c);
        switchRow(c,"refresh","Avvio automatico",runtime.autoStart,()->{try{runtime.setAutoStart(!runtime.autoStart);render();}catch(Exception e){showError("Impostazione non salvata.");}});
        layout(c,label("Dopo il primo sblocco e gli aggiornamenti. Tor sospeso o arresto forzato: nessun avvio automatico.",12,muted,false),-1,-2);gap(c,8);line(c);
        switchRow(c,"refresh","Ricerca messaggi in background",runtime.backgroundPull,()->{try{runtime.setBackgroundPull(!runtime.backgroundPull);render();}catch(Exception e){showError("Impostazione non salvata.");}});line(c);
        settingRow(c,"info","Ricezione a schermo spento",batteryExempt()?"Ottimizzazione batteria esclusa":"Consenti attività senza restrizioni",this::batterySettings);line(c);
        settingRow(c,"inbox","In coda","Gestisci invii e cancellazioni",this::openOutbox);line(c);
        settingRow(c,"info","Diagnostica Tor","Connessione e indirizzo Onion",this::diagnostics);
        wizardNote("shield","Connessioni private","Ricerca periodica solo tra contatti approvati e partecipanti autorizzati. Un contatto collegato può dedurre che sei raggiungibile anche se nascondi lo stato online. Android può sospendere il servizio; nessun ripiego fuori da Tor.");updateStatus();
    }
    private void renderMapSettings(){
        settingsHeader("Mappe offline");wizardNote("location","Cartografia inclusa","Le mappe sono già nell’app e vengono preparate automaticamente sul dispositivo. Nessun download, importazione o geocodifica online.");gap(body,14);
        LinearLayout c=settingsCard(body);
        settingRow(c,"globe","Copertura",BuiltinAtlas.coverage(this),()->dialogBuilder().setTitle("Copertura cartografica").setMessage(BuiltinAtlas.coverage(this)+"\n\nLa cartografia regionale non contiene tutte le vie e i numeri civici. Il pin rappresenta la coordinata GPS; il nome della località è un suggerimento.").setPositiveButton("OK",null).show());line(c);
        settingRow(c,"location","Anteprima mappa","Esplora una posizione di esempio, senza GPS",()->openAtlasViewer(42.5,12.5,false));line(c);
        settingRow(c,"file","Dati locali",BuiltinAtlas.size(this),()->dialogBuilder().setTitle("Dati cartografici").setMessage(BuiltinAtlas.size(this)+"\n\n"+BuiltinAtlas.WORLD_CREDIT+(BuiltinAtlas.hasDetail(this)?"\n© OpenStreetMap contributors (ODbL)":"")+"\n\nNessun dato della tua posizione viene usato per scaricare mappe.").setPositiveButton("OK",null).show());
        layout(body,label("Per navigare verso una posizione, puoi scegliere volontariamente un’app esterna. YapOn non può controllare la sua connessione Internet.",12,muted,false),-1,-2);
    }
    private void renderPermissions(){
        settingsHeader("Permessi Android");LinearLayout c=settingsCard(body);
        int gallery=GalleryAccess.access(this);
        settingRow(c,"chat","Notifiche",notificationPermissionStatus(),this::notificationSettings);line(c);
        settingRow(c,"mic","Microfono",granted(android.Manifest.permission.RECORD_AUDIO)?"Consentito":"Non consentito",this::appPermissionSettings);line(c);
        settingRow(c,"image","Foto",gallery==GalleryAccess.FULL?"Consentito":gallery==GalleryAccess.PARTIAL?"Foto selezionate":"Non consentito",this::appPermissionSettings);line(c);
        settingRow(c,"location","Posizione",granted(android.Manifest.permission.ACCESS_FINE_LOCATION)?"Precisa":granted(android.Manifest.permission.ACCESS_COARSE_LOCATION)?"Approssimativa":"Non consentita",this::appPermissionSettings);line(c);
        settingRow(c,"edit","Configurazione guidata","Rivedi tutti i permessi",this::openSetupReview);
        wizardNote("shield","Accessi limitati","Fotocamera, rubrica e documenti usano i selettori di Android. Il GPS viene richiesto quando scegli di inviare la posizione.");
    }
    private void renderAbout(){
        settingsHeader("Informazioni");LinearLayout brand=column();brand.setGravity(Gravity.CENTER_HORIZONTAL);layout(brand,mark(),76,76);gap(brand,10);layout(brand,centered(getString(R.string.app_name),27,ink,true),-1,-2);gap(brand,4);layout(brand,centered(getString(R.string.app_tagline),15,accent,true),-1,-2);gap(brand,5);layout(brand,centered("Versione 2.7",12,muted,false),-1,-2);layout(body,brand,-1,-2);gap(body,18);LinearLayout c=settingsCard(body);
        settingRow(c,"info","Diagnostica Tor","Stato rete e identità Onion",this::diagnostics);line(c);
        settingRow(c,"shield","Identità","Impronta e chiave pubblica",this::myIdentity);line(c);
        settingRow(c,"location","Crediti mappe","Natural Earth, GeoNames"+(BuiltinAtlas.hasDetail(this)?", OpenStreetMap":""),this::mapSettings);
        layout(body,label("Messaggistica distribuita con cifratura e servizi Onion. Nessun servizio centralizzato per le conversazioni.",13,muted,false),-1,-2);
    }
    private void torOptions(){dialogBuilder().setTitle("Rete Tor").setItems(new String[]{runtime.consent?"Sospendi Tor":"Attiva Tor","Riavvia Tor","Dettagli connessione"},(d,w)->{if(w==0)setTorEnabled(!runtime.consent);else if(w==1){if(runtime.running)runtime.restart();else ensureService();updateStatus();}else diagnostics();}).show();}
    private void diagnostics(){connectionDiagnostics(null);}
    private String connectionDetails(ChatStore.Contact contact){
        boolean unrestricted=false;try{unrestricted=getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName());}catch(Exception ignored){}
        String local=!runtime.networkAvailable?"Internet non disponibile":runtime.torReady?"Tor connesso":runtime.status;
        String publication=runtime.onionPublished?"Pubblicazione Onion confermata in questa sessione":runtime.torReady?"Pubblicazione Onion non ancora confermata":"Onion non pronto";
        String result="QUESTO TELEFONO\n"+local+"\n"+publication+"\nServizio: "+(runtime.running?"attivo":"non attivo")+"\nBatteria: "+(unrestricted?"ottimizzazione esclusa":"possibili restrizioni Android")+"\nRicerca messaggi: "+(runtime.backgroundPull?"attiva · circa 2 min per contatto":"solo ricezione passiva e invii in coda")+"\nInvii in attesa: "+runtime.queueCounts()[0]+"\nCancellazioni in attesa: "+runtime.queueCounts()[1];
        if(contact!=null)result+="\n\nDESTINATARIO · "+contact.name+"\n"+runtime.peerStatus(contact)+
            (runtime.lastPeerFailure(contact).isEmpty()||!runtime.peerStatus(contact).startsWith("Ricerca")&&!runtime.peerStatus(contact).startsWith("Verifica")?"":"\nUltimo errore: "+runtime.lastPeerFailure(contact));
        else if(runtime.torReady&&!runtime.onion.isEmpty())result+="\n\nIdentità Onion: "+runtime.onion+".onion";
        return result+"\n\nSolo Tor. Se il destinatario non è raggiungibile, i messaggi restano sul tuo telefono. Verifica che anche sull’altro dispositivo YapOn sia attivo e che le restrizioni batteria non lo sospendano.";
    }
    private void connectionDiagnostics(ChatStore.Contact c){
        AlertDialog.Builder builder=dialogBuilder().setTitle(c==null?"Diagnostica Tor":"Connessione con "+c.name).setMessage(connectionDetails(c)).setNegativeButton("Chiudi",null).setNeutralButton("Batteria",(d,w)->batterySettings());
        if(c!=null)builder.setPositiveButton("Riprova",null);
        AlertDialog dialog=builder.create();dialog.show();
        if(c!=null)dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{if(!runtime.consent){dialog.dismiss();askConsent();return;}ensureService();runtime.retry(c);dialog.setMessage(connectionDetails(c));});
        Runnable refresh=new Runnable(){public void run(){if(!dialog.isShowing()||isDestroyed())return;dialog.setMessage(connectionDetails(c));timer.postDelayed(this,1000);}};
        timer.postDelayed(refresh,1000);dialog.setOnDismissListener(d->timer.removeCallbacks(refresh));
    }
    private void myIdentity(){dialogBuilder().setTitle("La mia identità").setMessage(me.code+"\n\n"+(runtime.torReady?runtime.onion+".onion":"Tor non pronto")).setPositiveButton("Chiudi",null).show();}
    private void pickIdentity(){if(displayed!=null){showIdentity(displayed);return;}ArrayList<ChatStore.Contact> choices=new ArrayList<>();for(ChatStore.Contact c:store.contacts)if(!c.isGroup()&&!c.groupOnly)choices.add(c);if(choices.isEmpty()){showError("Aggiungi prima un contatto.");return;}startPicker("Verifica contatto",choices,1,selected->showIdentity(selected.get(0)));}
    private void settingRow(LinearLayout parent,String icon,String title,String subtitle,Runnable run){settingRow(parent,icon,title,subtitle,run,ink);}
    private void settingRow(LinearLayout parent,String icon,String title,String subtitle,Runnable run,int color){LinearLayout r=row();r.setMinimumHeight(dp(64));layout(r,new Glyph(this,icon,color),43,43);horizontalGap(r,8);LinearLayout text=column();layout(text,label(title,16,color,true),-1,-2);if(!subtitle.isEmpty())layout(text,label(subtitle,12,muted,false),-1,-2);r.addView(text,new LinearLayout.LayoutParams(0,-2,1));layout(r,new Glyph(this,"chevron",muted),29,36);r.setOnClickListener(v->run.run());layout(parent,r,-1,-2);}
    private void switchRow(LinearLayout parent,String icon,String title,boolean checked,Runnable run){LinearLayout r=row();layout(r,new Glyph(this,icon,ink),38,43);r.addView(label(title,16,ink,true),new LinearLayout.LayoutParams(0,-2,1));Switch sw=new Switch(this);sw.setChecked(checked);sw.setShowText(false);sw.setContentDescription(title);sw.setOnCheckedChangeListener((v,isChecked)->{run.run();});layout(r,sw,-2,48);r.setOnClickListener(v->sw.setChecked(!sw.isChecked()));layout(parent,r,-1,54);}
    private void updateProfileQr(){
        if(profileQr==null||profileQrHint==null)return;
        String key=runtime.torReady&&!runtime.onion.isEmpty()?runtime.onion+":"+runtime.inviteCap:"";
        if(key.equals(qrIdentity)&&!key.isEmpty())return;
        qrIdentity=key;
        if(key.isEmpty()){profileQr.setImageDrawable(null);profileQrHint.setVisibility(View.VISIBLE);profileQrHint.setText(runtime.consent?"Attendi Tor per generare il QR":"Tor sospeso");return;}
        try{profileQr.setImageBitmap(QrCode.render(this,TorInvite.make(me,runtime.onion,runtime.inviteCap),480));profileQrHint.setVisibility(View.GONE);}catch(Exception e){android.util.Log.e("YapOn","QR invite failed: onion="+runtime.onion+" cap="+(runtime.inviteCap!=null?runtime.inviteCap.length():"null")+" me="+(me!=null),e);qrIdentity="";profileQr.setImageDrawable(null);profileQrHint.setVisibility(View.VISIBLE);profileQrHint.setText("Invito non disponibile");}
    }

    private void renderChat(){
        LinearLayout head=row();normalChatHeader=head;head.setPadding(dp(4),dp(5),dp(7),dp(5));head.setBackgroundColor(bg);
        layout(head,iconButton("back",ink,false,"Torna alle chat",this::leaveChat),43,48);
        View headAvatar=contactAvatar(displayed,15);headAvatar.setOnClickListener(v->contactDetails(displayed));layout(head,headAvatar,43,43);horizontalGap(head,10);
        LinearLayout title=column();chatTitle=label(displayed.name,17,ink,true);chatTitle.setSingleLine(true);chatTitle.setEllipsize(TextUtils.TruncateAt.END);layout(title,chatTitle,-1,-2);
        String activity=runtime.contactActivity(displayed);
        if(!activity.isEmpty()){TextView actSub=label(activity,12,0xFF2E9E5A,false);actSub.setSingleLine(true);layout(title,actSub,-1,-2);}
        else if(!displayed.isGroup()&&runtime.online(displayed)){layout(title,label("Online",12,0xFF2E9E5A,false),-1,-2);}
        else if(!displayed.isGroup()&&displayed.lastSeen>0&&runtime.shareOnline){layout(title,label(lastSeenText(displayed.lastSeen),12,muted,false),-1,-2);}
        head.addView(title,new LinearLayout.LayoutParams(0,-2,1));title.setOnClickListener(v->contactDetails(displayed));
        if(!displayed.isGroup()&&!displayed.groupOnly&&"-".equals(displayed.inviteCap)){
            layout(head,iconButton("phone",ink,false,"Chiamata vocale",()->startCall(false)),43,48);
            layout(head,iconButton("videocam",ink,false,"Videochiamata",()->startCall(true)),43,48);
        }
        Glyph chatMore=iconButton("more",ink,false,"Menu conversazione",()->{});chatMore.setOnClickListener(v->chatMenu(v));layout(head,chatMore,43,48);layout(root,head,-1,-2);line(root);updateStatus();
        messageScroll=new ScrollView(this);messageScroll.setFillViewport(true);
        View scrollDownBtn=buildScrollDownButton();
        messageScroll.setOnScrollChangeListener((v,x,y,oldX,oldY)->{scheduleVisibleScan();if(messageList!=null){boolean atBottom=messageList.getHeight()-messageScroll.getHeight()-y<dp(80);scrollDownBtn.setVisibility(atBottom?View.GONE:View.VISIBLE);}});
        messageScroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,orr,ob)->{
            if(v==messageScroll&&messageList!=null&&ob>ot&&b-t!=ob-ot&&messageList.getHeight()-(ob-ot)-messageScroll.getScrollY()<dp(50))
                messageScroll.scrollTo(0,Math.max(0,messageList.getHeight()-messageScroll.getHeight()));
            scheduleVisibleScan();
        });{String wpImage=night?runtime.wallpaperImageDark:runtime.wallpaperImageLight;
        if(!wpImage.isEmpty()&&new java.io.File(wpImage).exists()){
            try{Bitmap bmp=BitmapFactory.decodeFile(wpImage);if(bmp!=null){android.graphics.drawable.BitmapDrawable bd=new android.graphics.drawable.BitmapDrawable(getResources(),bmp);bd.setGravity(Gravity.FILL);messageScroll.setBackground(bd);}else throw new Exception();}
            catch(Exception e){messageScroll.setBackground(new VeyloWallpaper(chatBg,night,getResources().getDisplayMetrics().density,VeyloWallpaper.STYLE_MESH));}
        }else{int wpColor=night?runtime.wallpaperDark:runtime.wallpaperLight;int wpStyle=night?runtime.wallpaperStyleDark:runtime.wallpaperStyleLight;messageScroll.setBackground(new VeyloWallpaper(wpColor!=-1?wpColor:chatBg,night,getResources().getDisplayMetrics().density,wpColor!=-1?wpStyle:VeyloWallpaper.STYLE_MESH));}}messageList=column();messageList.setPadding(dp(12),dp(8),dp(12),dp(10));messageScroll.addView(messageList);
        FrameLayout chatArea=new FrameLayout(this);chatArea.addView(messageScroll,new FrameLayout.LayoutParams(-1,-1));
        FrameLayout.LayoutParams fabLp=new FrameLayout.LayoutParams(dp(40),dp(40),Gravity.BOTTOM|Gravity.RIGHT);fabLp.setMargins(0,0,dp(12),dp(12));
        chatArea.addView(scrollDownBtn,fabLp);scrollDownBtn.setVisibility(View.GONE);
        root.addView(chatArea,new LinearLayout.LayoutParams(-1,0,1));refreshMessages();
        final ChatStore.Contact typingContact=displayed;composerContact=displayed.code;
        dynamicComposer=new DynamicComposer(this,night,surface,ink,muted,edge,accent,primaryFill(),secondary,danger,chatBg,
            drafts.getOrDefault(composerContact,""),videoCompose,recentEmoji,new DynamicComposer.Actions(){
                public void send(){if(attachmentTarget(typingContact.code))MainActivity.this.send();}
                public void attachments(){if(attachmentTarget(typingContact.code))attachmentSheet();}
                public void audio(){if(canRecord(typingContact.code)){stopAudio();media.record(typingContact.code);}}
                public void video(){if(attachmentTarget(typingContact.code))media.captureVideo(typingContact.code);}
                public void cancelRecording(){media.finishRecord(false);}
                public void sendRecording(){if(canRecord(typingContact.code)&&media.recordingTarget().equals(typingContact.code))media.finishRecord(true);else media.finishRecord(false);}
                public void typing(boolean active){if(resumed&&screen==CHATS&&displayed==typingContact)runtime.typing(typingContact,active);}
                public void mediaMode(boolean video){videoCompose=video;}
                public void geometryChanged(){scheduleVisibleScan();}
            });
        composer=dynamicComposer.editor;layout(root,dynamicComposer,-1,-2);
        if(media.isRecording()&&media.recordingTarget().equals(typingContact.code))dynamicComposer.recording(true,media.recordingSince());
    }
    private void contactDetails(ChatStore.Contact c){if(c==null)return;if(c.isGroup()){groupDetails(c);return;}
        Dialog dialog=fullScreenDialog();
        LinearLayout root=column();root.setBackgroundColor(bg);
        LinearLayout header=column();header.setBackgroundColor(headerColor);header.setGravity(Gravity.CENTER_HORIZONTAL);header.setPadding(dp(16),dp(12),dp(16),dp(20));
        LinearLayout topBar=row();topBar.setGravity(Gravity.CENTER_VERTICAL);
        Glyph back=new Glyph(this,"back",Color.WHITE);back.setOnClickListener(v->dialog.dismiss());layout(topBar,back,32,32);topBar.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
        layout(header,topBar,-1,-2);gap(header,12);
        View av=contactAvatar(c,36);layout(header,av,120,120);gap(header,12);
        TextView nameV=centered(c.name,22,Color.WHITE,true);layout(header,nameV,-1,-2);gap(header,4);
        TextView codeV=centered(Alias.shortCode(c.code),13,0xBBFFFFFF,false);layout(header,codeV,-1,-2);gap(header,16);
        boolean canCall=!c.groupOnly&&"-".equals(c.inviteCap);
        if(canCall){
            LinearLayout actions=row();actions.setGravity(Gravity.CENTER);
            actions.addView(detailActionBtn("phone","Chiama",()->{dialog.dismiss();displayed=c;startCall(false);}));horizontalGap(actions,24);
            actions.addView(detailActionBtn("videocam","Video",()->{dialog.dismiss();displayed=c;startCall(true);}));horizontalGap(actions,24);
            actions.addView(detailActionBtn("search","Cerca",()->{dialog.dismiss();if(displayed==c&&composer!=null)composer.requestFocus();}));
            layout(header,actions,-1,-2);
        }
        root.addView(header,new LinearLayout.LayoutParams(-1,-2));
        ScrollView scroll=new ScrollView(this);LinearLayout body=column();body.setPadding(dp(16),dp(8),dp(16),dp(16));scroll.addView(body);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        gap(body,8);
        int photoCount=0,videoCount=0,docCount=0,linkCount=0;
        for(ChatStore.Message m:c.messages){if(m.revocation!=DeleteWire.NONE)continue;if(m.attachment()){if("PHOTO".equals(m.kind)&&m.mime.startsWith("image/"))photoCount++;else if("PHOTO".equals(m.kind)&&m.mime.startsWith("video/"))videoCount++;else if("FILE".equals(m.kind)||"AUDIO".equals(m.kind))docCount++;}else if(!m.text.startsWith("CALL:")&&CardCodec.parse(m.text)==null){java.util.regex.Matcher mt=java.util.regex.Pattern.compile("https?://[^\\s]+").matcher(m.text);while(mt.find())linkCount++;}}
        int totalMedia=photoCount+videoCount+docCount+linkCount;
        settingRow(body,"image","File multimediali, link e documenti",totalMedia+" elementi",()->{dialog.dismiss();showChatMedia(c);});line(body);
        settingRow(body,"chat","Suono notifiche",c.notificationSound.isEmpty()||"default".equals(c.notificationSound)?"Predefinito app":ringtoneName(c.notificationSound),()->{dialog.dismiss();ringtoneContact=c;pickContactNotificationSound(c);});line(body);
        settingRow(body,"shield","Verifica identità","Confronta la chiave completa",()->{dialog.dismiss();showIdentity(c);});line(body);
        if(runtime.directIntroPeer(c)){
            settingRow(body,"person_add","Presenta un contatto","Scegli chi fargli conoscere",()->{dialog.dismiss();presentTo(c);});line(body);
            settingRow(body,"contacts","Chiedi un contatto","Chiedi una presentazione",()->{dialog.dismiss();confirmAskIntro(c);});line(body);
        }
        gap(body,16);
        settingRow(body,"trash","Cancella chat","Elimina cronologia locale",()->{dialog.dismiss();deleteChat(c,false);},danger);line(body);
        settingRow(body,"profile","Elimina contatto","Rimuovi dalla rubrica YapOn",()->{dialog.dismiss();deleteChat(c,true);},danger);
        dialog.setContentView(root);showFullScreenDialog(dialog);
    }
    private Dialog fullScreenDialog(){
        Dialog d=new Dialog(this,android.R.style.Theme_DeviceDefault_NoActionBar);d.setCancelable(true);
        d.setOnDismissListener(x->{getWindow().setStatusBarColor(bg);getWindow().getDecorView().setSystemUiVisibility(night?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);});
        return d;
    }
    private void showFullScreenDialog(Dialog d){
        d.show();if(d.getWindow()!=null){d.getWindow().setLayout(-1,-1);d.getWindow().setStatusBarColor(headerColor);d.getWindow().setNavigationBarColor(bg);d.getWindow().getDecorView().setSystemUiVisibility(0);}
    }
    private LinearLayout detailActionBtn(String icon,String lbl,Runnable run){
        LinearLayout col=column();col.setGravity(Gravity.CENTER_HORIZONTAL);col.setOnClickListener(v->run.run());
        Glyph g=new Glyph(this,icon,accent);g.setBackground(shape(0x33FFFFFF,30));g.setPadding(dp(14),dp(14),dp(14),dp(14));layout(col,g,48,48);
        gap(col,4);layout(col,centered(lbl,12,Color.WHITE,false),-2,-2);return col;
    }
    private void showChatMedia(ChatStore.Contact c){
        ArrayList<ChatStore.Message> photos=new ArrayList<>(),videos=new ArrayList<>(),docs=new ArrayList<>();
        ArrayList<String> links=new ArrayList<>();
        for(ChatStore.Message m:c.messages){
            if(m.revocation!=DeleteWire.NONE)continue;
            if(m.attachment()){
                if(m.mime!=null&&m.mime.startsWith("image/"))photos.add(m);
                else if(m.mime!=null&&m.mime.startsWith("video/"))videos.add(m);
                else if("FILE".equals(m.kind)||"AUDIO".equals(m.kind))docs.add(m);
            }else if(!m.text.startsWith("CALL:")&&CardCodec.parse(m.text)==null){
                java.util.regex.Matcher matcher=java.util.regex.Pattern.compile("https?://[^\\s]+").matcher(m.text);
                while(matcher.find())links.add(matcher.group());
            }
        }
        Dialog dialog=fullScreenDialog();
        LinearLayout root=column();root.setBackgroundColor(bg);
        LinearLayout topBar=row();topBar.setBackgroundColor(headerColor);topBar.setPadding(dp(12),dp(10),dp(12),dp(10));topBar.setGravity(Gravity.CENTER_VERTICAL);
        Glyph back=new Glyph(this,"back",Color.WHITE);back.setOnClickListener(v->dialog.dismiss());layout(topBar,back,32,32);horizontalGap(topBar,12);
        layout(topBar,label("Tutti i media",20,Color.WHITE,true),-2,-2);
        layout(root,topBar,-1,-2);
        String[] tabs={"Foto","Video","Doc","Link"};
        int[] selectedTab={0};
        LinearLayout tabRow=row();tabRow.setBackgroundColor(headerColor);tabRow.setPadding(dp(8),0,dp(8),dp(8));
        LinearLayout content=column();content.setPadding(dp(2),dp(4),dp(2),dp(8));
        ScrollView scroll=new ScrollView(this);scroll.addView(content);
        int thumbSize=(getResources().getDisplayMetrics().widthPixels-dp(8))/4;
        java.text.SimpleDateFormat monthFmt=new java.text.SimpleDateFormat("MMMM yyyy",Locale.ITALIAN);
        Runnable[] refresh={null};
        refresh=new Runnable[]{()->{
            content.removeAllViews();
            for(int i=0;i<tabRow.getChildCount();i++){View tv=tabRow.getChildAt(i);if(tv instanceof TextView){((TextView)tv).setTextColor(i==selectedTab[0]?Color.WHITE:0xBBFFFFFF);tv.setBackground(i==selectedTab[0]?shape(accent,20):null);}}
            if(selectedTab[0]==0){
                if(photos.isEmpty()){gap(content,40);layout(content,centered("Nessuna foto",15,muted,false),-1,-2);return;}
                String lastMonth="";LinearLayout gridRow=null;int col=0;
                for(int i=photos.size()-1;i>=Math.max(0,photos.size()-200);i--){
                    ChatStore.Message m=photos.get(i);String month=monthFmt.format(new java.util.Date(m.time)).toUpperCase(Locale.ITALIAN);
                    if(!month.equals(lastMonth)){lastMonth=month;layout(content,mediaMonthLabel(month),-1,-2);gridRow=null;col=0;}
                    if(col%4==0){gridRow=row();gridRow.setPadding(dp(1),0,dp(1),0);layout(content,gridRow,-1,-2);col=0;}
                    FrameLayout cell=new FrameLayout(this);cell.setBackgroundColor(edge);
                    ImageView img=new ImageView(this);img.setScaleType(ImageView.ScaleType.CENTER_CROP);img.setBackgroundColor(secondary);cell.addView(img,new FrameLayout.LayoutParams(-1,-1));
                    loadThumb(m.meta(),m.size>FileWire.AVATAR_LIMIT?FileWire.AVATAR_LIMIT*4:(int)m.size,thumbSize,img);
                    final ChatStore.Message fm=m;cell.setOnClickListener(v->openAttachment(fm));
                    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(thumbSize,thumbSize);lp.setMargins(dp(1),dp(1),dp(1),dp(1));gridRow.addView(cell,lp);col++;
                }
            }else if(selectedTab[0]==1){
                if(videos.isEmpty()){gap(content,40);layout(content,centered("Nessun video",15,muted,false),-1,-2);return;}
                String lastMonth="";LinearLayout gridRow=null;int col=0;
                for(int i=videos.size()-1;i>=Math.max(0,videos.size()-200);i--){
                    ChatStore.Message m=videos.get(i);String month=monthFmt.format(new java.util.Date(m.time)).toUpperCase(Locale.ITALIAN);
                    if(!month.equals(lastMonth)){lastMonth=month;layout(content,mediaMonthLabel(month),-1,-2);gridRow=null;col=0;}
                    if(col%4==0){gridRow=row();gridRow.setPadding(dp(1),0,dp(1),0);layout(content,gridRow,-1,-2);col=0;}
                    FrameLayout cell=new FrameLayout(this);cell.setBackgroundColor(secondary);
                    Glyph play=new Glyph(this,"play",Color.WHITE);play.setBackground(shape(0x88000000,20));
                    FrameLayout.LayoutParams center=new FrameLayout.LayoutParams(dp(32),dp(32),Gravity.CENTER);cell.addView(play,center);
                    final ChatStore.Message fm=m;cell.setOnClickListener(v->openAttachment(fm));
                    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(thumbSize,thumbSize);lp.setMargins(dp(1),dp(1),dp(1),dp(1));gridRow.addView(cell,lp);col++;
                }
            }else if(selectedTab[0]==2){
                if(docs.isEmpty()){gap(content,40);layout(content,centered("Nessun documento",15,muted,false),-1,-2);return;}
                for(int i=docs.size()-1;i>=Math.max(0,docs.size()-100);i--){
                    ChatStore.Message m=docs.get(i);LinearLayout r=row();r.setPadding(dp(12),dp(10),dp(12),dp(10));r.setGravity(Gravity.CENTER_VERTICAL);
                    Glyph icon=new Glyph(this,"AUDIO".equals(m.kind)?"mic":"file",accent);layout(r,icon,36,36);horizontalGap(r,12);
                    LinearLayout info=column();layout(info,label(m.name,15,ink,false),-1,-2);layout(info,label(sizeText(m.size)+" · "+new java.text.SimpleDateFormat("dd/MM/yy",Locale.ITALIAN).format(new java.util.Date(m.time)),12,muted,false),-1,-2);
                    r.addView(info,new LinearLayout.LayoutParams(0,-2,1));
                    final ChatStore.Message fm=m;r.setOnClickListener(v->openAttachment(fm));layout(content,r,-1,-2);line(content);
                }
            }else{
                if(links.isEmpty()){gap(content,40);layout(content,centered("Nessun link",15,muted,false),-1,-2);return;}
                for(int i=links.size()-1;i>=Math.max(0,links.size()-100);i--){
                    String link=links.get(i);LinearLayout r=row();r.setPadding(dp(12),dp(10),dp(12),dp(10));r.setGravity(Gravity.CENTER_VERTICAL);
                    Glyph icon=new Glyph(this,"link",accent);layout(r,icon,36,36);horizontalGap(r,12);
                    TextView tv=label(link,14,accent,false);tv.setMaxLines(2);tv.setEllipsize(android.text.TextUtils.TruncateAt.END);r.addView(tv,new LinearLayout.LayoutParams(0,-2,1));
                    r.setOnClickListener(v->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(link)));}catch(Exception e){showError("Non è possibile aprire il link.");}});
                    layout(content,r,-1,-2);line(content);
                }
            }
        }};
        for(int i=0;i<tabs.length;i++){final int idx=i;final Runnable r=refresh[0];
            TextView tv=label(tabs[i],14,i==0?Color.WHITE:0xBBFFFFFF,true);tv.setGravity(Gravity.CENTER);tv.setPadding(dp(12),dp(8),dp(12),dp(8));
            if(i==0)tv.setBackground(shape(accent,20));
            tv.setOnClickListener(v->{selectedTab[0]=idx;r.run();});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);tabRow.addView(tv,lp);
        }
        layout(root,tabRow,-1,-2);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));refresh[0].run();
        dialog.setContentView(root);showFullScreenDialog(dialog);
    }
    private TextView mediaMonthLabel(String month){
        TextView v=label(month,13,muted,true);v.setPadding(dp(10),dp(12),dp(10),dp(4));return v;
    }
    private void openAttachment(ChatStore.Message m){
        if(m.mime!=null&&(m.mime.startsWith("image/")||m.mime.startsWith("video/"))){
            ChatStore.Contact c=displayed;if(c==null)for(ChatStore.Contact ct:store.contacts){for(ChatStore.Message msg:ct.messages)if(msg.id.equals(m.id)){c=ct;break;}if(c!=null)break;}
            if(c!=null){MediaViewerActivity.show(this,c,m,c.name);return;}
        }
        try{media.open(m.meta(),m.name,m.mime);}catch(Exception e){showError("Allegato non disponibile.");}
    }

    private void renderCallsList(LinearLayout list){
        list.setPadding(dp(12),dp(8),dp(12),dp(16));
        ArrayList<ChatStore.Message> calls=new ArrayList<>();ArrayList<ChatStore.Contact> callContacts=new ArrayList<>();
        for(ChatStore.Contact ct:runtime.store.contacts)for(ChatStore.Message m:ct.messages)if(m.text.startsWith("CALL:")){calls.add(m);callContacts.add(ct);}
        if(calls.isEmpty()){TextView empty=label("Nessuna chiamata",15,muted,false);empty.setGravity(Gravity.CENTER);empty.setPadding(0,dp(40),0,0);layout(list,empty,-1,-2);return;}
        Integer[] idx=new Integer[calls.size()];for(int i=0;i<idx.length;i++)idx[i]=i;java.util.Arrays.sort(idx,(a,b)->Long.compare(calls.get(b).time,calls.get(a).time));
        java.text.SimpleDateFormat fmt=new java.text.SimpleDateFormat("dd/MM HH:mm",java.util.Locale.ITALIAN);
        for(int ii=0;ii<Math.min(idx.length,200);ii++){int ci=idx[ii];ChatStore.Message m=calls.get(ci);ChatStore.Contact ct=callContacts.get(ci);
            String[]cp=m.text.split(":",6);boolean isVideo=cp.length>=2&&cp[1].equals("V");boolean outgoing=cp.length>=3&&cp[2].equals("O");
            int endReason=cp.length>=4?Integer.parseInt(cp[3]):0;boolean isMissed=endReason==CallManager.END_MISSED;
            String callLabel=cp.length>=6?cp[5]:(isVideo?"Videochiamata":"Chiamata");
            LinearLayout row=row();row.setPadding(dp(4),dp(10),dp(4),dp(10));row.setGravity(Gravity.CENTER_VERTICAL);
            View av=contactAvatar(ct,12);layout(row,av,40,40);horizontalGap(row,12);
            LinearLayout info=column();TextView nameV=label(ct.name,16,ink,true);layout(info,nameV,-1,-2);
            LinearLayout sub=row();sub.setGravity(Gravity.CENTER_VERTICAL);
            layout(sub,new Glyph(this,isVideo?"videocam":"phone",isMissed?danger:muted),16,16);horizontalGap(sub,4);
            String dir=outgoing?"In uscita":isMissed?"Persa":"In entrata";
            layout(sub,label(dir+" · "+callLabel,12,isMissed?danger:muted,false),-2,-2);
            layout(info,sub,-1,-2);
            row.addView(info,new LinearLayout.LayoutParams(0,-2,1));
            layout(row,label(fmt.format(new java.util.Date(m.time)),11,muted,false),-2,-2);
            final ChatStore.Contact target=ct;final boolean vid=isVideo;
            row.setOnClickListener(v->{displayed=target;startCall(vid);});
            layout(list,row,-1,-2);
            if(ii<idx.length-1){View divider=new View(this);divider.setBackgroundColor(edge);layout(list,divider,-1,1);}
        }
    }
    private void renderCallsScreen(){
        LinearLayout h=row();h.setBackgroundColor(headerColor);h.setPadding(dp(13),0,dp(3),0);
        layout(h,mark(),34,34);horizontalGap(h,4);TextView word=label("Chiamate",22,Color.WHITE,true);h.addView(word,new LinearLayout.LayoutParams(0,-2,1));
        layout(root,h,-1,58);
        LinearLayout tabs=row();String[] names={"Chat","Contatti","Chiamate","Profilo"};String[] icons={"chat","contacts","phone","profile"};int[] screens={CHATS,CONTACTS,CALLS,PROFILE};
        for(int i=0;i<names.length;i++){final int scr=screens[i];LinearLayout tab=column();tab.setGravity(Gravity.CENTER);int color=screen==scr?accent:muted;
            layout(tab,new Glyph(this,icons[i],color),32,30);layout(tab,centered(names[i],12,color,true),-1,22);View bar=new View(this);bar.setBackgroundColor(screen==scr?accent:edge);layout(tab,bar,-1,2);tab.setContentDescription(names[i]);tab.setSelected(screen==scr);tab.setOnClickListener(v->{screen=scr;contactFilter="";if(scr==CALLS)runtime.missedCalls=0;render();});tabs.addView(tab,new LinearLayout.LayoutParams(0,dp(54),1));}layout(root,tabs,-1,54);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);LinearLayout list=column();list.setPadding(dp(12),dp(8),dp(12),dp(16));scroll.addView(list);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        ArrayList<ChatStore.Message> calls=new ArrayList<>();ArrayList<ChatStore.Contact> callContacts=new ArrayList<>();
        for(ChatStore.Contact ct:runtime.store.contacts)for(ChatStore.Message m:ct.messages)if(m.text.startsWith("CALL:")){calls.add(m);callContacts.add(ct);}
        if(calls.isEmpty()){TextView empty=label("Nessuna chiamata",15,muted,false);empty.setGravity(Gravity.CENTER);empty.setPadding(0,dp(40),0,0);layout(list,empty,-1,-2);return;}
        // sort by time descending
        Integer[] idx=new Integer[calls.size()];for(int i=0;i<idx.length;i++)idx[i]=i;java.util.Arrays.sort(idx,(a,b)->Long.compare(calls.get(b).time,calls.get(a).time));
        java.text.SimpleDateFormat fmt=new java.text.SimpleDateFormat("dd/MM HH:mm",java.util.Locale.ITALIAN);
        for(int ii=0;ii<Math.min(idx.length,200);ii++){int ci=idx[ii];ChatStore.Message m=calls.get(ci);ChatStore.Contact ct=callContacts.get(ci);
            String[]cp=m.text.split(":",6);boolean isVideo=cp.length>=2&&cp[1].equals("V");boolean outgoing=cp.length>=3&&cp[2].equals("O");
            int endReason=cp.length>=4?Integer.parseInt(cp[3]):0;boolean isMissed=endReason==CallManager.END_MISSED;
            String callLabel=cp.length>=6?cp[5]:(isVideo?"Videochiamata":"Chiamata");
            LinearLayout row=row();row.setPadding(dp(4),dp(10),dp(4),dp(10));row.setGravity(Gravity.CENTER_VERTICAL);
            View av=contactAvatar(ct,12);layout(row,av,40,40);horizontalGap(row,12);
            LinearLayout info=column();TextView nameV=label(ct.name,16,ink,true);layout(info,nameV,-1,-2);
            LinearLayout sub=row();sub.setGravity(Gravity.CENTER_VERTICAL);
            layout(sub,new Glyph(this,isVideo?"videocam":"phone",isMissed?danger:muted),16,16);horizontalGap(sub,4);
            String dir=outgoing?"In uscita":isMissed?"Persa":"In entrata";
            layout(sub,label(dir+" · "+callLabel,12,isMissed?danger:muted,false),-2,-2);
            layout(info,sub,-1,-2);
            row.addView(info,new LinearLayout.LayoutParams(0,-2,1));
            layout(row,label(fmt.format(new java.util.Date(m.time)),11,muted,false),-2,-2);
            final ChatStore.Contact target=ct;final boolean vid=isVideo;
            row.setOnClickListener(v->{displayed=target;startCall(vid);});
            layout(list,row,-1,-2);
            if(ii<idx.length-1){View divider=new View(this);divider.setBackgroundColor(edge);layout(list,divider,-1,1);}
        }
    }
    private static final int CALL_PERMS=501;
    private boolean pendingCallVideo;
    private void startCall(boolean video){
        if(displayed==null||runtime.callManager!=null&&runtime.callManager.state!=CallManager.IDLE)return;
        java.util.List<String> need=new java.util.ArrayList<>();
        if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED)need.add(android.Manifest.permission.RECORD_AUDIO);
        if(video&&checkSelfPermission(android.Manifest.permission.CAMERA)!=android.content.pm.PackageManager.PERMISSION_GRANTED)need.add(android.Manifest.permission.CAMERA);
        if(!need.isEmpty()){pendingCallVideo=video;requestPermissions(need.toArray(new String[0]),CALL_PERMS);return;}
        doStartCall(video);
    }
    private void doStartCall(boolean video){
        if(displayed==null||runtime.callManager!=null&&runtime.callManager.state!=CallManager.IDLE)return;
        runtime.initCallManager();runtime.callManager.contactCode=displayed.code;runtime.setCallSession(displayed.code);runtime.callManager.startCall(video);
        runtime.launchCallScreen(displayed.code,video,false);
    }
    private final Runnable deferredChatRefresh=()->{if(resumed&&this.picker==null)refreshMessages();};
    private void scheduleChatRefresh(){timer.removeCallbacks(deferredChatRefresh);timer.postDelayed(deferredChatRefresh,65);}
    private void refreshMessages(){
        if(displayed==null){if(contactRows!=null&&screen!=2){contactRows.removeAllViews();renderContacts(screen==0);}return;}
        if(messageList==null)return;
        if(!selectedIds.isEmpty()){HashSet<String> existing=new HashSet<>();for(ChatStore.Message m:displayed.messages)existing.add(m.id);if(selectedIds.retainAll(existing))closeActionMenu();updateSelectionHeader();}
        final ScrollView scrolling=messageScroll;final ChatStore.Contact contact=displayed;
        final boolean first=messageList.getChildCount()==0;final int oldY=scrolling.getScrollY();
        final boolean atBottom=messageList.getHeight()-scrolling.getHeight()-oldY<dp(50);
        String newest=contact.messages.isEmpty()?"":contact.messages.get(contact.messages.size()-1).id;
        // A newly appended outgoing or incoming item must be shown even if the user was above the bottom.
        if(selectedIds.isEmpty()&&(first||!newest.isEmpty()&&!newest.equals(lastRenderedMessage))){pendingLatest=true;historyScrollTop=false;}
        lastRenderedMessage=newest;
        final int generation=++messageRenderGeneration;
        timer.removeCallbacks(visibleScan);
        messageList.removeAllViews();progressViews.clear();transferBars.clear();playButtons.clear();playBars.clear();playLabels.clear();playDefaultLabels.clear();speedButtons.clear();audioMessages.clear();seeking.clear();messageViews.clear();
        LinearLayout secureRow=row();secureRow.setGravity(Gravity.CENTER);Glyph lock=new Glyph(this,"shield",accent);layout(secureRow,lock,26,26);TextView secureNote=label("Onion · cifratura end-to-end",12,muted,true);layout(secureRow,secureNote,-2,-2);if(displayed.messages.isEmpty()){layout(messageList,secureRow,-1,-2);gap(messageList,7);}
        if(displayed.messages.isEmpty()){
            TextView empty=label("Inizia a scrivere. Se il contatto è offline, il messaggio rimane in attesa sul telefono.",14,muted,false);empty.setGravity(Gravity.CENTER);empty.setPadding(dp(18),dp(23),dp(18),dp(12));layout(messageList,empty,-1,-2);
        }
        int start=Math.max(0,displayed.messages.size()-historyLimit);
        if(start>0){TextView older=action("Mostra messaggi precedenti",false,()->{historyLimit+=150;pendingLatest=false;historyScrollTop=true;refreshMessages();});layout(messageList,older,-1,-2);gap(messageList,6);}SimpleDateFormat format=new SimpleDateFormat("HH:mm",Locale.ITALIAN);
        long lastDay=Long.MIN_VALUE,now=System.currentTimeMillis();TimeZone zone=TimeZone.getDefault();
        for(int i=start;i<displayed.messages.size();i++){ChatStore.Message m=displayed.messages.get(i);
            if(lastDay==Long.MIN_VALUE||!ChatDates.sameDay(lastDay,m.time,zone)){
                lastDay=m.time;LinearLayout dateRow=row();dateRow.setGravity(Gravity.CENTER);dateRow.setPadding(0,dp(9),0,dp(6));
                TextView date=label(ChatDates.label(m.time,now,zone),12,muted,true);date.setPadding(dp(13),dp(5),dp(13),dp(5));date.setBackground(outline(surface,edge,16));
                layout(dateRow,date,-2,-2);layout(messageList,dateRow,-1,-2);
            }
            LinearLayout wrap=new LinearLayout(this){@Override public boolean onInterceptTouchEvent(MotionEvent event){return !selectedIds.isEmpty()||super.onInterceptTouchEvent(event);}};wrap.setOrientation(LinearLayout.HORIZONTAL);wrap.setGravity((m.out?Gravity.RIGHT:Gravity.LEFT)|Gravity.CENTER_VERTICAL);
            wrap.setOnLongClickListener(v->{selectMessage(contact,m);return true;});
            if(!selectedIds.isEmpty())wrap.setOnClickListener(v->selectMessage(contact,m));
            LinearLayout card=column();card.setMinimumWidth(dp(88));card.setPadding(dp(12),dp(8),dp(12),dp(6));card.setBackground(m.out?corners(bubble,14,14,4,14):corners(surface,14,14,14,4));
            if(displayed.isGroup()&&!m.out){layout(card,label(runtime.groupPerson(displayed,m.author),13,accent,true),-2,-2);gap(card,4);}
            if(m.revocation!=DeleteWire.NONE){
                LinearLayout erased=row();layout(erased,new Glyph(this,"trash",muted),25,25);TextView notice=label(m.out?"Hai eliminato questo messaggio":"Messaggio eliminato",14,muted,false);notice.setTypeface(Typeface.DEFAULT,Typeface.ITALIC);layout(erased,notice,-2,-2);layout(card,erased,-2,-2);
                if(m.out&&m.revocation!=DeleteWire.CONFIRMED){gap(card,4);layout(card,label(m.revocation==DeleteWire.UNSUPPORTED?"Destinatario da aggiornare · riprova":"Cancellazione in attesa di conferma",11,m.revocation==DeleteWire.UNSUPPORTED?danger:muted,false),-2,-2);}
            }else if(m.attachment())renderAttachment(card,m);else if(m.text.startsWith("CALL:")){
                String[]cp=m.text.split(":",6);String callLabel=cp.length>=6?cp[5]:(cp[1].equals("V")?"Videochiamata":"Chiamata");
                boolean isVideo=cp.length>=2&&cp[1].equals("V");boolean isMissed=cp.length>=4&&cp[3].equals(String.valueOf(CallManager.END_MISSED));
                LinearLayout callRow=row();callRow.setGravity(Gravity.CENTER_VERTICAL);
                layout(callRow,new Glyph(this,isVideo?"videocam":"phone",isMissed?danger:accent),22,22);horizontalGap(callRow,8);
                TextView callText=label(callLabel,14,isMissed?danger:ink,true);layout(callRow,callText,-2,-2);
                layout(card,callRow,-2,-2);
            }else{CardCodec special=CardCodec.parse(m.text);if(special!=null)renderCard(card,special);else{TextView text=label(m.text,16,ink,false);text.setMaxWidth(dp(Math.min(520,Math.max(125,(getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density-48)*0.75f))));text.setTextIsSelectable(false);layout(card,text,-2,-2);}}
            if(!m.attachment()&&ChatRuntime.pendingSend(m)){
                TextView queued=label("",11,muted,false);queued.setMaxWidth(dp(Math.min(320,Math.max(125,(getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density-50)*.70f))));layout(card,queued,-2,-2);progressViews.put(m.id,queued);updateTransferProgress(m);
            }
            LinearLayout stamp=row();stamp.setGravity(Gravity.RIGHT);
            if(displayed.ephemeralTimer>0){Glyph timerIcon=new Glyph(this,"timer",muted);layout(stamp,timerIcon,13,13);horizontalGap(stamp,3);}
            TextView time=label(format.format(new Date(m.time)),11,muted,false);time.setSingleLine(true);layout(stamp,time,-2,-2);
            if(m.out&&m.revocation==DeleteWire.NONE){horizontalGap(stamp,4);TextView ticks=label(messageMark(m),12,messageMarkColor(m),true);ticks.setContentDescription(messageMarkDescription(m));layout(stamp,ticks,-2,-2);}
            layout(card,stamp,-1,-2);if(displayed.isGroup()&&m.out&&m.revocation==DeleteWire.NONE){layout(card,label(runtime.groupDelivery(displayed,m),10,muted,false),-2,-2);}String reactions=m.reactionSummary();if(!reactions.isEmpty()&&m.revocation==DeleteWire.NONE){TextView r=label(reactions,14,ink,true);r.setBackground(shape(secondary,12));r.setPadding(dp(7),dp(3),dp(7),dp(3));layout(card,r,-2,-2);}
            bindMessageMenu(card,contact,m);boolean checked=selectedIds.contains(m.id);
            if(checked&&m.out)layout(wrap,selectionCheck(),28,28);layout(wrap,card,-2,-2);if(checked&&!m.out)layout(wrap,selectionCheck(),28,28);
            if(checked)wrap.setBackgroundColor(mint);wrap.setSelected(checked);layout(messageList,wrap,-1,-2);messageViews.put(m.id,card);
            if(checked&&selectedIds.size()==1&&m.revocation==DeleteWire.NONE)layout(messageList,reactionStrip(contact,m),-1,-2);
            gap(messageList,5);
        }
        updateAudioUi();
        // Wait for measurement of the rebuilt message views rather than scrolling to a stale height.
        scrolling.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener(){
            @Override public void onGlobalLayout(){
                if(scrolling.getViewTreeObserver().isAlive())scrolling.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                if(messageScroll!=scrolling||displayed!=contact||generation!=messageRenderGeneration)return;
                if(!notificationMessage.isEmpty()&&messageViews.containsKey(notificationMessage)){
                    View target=messageViews.get(notificationMessage);notificationMessage="";View wrap=(View)target.getParent();
                    scrolling.scrollTo(0,Math.max(0,wrap.getTop()-dp(20)));target.setAlpha(.65f);target.animate().alpha(1f).setDuration(600).start();
                }else if(historyScrollTop)scrolling.scrollTo(0,0);
                else if(selectedIds.isEmpty()&&(pendingLatest||atBottom))scrolling.scrollTo(0,Math.max(0,messageList.getHeight()-scrolling.getHeight()));
                else scrolling.scrollTo(0,oldY);
                pendingLatest=false;historyScrollTop=false;scheduleVisibleScan();
            }
        });
        scrolling.requestLayout();
    }
    /** Single tap retains attachment actions; long press enters contextual selection. */
    private void bindMessageMenu(View view,ChatStore.Contact c,ChatStore.Message m){
        View.OnLongClickListener open=v->{if(runtime.exists(c,m))selectMessage(c,m);return true;};
        view.setOnLongClickListener(open);
        
        if(view instanceof android.view.ViewGroup){android.view.ViewGroup group=(android.view.ViewGroup)view;for(int i=0;i<group.getChildCount();i++)bindInteractiveChild(group.getChildAt(i),open);}
    }
    private void bindInteractiveChild(View v,View.OnLongClickListener open){
        if(v.isClickable()&&!(v instanceof SeekBar))v.setOnLongClickListener(open);
        if(v instanceof android.view.ViewGroup){android.view.ViewGroup g=(android.view.ViewGroup)v;for(int i=0;i<g.getChildCount();i++)bindInteractiveChild(g.getChildAt(i),open);}
    }
    private TextView selectionCheck(){TextView check=centered("✓",18,Color.WHITE,true);check.setBackground(shape(accent,20));check.setContentDescription("Selezionato");return check;}
    private List<ChatStore.Message> selectedMessages(){ArrayList<ChatStore.Message> messages=new ArrayList<>();if(displayed!=null)for(ChatStore.Message m:displayed.messages)if(selectedIds.contains(m.id))messages.add(m);return messages;}
    private void selectMessage(ChatStore.Contact c,ChatStore.Message m){
        if(displayed!=c||!runtime.exists(c,m))return;closeActionMenu();
        if(!selectedIds.add(m.id))selectedIds.remove(m.id);pendingLatest=false;updateSelectionHeader();refreshMessages();
    }
    private void clearSelection(){
        closeActionMenu();selectedIds.clear();updateSelectionHeader();if(messageList!=null)refreshMessages();
    }
    private void selectedAction(Runnable a){clearSelection();a.run();}
    private LinearLayout reactionStrip(ChatStore.Contact c,ChatStore.Message m){
        LinearLayout outer=row();outer.setGravity(Gravity.CENTER_HORIZONTAL);outer.setPadding(dp(4),dp(5),dp(4),dp(8));LinearLayout palette=row();palette.setPadding(dp(4),dp(3),dp(4),dp(3));palette.setBackground(shape(surface,18));palette.setElevation(dp(2));
        for(int i=1;i<=7;i++){final int n=i;TextView e=centered(ReactionWire.EMOJI[i],22,ink,false);if(m.ownReaction==i)e.setBackground(shape(mint,15));e.setContentDescription("Reazione "+ReactionWire.EMOJI[i]);e.setOnClickListener(v->selectedAction(()->runtime.react(c,m,n)));layout(palette,e,36,39);}
        TextView more=centered("+",24,accent,true);more.setContentDescription("Altre reazioni");more.setOnClickListener(v->moreReactions(c,m));layout(palette,more,38,39);layout(outer,palette,-2,-2);return outer;
    }
    private void moreReactions(ChatStore.Contact c,ChatStore.Message m){
        if(!runtime.exists(c,m))return;
        LinearLayout panel=column();panel.setPadding(dp(10),dp(8),dp(10),dp(8));
        AlertDialog d=dialogBuilder().setTitle("Reagisci").setView(panel).setNegativeButton("Chiudi",null).create();
        for(int i=1;i<ReactionWire.EMOJI.length;){LinearLayout r=row();for(int x=0;x<5&&i<ReactionWire.EMOJI.length;x++,i++){final int n=i;TextView e=centered(ReactionWire.EMOJI[i],26,ink,false);if(m.ownReaction==i)e.setBackground(shape(mint,12));e.setOnClickListener(v->{d.dismiss();selectedAction(()->runtime.react(c,m,n));});r.addView(e,new LinearLayout.LayoutParams(0,dp(48),1));}layout(panel,r,-1,-2);}
        if(m.ownReaction>0)layout(panel,action("Rimuovi reazione",false,()->{d.dismiss();selectedAction(()->runtime.react(c,m,0));}),-1,-2);
        d.show();
    }
    private void editMessage(ChatStore.Contact c,ChatStore.Message m){
        if(!runtime.exists(c,m)||!m.out||m.attachment()||m.revocation!=DeleteWire.NONE)return;
        EditText input=new EditText(this);input.setText(m.text);input.setTextColor(ink);input.setTextSize(16);input.setPadding(dp(16),dp(12),dp(16),dp(12));input.setSelection(m.text.length());
        AlertDialog d=dialogBuilder().setTitle("Modifica messaggio").setView(input).setPositiveButton("Salva",(x,y)->{
            String newText=input.getText().toString().trim();if(newText.isEmpty()||newText.equals(m.text))return;
            m.text=newText;if(!persist()){showError("Modifica non salvata.");return;}refreshMessages();
        }).setNegativeButton("Annulla",null).create();d.show();
    }
    private boolean allQueued(List<ChatStore.Message> list){if(list.isEmpty())return false;for(ChatStore.Message m:list)if(!ChatRuntime.pendingSend(m))return false;return true;}
    private boolean allPendingDeletion(ChatStore.Contact c,List<ChatStore.Message> list){if(list.isEmpty())return false;for(ChatStore.Message m:list)if(!m.out||m.revocation==DeleteWire.NONE||!ChatRuntime.pendingDeletion(c,m.id))return false;return true;}
    private boolean anyRemoteDelete(ChatStore.Contact c,List<ChatStore.Message> list){for(ChatStore.Message m:list)if(ChatRuntime.needsRemoteDelete(c,m))return true;return false;}
    private void cancelSelectedQueue(ChatStore.Contact c,List<ChatStore.Message> list,boolean deletion){
        if(!validBatch(c,list))return;ArrayList<ChatRuntime.QueueItem> items=new ArrayList<>();for(ChatStore.Message m:list)items.add(new ChatRuntime.QueueItem(c,m.id,deletion,m));confirmQueueCancellation(items,deletion);
    }
    private boolean allLive(List<ChatStore.Message> list){for(ChatStore.Message m:list)if(m.revocation!=DeleteWire.NONE)return false;return !list.isEmpty();}
    private boolean allText(List<ChatStore.Message> list){if(!allLive(list))return false;for(ChatStore.Message m:list)if(m.attachment())return false;return true;}
    private boolean canDeleteEveryone(ChatStore.Contact c,List<ChatStore.Message> list){if(!allLive(list)||c.isGroup()&&c.groupState!=GroupWire.ACTIVE)return false;for(ChatStore.Message m:list)if(!m.out)return false;return true;}
    private List<ChatStore.Message> saveable(List<ChatStore.Message> list){ArrayList<ChatStore.Message> files=new ArrayList<>();for(ChatStore.Message m:list)if(m.revocation==DeleteWire.NONE&&m.attachment()&&!LocationPacket.MIME.equals(m.mime))files.add(m);return files;}
    private boolean validBatch(ChatStore.Contact c,List<ChatStore.Message> list){if(displayed!=c||list.isEmpty()||list.size()!=selectedIds.size())return false;for(ChatStore.Message m:list)if(!selectedIds.contains(m.id)||!runtime.exists(c,m))return false;return true;}
    private void updateSelectionHeader(){
        if(normalChatHeader==null||root==null)return;
        if(selectionHeader!=null){root.removeView(selectionHeader);selectionHeader=null;}
        List<ChatStore.Message> list=selectedMessages();ChatStore.Contact c=displayed;
        if(list.isEmpty()||c==null){normalChatHeader.setVisibility(View.VISIBLE);return;}
        ChatStore.Message m=list.get(0);boolean single=list.size()==1;
        normalChatHeader.setVisibility(View.GONE);LinearLayout h=row();selectionHeader=h;h.setPadding(dp(3),dp(5),dp(3),dp(5));h.setBackgroundColor(headerColor);
        layout(h,iconButton("back",Color.WHITE,false,"Annulla selezione",this::clearSelection),42,48);
        TextView count=label(String.valueOf(list.size()),20,Color.WHITE,true);count.setContentDescription(list.size()+" messaggi selezionati");h.addView(count,new LinearLayout.LayoutParams(0,-2,1));
        if(single&&allLive(list)){TextView em=centered("☺",26,Color.WHITE,true);em.setContentDescription("Reazioni");em.setOnClickListener(v->{if(validBatch(c,list))moreReactions(c,m);});layout(h,em,40,48);}
        if(single&&allLive(list)||allText(list))layout(h,iconButton("copy",Color.WHITE,false,"Copia",()->{if(validBatch(c,list))selectedAction(()->copyBatch(c,list));}),40,48);
        if(allLive(list))layout(h,iconButton("forward",Color.WHITE,false,"Inoltra",()->{if(validBatch(c,list))selectedAction(()->forwardBatch(c,list));}),40,48);
        layout(h,iconButton("trash",Color.WHITE,false,"Elimina",()->{if(validBatch(c,list))deleteOptions(c,list);}),40,48);
        Glyph more=iconButton("more",Color.WHITE,false,"Altre azioni",()->{});more.setOnClickListener(v->selectionOverflow(v,c,list));layout(h,more,40,48);
        root.addView(h,0,new LinearLayout.LayoutParams(-1,-2));
    }
    private Runnable validSelection(ChatStore.Contact c,List<ChatStore.Message> list,Runnable action){return ()->{if(validBatch(c,list))action.run();};}
    private void selectionOverflow(View anchor,ChatStore.Contact c,List<ChatStore.Message> list){
        if(!validBatch(c,list))return;ChatStore.Message m=list.get(0);YapOnMenu menu=newActionMenu();
        List<ChatStore.Message> files=saveable(list);
        if(!files.isEmpty())menu.add("download",files.size()==1?"Salva allegato":"Salva "+files.size()+" allegati",validSelection(c,list,()->saveSelected(c,list)));
        if(list.size()==1){
            if(m.revocation==DeleteWire.NONE){
                menu.add("smile","Reagisci",validSelection(c,list,()->moreReactions(c,m)));
                if(m.out&&!m.attachment())menu.add("edit","Modifica",validSelection(c,list,()->selectedAction(()->editMessage(c,m))));
                if(m.out&&m.attachment()&&!m.delivered)menu.add("refresh","Riprova invio",validSelection(c,list,()->selectedAction(()->{runtime.retryTransfer(c,m);if(!runtime.consent)askConsent();else ensureService();})));
                else if(m.out&&m.declined)menu.add("refresh","Riprova invio",validSelection(c,list,()->selectedAction(()->{if(!runtime.exists(c,m))return;if(c.isGroup()){runtime.retryGroupMessage(c,m);return;}m.declined=false;m.sent=false;if(!persist())m.declined=true;else{flush();refreshMessages();}})));
            }
            if(m.out&&m.revocation==DeleteWire.UNSUPPORTED)menu.add("refresh","Riprova cancellazione",validSelection(c,list,()->selectedAction(()->runtime.retryRevocation(c,m))));
            menu.add("shield","Verifica identità",validSelection(c,list,()->selectedAction(()->showIdentity(c))));
        }
        menu.divider();
        if(allQueued(list))menu.danger("trash","Annulla invio",validSelection(c,list,()->cancelSelectedQueue(c,list,false)));
        else if(allPendingDeletion(c,list))menu.danger("trash","Annulla cancellazione",validSelection(c,list,()->cancelSelectedQueue(c,list,true)));
        else menu.danger("trash","Elimina per me",validSelection(c,list,()->confirmDelete(c,list,false)));
        if(canDeleteEveryone(c,list)&&(!allQueued(list)||anyRemoteDelete(c,list)))menu.danger("trash","Elimina per tutti",validSelection(c,list,()->confirmDelete(c,list,true)));
        menu.show(anchor);
    }
    private void saveSelected(ChatStore.Contact c,List<ChatStore.Message> list){
        List<ChatStore.Message> files=saveable(list);if(files.isEmpty())return;
        dialogBuilder().setTitle(files.size()==1?"Salva allegato":"Salva "+files.size()+" allegati").setMessage("Le copie salvate fuori da YapOn non saranno protette dalla cifratura della chat.").setPositiveButton("Salva",(d,w)->{
            if(!validBatch(c,list))return;try{ArrayList<MediaActions.ExportItem> items=new ArrayList<>();for(ChatStore.Message m:files)items.add(new MediaActions.ExportItem(m.meta(),m.name,m.mime));selectedAction(()->media.exportFiles(items));}catch(Exception e){showError("Allegati non disponibili.");}
        }).setNegativeButton("Annulla",null).show();
    }
    private void deleteOptions(ChatStore.Contact c,List<ChatStore.Message> list){
        if(allPendingDeletion(c,list)){cancelSelectedQueue(c,list,true);return;}
        if(allQueued(list)){
            if(!anyRemoteDelete(c,list)||!canDeleteEveryone(c,list)){cancelSelectedQueue(c,list,false);return;}
            dialogBuilder().setTitle("Invii in attesa").setItems(new String[]{"Annulla invio","Elimina anche per tutti"},(d,w)->{if(w==0)cancelSelectedQueue(c,list,false);else confirmDelete(c,list,true);}).setNegativeButton("Indietro",null).show();return;
        }
        if(canDeleteEveryone(c,list))dialogBuilder().setTitle(list.size()==1?"Elimina messaggio":"Elimina "+list.size()+" messaggi").setItems(new String[]{"Elimina per me","Elimina per tutti"},(d,w)->confirmDelete(c,list,w==1)).setNegativeButton("Annulla",null).show();else confirmDelete(c,list,false);
    }
    private void messageOption(LinearLayout panel,String glyph,String title,int color,Runnable invoke){
        LinearLayout item=row();layout(item,new Glyph(this,glyph,color),43,43);horizontalGap(item,7);item.addView(label(title,16,color,true),new LinearLayout.LayoutParams(0,-2,1));item.setMinimumHeight(dp(52));item.setOnClickListener(v->invoke.run());layout(panel,item,-1,-2);
    }
    private void confirmDelete(ChatStore.Contact c,List<ChatStore.Message> list,boolean everyone){
        if(!validBatch(c,list)||everyone&&!canDeleteEveryone(c,list))return;
        String note=everyone?"Annulla subito gli invii certamente non avviati. Per i contenuti che potrebbero essere già stati inviati, accoda richieste cifrate di cancellazione. Non elimina screenshot, copie o inoltri.":"Rimuove i contenuti selezionati da questo dispositivo, annulla gli invii ancora in coda e le richieste di cancellazione relative agli avvisi selezionati. I destinatari mantengono eventuali copie.";
        String title=everyone?"Elimina per tutti":"Elimina per me";
        dialogBuilder().setTitle(title+" · "+list.size()+(list.size()==1?" messaggio":" messaggi")).setMessage(note).setPositiveButton("Elimina",(d,w)->{if(validBatch(c,list)&&runtime.deleteMessages(c,list,everyone))clearSelection();}).setNegativeButton("Annulla",null).show();
    }
    private void forwardBatch(ChatStore.Contact c,List<ChatStore.Message> list){
        for(ChatStore.Message m:list)if(!runtime.exists(c,m)||m.revocation!=DeleteWire.NONE)return;
        ArrayList<ChatStore.Contact> choices=new ArrayList<>();for(ChatStore.Contact dest:store.contacts)if(dest!=c&&!dest.groupOnly&&(dest.isGroup()?dest.groupState==GroupWire.ACTIVE:!dest.onion.isEmpty()))choices.add(dest);
        if(choices.isEmpty()){showError("Non ci sono altre chat disponibili.");return;}
        startPicker("Inoltra a…",choices,1,selected->{ChatStore.Contact dest=selected.get(0);dialogBuilder().setTitle("Inoltrare a "+dest.name+"?").setMessage("Il destinatario riceverà "+list.size()+(list.size()==1?" nuova copia cifrata.":" nuove copie cifrate.")).setPositiveButton("Inoltra",(x,y)->{int done=0;for(ChatStore.Message m:list)if(runtime.forward(c,m,dest))done++;showError("Inoltrati "+done+" di "+list.size()+".");if(done>0)ensureService();}).setNegativeButton("Annulla",null).show();});
    }
    private void copyBatch(ChatStore.Contact c,List<ChatStore.Message> list){
        if(list.size()==1){copyMessage(c,list.get(0));return;}if(!allText(list))return;
        StringBuilder text=new StringBuilder();for(ChatStore.Message m:list){if(!runtime.exists(c,m))return;if(text.length()>0)text.append("\n\n");CardCodec special=CardCodec.parse(m.text);text.append(special==null?m.text:special.title+"\n"+special.detail);}
        ClipboardMediaProvider.clear();setMessageClipboard(ClipData.newPlainText("Messaggi",text.toString()));
    }
    private void copyMessage(ChatStore.Contact c,ChatStore.Message m){
        if(!runtime.exists(c,m)||m.revocation!=DeleteWire.NONE)return;
        if(!m.attachment()){ClipboardMediaProvider.clear();CardCodec special=CardCodec.parse(m.text);setMessageClipboard(ClipData.newPlainText("Messaggio",special==null?m.text:special.title+"\n"+special.detail));return;}
        if(LocationPacket.MIME.equals(m.mime)){media.io.execute(()->{try{LocationPacket p=LocationPacket.decode(blobs.small(m.meta(),LocationPacket.MAX));runOnUiThread(()->{if(runtime.exists(c,m)&&!isDestroyed()){ClipboardMediaProvider.clear();setMessageClipboard(ClipData.newPlainText("Posizione",p.address.isEmpty()?p.coordinates():p.address+"\n"+p.coordinates()));}});}catch(Exception e){runOnUiThread(()->showError("Posizione non disponibile."));}});return;}
        dialogBuilder().setTitle("Copia allegato?").setMessage("L'app in cui incolli potrà leggere una copia non cifrata. Gli appunti scadono dopo 5 minuti per questo allegato.").setPositiveButton("Copia",(d,w)->{try{
            if(!runtime.exists(c,m))return;Uri uri=ClipboardMediaProvider.issue(this,blobs,m.meta(),m.name,m.mime);setMessageClipboard(new ClipData("Allegato YapOn",new String[]{FileWire.safeMime(m.mime)},new ClipData.Item(uri)));
        }catch(Exception e){showError("Allegato non disponibile.");}}).setNegativeButton("Annulla",null).show();
    }
    private void setMessageClipboard(ClipData clip){
        try{android.content.ClipboardManager cb=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);if(Build.VERSION.SDK_INT>=33){PersistableBundle data=new PersistableBundle();data.putBoolean("android.content.extra.IS_SENSITIVE",true);clip.getDescription().setExtras(data);}cb.setPrimaryClip(clip);showError("Copiato negli appunti.");}catch(Exception e){showError("Copia non riuscita.");}
    }
    private String messageMark(ChatStore.Message m){return m.declined?"!":m.delivered?"✓✓":m.sent?"✓":"◷";}
    private int messageMarkColor(ChatStore.Message m){return m.declined?danger:m.remoteRead&&runtime.readReceipts?(night?0xff76FF76:0xff2E7D32):muted;}
    private String messageMarkDescription(ChatStore.Message m){return m.declined?"Invio non riuscito":m.remoteRead&&runtime.readReceipts?"Letto":m.delivered?"Consegnato":m.sent?"Invio avviato":"In coda";}
    private void scheduleVisibleScan(){timer.removeCallbacks(visibleScan);if(resumed&&picker==null&&screen==CHATS&&displayed!=null)timer.postDelayed(visibleScan,350);}
    private void scanVisibleMessages(){
        if(!resumed||!hasWindowFocus()||screen!=CHATS||displayed==null||messageScroll==null||attachmentGallery!=null)return;
        Rect viewport=new Rect();if(!messageScroll.getGlobalVisibleRect(viewport))return;
        Set<String> ids=new HashSet<>();
        for(Map.Entry<String,View> e:messageViews.entrySet()){
            View v=e.getValue();Rect bounds=new Rect();if(!v.isShown()||!v.getGlobalVisibleRect(bounds)||!bounds.intersect(viewport))continue;
            if(!StatusWire.visibleEnough(bounds.width(),bounds.height(),v.getWidth(),v.getHeight(),viewport.height()))continue;
            ids.add(e.getKey());ChatStore.Message audio=audioMessages.get(e.getKey());if(audio!=null)requestWaveform(audio);
        }
        runtime.markViewed(displayed,ids);
    }
    private void requestWaveform(ChatStore.Message m){
        if(audioAnalysis.containsKey(m.blob)||audioJobs.contains(m.blob)||audioJobs.size()>=8||isDestroyed())return;
        final BlobStore.Meta meta;try{meta=m.meta();}catch(Exception e){return;}
        audioJobs.add(m.blob);
        try{audioWorker.execute(()->{
            AudioWaveform.Result r=AudioWaveform.analyze(blobs,meta);
            runOnUiThread(()->{
                audioJobs.remove(m.blob);if(isDestroyed())return;audioAnalysis.put(m.blob,r);
                for(Map.Entry<String,ChatStore.Message> e:audioMessages.entrySet())if(e.getValue().blob.equals(m.blob)){WaveformSeekBar b=playBars.get(e.getKey());if(b!=null)b.waveform(r.peaks);}
                updateAudioUi();scheduleVisibleScan();
            });
        });}catch(java.util.concurrent.RejectedExecutionException e){audioJobs.remove(m.blob);}
    }
    private void updateRequestBadge(){if(requestBadge!=null){int n=runtime.requestList().size();requestBadge.setText(n==1?"1 richiesta di contatto":n+" richieste di contatto");requestBadge.setVisibility(n==0?View.GONE:View.VISIBLE);}if(introBadge!=null){int n=runtime.introActions();introBadge.setText(n==1?"1 presentazione privata":n+" presentazioni private");introBadge.setVisibility(n==0?View.GONE:View.VISIBLE);}}
    private void updateStatus(){
        updateOutboxBadge();
        if(protectionStatus!=null)protectionStatus.setText(runtime.protection.status()+(runtime.protection.scanning()>0?" · "+runtime.protection.scanning()+" in scansione":""));
        if(quarantineStatus!=null)quarantineStatus.setText(runtime.quarantine.size()+" allegati isolati · "+runtime.protection.blocks()+" blocchi totali");
        if(connectionChip!=null)connectionChip.setText(!runtime.consent?"Tor sospeso":!runtime.networkAvailable?"Offline":runtime.torReady?"Tor connesso":runtime.status.toLowerCase(Locale.ROOT).contains("non")?"Tor non connesso":"Tor in corso…");
        if(nodeView!=null)nodeView.setText(!runtime.consent?"Tor sospeso":!runtime.networkAvailable?"Internet non disponibile · in attesa":runtime.torReady?runtime.onionPublished?"Tor connesso · Onion pubblicato":"Tor connesso · pubblicazione Onion non confermata":runtime.status);
        for(Map.Entry<String,TextView> e:onlineLabels.entrySet()){ChatStore.Contact c=store.find(e.getKey());int visibility=c!=null&&!c.isGroup()&&runtime.online(c)?View.VISIBLE:View.GONE;if(e.getValue().getVisibility()!=visibility)e.getValue().setVisibility(visibility);}
        if(statusView!=null&&displayed!=null&&displayed.isGroup()){statusView.setTextColor(runtime.torReady&&runtime.networkAvailable?accent:muted);statusView.setText((!runtime.consent?"Connessione sospesa":!runtime.networkAvailable?"Internet non disponibile":runtime.torReady?"Gruppo privato":"Connessione in corso")+" · "+(runtime.groupTotal(displayed)+1)+" membri");}
        else if(statusView!=null&&displayed!=null){boolean online=runtime.online(displayed);statusView.setTextColor(online?accent:muted);statusView.setText(!runtime.consent?"Connessione sospesa":!runtime.networkAvailable?"Internet non disponibile":!runtime.torReady?"Connessione in corso":runtime.hasOutgoing(displayed)&&!runtime.connected(displayed)?runtime.peerHeader(displayed):online?"Online":runtime.onlineKnown(displayed)?"Non online":"Chat privata");}
        refreshTransferStatus();
        if(statusView!=null&&displayed!=null&&runtime.importProgress.containsKey(displayed.code)){
            long prepared=runtime.importProgress.get(displayed.code);
            statusView.setText("Preparazione allegato"+(prepared>0?" · "+sizeText(prepared):"…"));
        }
        if(statusView!=null&&displayed!=null){String activity=runtime.contactActivity(displayed);if(!activity.isEmpty()){statusView.setTextColor(accent);statusView.setText(activity);}}
        updateProfileQr();
    }

    private void editProfile(boolean first){
        if(profileDialogShowing||!running)return;profileDialogShowing=true;LinearLayout form=column();form.setPadding(dp(22),dp(8),dp(22),0);
        EditText name=new EditText(this);name.setSingleLine(true);name.setHint("Pseudonimo");name.setText(runtime.profileName);layout(form,name,-1,-2);gap(form,10);layout(form,label("Il nome è visibile ai contatti accettati. Per non rivelare la tua identità scegli uno pseudonimo, non un nome reale. Nessun telefono richiesto.",14,muted,false),-1,-2);
        AlertDialog d=dialogBuilder().setTitle(first?"Profilo privato Onion":"Modifica pseudonimo").setView(form).setPositiveButton("Salva",null).setNegativeButton(first?"Esci":"Annulla",(x,w)->{if(first&&!runtime.profileConfirmed)finish();}).create();d.setCancelable(!first);d.setOnDismissListener(x->profileDialogShowing=false);d.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{String n=Alias.name(name.getText().toString());runtime.setProfile(n);d.dismiss();ensureService();render();askNotificationPermission();}catch(Exception e){name.setError("Inserisci un nome valido.");}});
    }
    private void openContactsForChat(){
        if(filterInput!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(filterInput.getWindowToken(),0);
        // The existing private address book includes contacts without chat history.
        // Never start invite import until the user selects "Nuovo contatto".
        LinearLayout panel=column();panel.setPadding(dp(18),dp(6),dp(18),dp(12));
        AlertDialog d=dialogBuilder().setTitle("Nuova chat").setView(panel).setNegativeButton("Annulla",null).create();
        settingRow(panel,"chat","Chat singola","Scegli dalla rubrica YapOn",()->{d.dismiss();contactFilter="";screen=CONTACTS;render();});
        line(panel);settingRow(panel,"contacts","Nuovo gruppo","Seleziona i partecipanti",()->{d.dismiss();selectGroupMembers();});
        d.show();
    }
    private interface PickerDone {void done(ArrayList<ChatStore.Contact> selected);}
    private static final class Picker {
        final String title;final ArrayList<ChatStore.Contact> choices;final int min;final PickerDone done;
        final LinkedHashSet<String> selected=new LinkedHashSet<>();String query="";Runnable phoneBook;
        Picker(String title,ArrayList<ChatStore.Contact> choices,int min,PickerDone done){this.title=title;this.choices=new ArrayList<>(choices);this.choices.sort((a,b)->a.name.compareToIgnoreCase(b.name));this.min=min;this.done=done;}
    }
    private Picker picker;
    private void startPicker(String title,ArrayList<ChatStore.Contact> choices,int min,PickerDone done){
        picker=new Picker(title,choices,min,done);render();
    }
    private void finishPicker(){
        if(filterInput!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(filterInput.getWindowToken(),0);
        picker=null;render();
    }
    private void completePicker(Picker p){
        if(picker!=p)return;
        ArrayList<ChatStore.Contact> selected=new ArrayList<>();
        for(ChatStore.Contact c:p.choices)if(p.selected.contains(c.code)&&store.find(c.code)==c&&!c.groupOnly&&(!c.isGroup()||c.groupState==GroupWire.ACTIVE))selected.add(c);
        if(selected.size()<p.min){showError("Seleziona almeno "+p.min+" contatti disponibili.");return;}
        finishPicker();p.done.done(selected);
    }
    private void renderContactPicker(){
        Picker p=picker;if(p==null)return;
        titleBar(p.title,this::finishPicker);
        if(p.phoneBook!=null){
            LinearLayout phone=row();phone.setPadding(dp(13),dp(10),dp(13),dp(10));phone.setBackground(outline(surface,edge,15));
            Glyph g=new Glyph(this,"contacts",accent);g.setBackground(shape(mint,12));layout(phone,g,40,40);horizontalGap(phone,12);
            LinearLayout text=column();layout(text,label("Rubrica del telefono",16,ink,true),-1,-2);layout(text,label("Condividi nome e numero",12,muted,false),-1,-2);
            phone.addView(text,new LinearLayout.LayoutParams(0,-2,1));layout(phone,new Glyph(this,"chevron",muted),25,36);
            phone.setOnClickListener(v->{Runnable run=p.phoneBook;finishPicker();run.run();});LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,-2);pp.setMargins(dp(15),dp(4),dp(15),dp(10));root.addView(phone,pp);
            TextView subtitle=label("Contatti YapOn",13,accent,true);subtitle.setPadding(dp(18),0,dp(18),dp(5));layout(root,subtitle,-1,-2);
        }
        LinearLayout search=row();search.setPadding(dp(10),0,dp(14),0);search.setBackground(shape(secondary,24));layout(search,new Glyph(this,"search",muted),34,44);
        filterInput=new EditText(this);filterInput.setTextSize(15);filterInput.setSingleLine(true);filterInput.setTextColor(ink);filterInput.setHintTextColor(muted);filterInput.setHint("Cerca nei contatti");filterInput.setBackgroundColor(Color.TRANSPARENT);filterInput.setText(p.query);search.addView(filterInput,new LinearLayout.LayoutParams(0,dp(46),1));
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2);sp.setMargins(dp(15),dp(4),dp(15),dp(8));root.addView(search,sp);
        TextView count=label("",13,muted,true);count.setPadding(dp(18),dp(5),dp(18),dp(10));layout(root,count,-1,-2);
        ListView list=new ListView(this);list.setDivider(new android.graphics.drawable.ColorDrawable(edge));list.setDividerHeight(dp(1));root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout footer=column();footer.setPadding(dp(16),dp(10),dp(16),dp(12));TextView next=action("Avanti",true,()->completePicker(p));if(p.min>1){layout(footer,next,-1,50);layout(root,footer,-1,-2);}
        ArrayList<ChatStore.Contact> matches=new ArrayList<>();
        BaseAdapter adapter=new BaseAdapter(){
            public int getCount(){return matches.size();} public Object getItem(int i){return matches.get(i);} public long getItemId(int i){return i;}
            public View getView(int i,View unused,android.view.ViewGroup parent){
                ChatStore.Contact c=matches.get(i);LinearLayout item=row();item.setPadding(dp(16),dp(8),dp(16),dp(8));item.setMinimumHeight(dp(65));layout(item,contactAvatar(c,18),43,43);horizontalGap(item,12);
                LinearLayout details=column();TextView n=label(c.name,16,ink,true);n.setSingleLine(true);n.setEllipsize(TextUtils.TruncateAt.END);layout(details,n,-1,-2);layout(details,label(c.isGroup()?"Gruppo":Alias.shortCode(c.code),12,muted,false),-1,-2);item.addView(details,new LinearLayout.LayoutParams(0,-2,1));
                boolean selected=p.selected.contains(c.code);if(p.min>1){TextView mark=centered(selected?"✓":"",18,selected?Color.WHITE:muted,true);mark.setBackground(selected?shape(primaryFill(),18):outline(surface,edge,18));layout(item,mark,28,28);if(selected)item.setBackgroundColor(mint);}
                else layout(item,label("›",24,muted,false),20,40);
                item.setContentDescription(c.name+(selected?", selezionato":""));return item;
            }
        };
        list.setAdapter(adapter);
        Runnable update=()->{matches.clear();String q=p.query.trim().toLowerCase(Locale.ROOT);for(ChatStore.Contact c:p.choices)if(store.find(c.code)==c&&(c.name.toLowerCase(Locale.ROOT).contains(q)||!c.isGroup()&&Alias.shortCode(c.code).contains(q)))matches.add(c);adapter.notifyDataSetChanged();count.setText(p.min>1?"Contatti · "+p.selected.size()+" selezionati":matches.size()+" contatti disponibili");next.setEnabled(p.selected.size()>=p.min);next.setAlpha(next.isEnabled()?1f:.45f);};
        list.setOnItemClickListener((parent,v,pos,id)->{ChatStore.Contact c=matches.get(pos);if(p.min==1){p.selected.clear();p.selected.add(c.code);completePicker(p);}else{if(!p.selected.add(c.code))p.selected.remove(c.code);update.run();}});
        filterInput.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence t,int a,int c,int after){}public void onTextChanged(CharSequence t,int a,int b,int c){p.query=t.toString();update.run();}public void afterTextChanged(android.text.Editable e){}});
        update.run();
    }
    private void selectGroupMembers(){
        ArrayList<ChatStore.Contact> choices=new ArrayList<>();
        for(ChatStore.Contact c:store.contacts)if(!c.isGroup()&&!c.groupOnly&&!c.onion.isEmpty())choices.add(c);
        if(choices.size()<2){showError("Per creare un gruppo aggiungi almeno due contatti con invito Onion.");return;}
        startPicker("Nuovo gruppo",choices,2,this::nameGroup);
    }
    private void nameGroup(ArrayList<ChatStore.Contact> selected){
        LinearLayout form=column();form.setPadding(dp(20),dp(8),dp(20),dp(12));EditText name=new EditText(this);name.setSingleLine(true);name.setHint("Nome del gruppo");name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(60)});layout(form,name,-1,-2);
        gap(form,12);layout(form,label((selected.size()+1)+" partecipanti · Solo Tor",14,accent,true),-1,-2);gap(form,7);layout(form,label("I partecipanti ricevono un invito e conosceranno gli pseudonimi, le chiavi e gli indirizzi Onion degli altri. Nessun dispositivo centrale.",13,muted,false),-1,-2);
        AlertDialog d=dialogBuilder().setTitle("Crea gruppo privato").setView(form).setPositiveButton("Crea",null).setNegativeButton("Annulla",null).create();d.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String n=name.getText().toString().trim();if(n.isEmpty()){name.setError("Inserisci un nome.");return;}ChatStore.Contact g=runtime.createGroup(n,selected);if(g!=null){d.dismiss();openContact(g.code,g.name);ensureService();}});
    }
    private void groupDetails(ChatStore.Contact g){
        if(!g.isGroup())return;
        Dialog dialog=fullScreenDialog();
        LinearLayout root=column();root.setBackgroundColor(bg);
        LinearLayout header=column();header.setBackgroundColor(headerColor);header.setGravity(Gravity.CENTER_HORIZONTAL);header.setPadding(dp(16),dp(12),dp(16),dp(20));
        LinearLayout topBar=row();topBar.setGravity(Gravity.CENTER_VERTICAL);
        Glyph back=new Glyph(this,"back",Color.WHITE);back.setOnClickListener(v->dialog.dismiss());layout(topBar,back,32,32);topBar.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
        layout(header,topBar,-1,-2);gap(header,12);
        View av=contactAvatar(g,36);layout(header,av,120,120);gap(header,12);
        layout(header,centered(g.name,22,Color.WHITE,true),-1,-2);gap(header,4);
        layout(header,centered("Gruppo · "+g.group.members.size()+" membri",13,0xBBFFFFFF,false),-1,-2);gap(header,16);
        LinearLayout actions=row();actions.setGravity(Gravity.CENTER);
        actions.addView(detailActionBtn("search","Cerca",()->{dialog.dismiss();if(displayed==g&&composer!=null)composer.requestFocus();}));
        layout(header,actions,-1,-2);
        root.addView(header,new LinearLayout.LayoutParams(-1,-2));
        String[] tabNames={"Membri","File multimediali","Impostazioni"};
        int[] selectedTab={0};
        LinearLayout tabRow=row();tabRow.setBackgroundColor(surface);tabRow.setPadding(0,0,0,0);
        ScrollView scroll=new ScrollView(this);LinearLayout content=column();content.setPadding(dp(16),dp(8),dp(16),dp(16));scroll.addView(content);
        ArrayList<GroupWire.Member> members=new ArrayList<>(g.group.members.values());
        Runnable[] refresh={null};
        refresh=new Runnable[]{()->{
            content.removeAllViews();
            for(int i=0;i<tabRow.getChildCount();i++){
                View tv=tabRow.getChildAt(i);if(tv instanceof TextView){
                    boolean sel=i==selectedTab[0];((TextView)tv).setTextColor(sel?accent:muted);
                    tv.setBackground(null);
                }
                View bar=tabRow.findViewWithTag("bar_"+i);if(bar!=null)bar.setBackgroundColor(i==selectedTab[0]?accent:Color.TRANSPARENT);
            }
            if(selectedTab[0]==0){
                layout(content,label(members.size()+" membri",14,accent,true),-1,-2);gap(content,8);
                for(GroupWire.Member member:members){
                    String memberName=member.code.equals(me.code)?"Tu":runtime.groupPerson(g,member.code);
                    LinearLayout mr=row();mr.setPadding(dp(4),dp(8),dp(4),dp(8));mr.setGravity(Gravity.CENTER_VERTICAL);
                    ChatStore.Contact mc=store.find(member.code);
                    View mav=mc!=null&&!mc.avatar.isEmpty()?contactAvatar(mc,12):contactAvatarForName(memberName,12);
                    layout(mr,mav,44,44);horizontalGap(mr,12);
                    LinearLayout info=column();
                    layout(info,label(memberName,16,ink,true),-1,-2);
                    if(member.code.equals(g.group.owner))layout(info,label("Amministratore del gruppo",12,accent,false),-1,-2);
                    else{String desc=member.code.equals(me.code)?"Aggiungi descrizione membro":runtime.groupMemberStatus(g,member.code);layout(info,label(desc,12,member.code.equals(me.code)?accent:muted,false),-1,-2);}
                    mr.addView(info,new LinearLayout.LayoutParams(0,-2,1));
                    if(!member.code.equals(me.code))mr.setOnClickListener(v->{
                        ChatStore.Contact cc=store.find(member.code);
                        if(cc!=null&&!cc.groupOnly){dialog.dismiss();contactDetails(cc);return;}
                        if(g.groupState!=GroupWire.ACTIVE||g.memberState(member.code)!=GroupWire.ACTIVE){showError("Il partecipante non ha ancora accettato o ha lasciato il gruppo.");return;}
                        dialogBuilder().setTitle(runtime.groupPerson(g,member.code)).setMessage("Questa persona appartiene al gruppo ma non alla tua rubrica privata. Puoi inviare una richiesta: il contatto sarà aggiunto solo dopo il suo consenso e la tua conferma.").setPositiveButton("Richiedi contatto",(x,y)->{if(runtime.requestGroupContact(g,member.code))showError("Richiesta in coda.");}).setNegativeButton("Annulla",null).show();
                    });
                    layout(content,mr,-1,-2);
                }
            }else if(selectedTab[0]==1){
                int photoCount=0,videoCount=0,docCount=0;
                ArrayList<ChatStore.Message> photos=new ArrayList<>();
                for(ChatStore.Message m:g.messages){if(m.revocation!=DeleteWire.NONE)continue;if(m.attachment()){if("PHOTO".equals(m.kind)&&m.mime.startsWith("image/"))photos.add(m);}}
                if(photos.isEmpty()){gap(content,40);layout(content,centered("Nessun contenuto",15,muted,false),-1,-2);}
                else{
                    int thumbSize=(getResources().getDisplayMetrics().widthPixels-dp(40))/4;
                    java.text.SimpleDateFormat monthFmt=new java.text.SimpleDateFormat("MMMM yyyy",Locale.ITALIAN);
                    TextView seeAll=label(photos.size()+" >",14,accent,true);seeAll.setGravity(Gravity.RIGHT);seeAll.setOnClickListener(v->{dialog.dismiss();showChatMedia(g);});layout(content,seeAll,-1,-2);gap(content,4);
                    LinearLayout gridRow=null;int col=0;
                    for(int i=photos.size()-1;i>=Math.max(0,photos.size()-8);i--){
                        ChatStore.Message m=photos.get(i);
                        if(col%4==0){gridRow=row();layout(content,gridRow,-1,-2);col=0;}
                        FrameLayout cell=new FrameLayout(this);cell.setBackgroundColor(secondary);
                        ImageView img=new ImageView(this);img.setScaleType(ImageView.ScaleType.CENTER_CROP);cell.addView(img,new FrameLayout.LayoutParams(-1,-1));
                        loadThumb(m.meta(),m.size>FileWire.AVATAR_LIMIT?FileWire.AVATAR_LIMIT*4:(int)m.size,thumbSize,img);
                        final ChatStore.Message fm=m;cell.setOnClickListener(v->openAttachment(fm));
                        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(thumbSize,thumbSize);lp.setMargins(dp(1),dp(1),dp(1),dp(1));gridRow.addView(cell,lp);col++;
                    }
                }
            }else{
                String contactSoundLabel=g.notificationSound.isEmpty()||"default".equals(g.notificationSound)?"Predefinito app":ringtoneName(g.notificationSound);
                settingRow(content,"chat","Suono notifiche",contactSoundLabel,()->{dialog.dismiss();ringtoneContact=g;pickContactNotificationSound(g);});line(content);
                settingRow(content,"shield","Verifica identità","Confronta la chiave del gruppo",()->{dialog.dismiss();showIdentity(g);});line(content);
                gap(content,16);
                settingRow(content,"trash","Cancella chat","Elimina cronologia locale",()->{dialog.dismiss();deleteChat(g,false);},danger);line(content);
                if(g.groupState==GroupWire.ACTIVE)settingRow(content,"exit","Abbandona gruppo","Esci dal gruppo",()->{dialog.dismiss();leaveGroup(g);},danger);
            }
        }};
        for(int i=0;i<tabNames.length;i++){final int idx=i;final Runnable r=refresh[0];
            LinearLayout tabCol=column();tabCol.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView tv=label(tabNames[i],14,i==0?accent:muted,true);tv.setGravity(Gravity.CENTER);tv.setPadding(dp(8),dp(12),dp(8),dp(8));tabCol.addView(tv,new LinearLayout.LayoutParams(-1,-2));
            View bar=new View(this);bar.setTag("bar_"+i);bar.setBackgroundColor(i==0?accent:Color.TRANSPARENT);tabCol.addView(bar,new LinearLayout.LayoutParams(-1,dp(3)));
            tabCol.setOnClickListener(v->{selectedTab[0]=idx;r.run();});
            tabRow.addView(tabCol,new LinearLayout.LayoutParams(0,-2,1));
        }
        layout(root,tabRow,-1,-2);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));refresh[0].run();
        dialog.setContentView(root);showFullScreenDialog(dialog);
    }
    private void groupInvitation(ChatStore.Contact g){
        LinearLayout panel=column();panel.setPadding(dp(18),dp(8),dp(18),dp(8));
        layout(panel,label("Invito da "+runtime.groupPerson(g,g.group.owner)+" · "+g.group.members.size()+" partecipanti",16,ink,true),-1,-2);gap(panel,8);layout(panel,action("Visualizza partecipanti",false,()->groupDetails(g)),-1,-2);gap(panel,8);
        layout(panel,label("Accettando, condividerai la tua identità Onion con i membri e riceverai messaggi del gruppo automaticamente.",14,muted,false),-1,-2);
        dialogBuilder().setTitle("Invito: "+g.name).setView(panel).setPositiveButton("Accetta",(d,w)->{if(runtime.resolveGroup(g,true))openContact(g.code,g.name);}).setNeutralButton("Rifiuta",(d,w)->runtime.resolveGroup(g,false)).setNegativeButton("Più tardi",null).show();
    }
    private void leaveGroup(ChatStore.Contact g){
        dialogBuilder().setTitle("Abbandonare il gruppo?").setMessage("Non riceverai né invierai nuovi messaggi del gruppo. Gli altri continueranno a chattare quando connessi. La scelta verrà sincronizzata via Tor.").setPositiveButton("Abbandona",(d,w)->{if(runtime.resolveGroup(g,false)){if(displayed==g)leaveChat();else render();}}).setNegativeButton("Annulla",null).show();
    }
    private interface ContactChoice {void chosen(ChatStore.Contact contact);}
    private ArrayList<ChatStore.Contact> introChoices(String excluded){
        ArrayList<ChatStore.Contact> choices=new ArrayList<>();
        for(ChatStore.Contact c:store.contacts)if(runtime.directIntroPeer(c)&&!c.code.equals(excluded))choices.add(c);
        choices.sort((a,b)->a.name.compareToIgnoreCase(b.name));return choices;
    }
    private void chooseIntroContact(String title,String excluded,ContactChoice callback){
        ArrayList<ChatStore.Contact> choices=introChoices(excluded);
        if(choices.isEmpty()){showError("Aggiungi prima un altro contatto YapOn già approvato.");return;}
        startPicker(title,choices,1,selected->callback.chosen(selected.get(0)));
    }
    private void startPresentation(){
        if(introChoices(null).size()<2){showError("Per fare una presentazione servono due contatti YapOn già approvati.");return;}
        chooseIntroContact("Chi vuoi presentare?",null,this::presentFrom);
    }
    private void presentTo(ChatStore.Contact recipient){
        if(!runtime.directIntroPeer(recipient)){showError("Prima completa l’aggiunta di questo contatto.");return;}
        chooseIntroContact("Chi vuoi presentare?",recipient.code,subject->confirmIntroduce(recipient,subject,null));
    }
    private void presentFrom(ChatStore.Contact subject){
        if(!runtime.directIntroPeer(subject)){showError("Prima completa l’aggiunta di questo contatto.");return;}
        chooseIntroContact("A chi vuoi presentarlo?",subject.code,recipient->confirmIntroduce(recipient,subject,null));
    }
    private void introAttachment(ChatStore.Contact recipient){
        if(recipient==null||!attachmentTarget(recipient.code))return;
        final String code=recipient.code;
        Runnable phone=()->{if(attachmentTarget(code))privacyShare("contatto e numero di telefono",()->{if(attachmentTarget(code))media.contact(code);});};
        if(!runtime.directIntroPeer(recipient)){phone.run();return;}
        Picker p=new Picker("Condividi un contatto",introChoices(code),1,selected->{
            if(attachmentTarget(code))confirmIntroduce(recipient,selected.get(0),null);
        });
        p.phoneBook=phone;picker=p;render();
    }
    private void introSent(){
        ensureService();
        showError(runtime.consent?"Presentazione in coda.":"Presentazione in coda. Attiva Tor per inviarla.");
        if(screen==INTRODUCTIONS&&picker==null)fillIntroductions();else showIntroductions();
    }
    private void confirmAskIntro(ChatStore.Contact broker){
        dialogBuilder().setTitle("Chiedi un contatto").setMessage("Chiedi a "+broker.name+" di presentarti una persona. Sceglierà lui chi proporti; nessuna rubrica viene condivisa.")
            .setPositiveButton("Invia richiesta",(d,w)->{if(runtime.askIntroduction(broker))introSent();}).setNegativeButton("Annulla",null).show();
    }
    private void confirmIntroduce(ChatStore.Contact requester,ChatStore.Contact subject,String id){
        LinearLayout panel=column();panel.setPadding(dp(18),dp(7),dp(18),dp(12));
        LinearLayout people=row();people.setGravity(Gravity.CENTER);
        LinearLayout from=column();from.setGravity(Gravity.CENTER_HORIZONTAL);layout(from,contactAvatar(subject,22),56,56);gap(from,5);layout(from,centered(subject.name,15,ink,true),-1,-2);
        people.addView(from,new LinearLayout.LayoutParams(0,-2,1));Glyph arrow=new Glyph(this,"forward",accent);layout(people,arrow,36,36);
        LinearLayout to=column();to.setGravity(Gravity.CENTER_HORIZONTAL);layout(to,contactAvatar(requester,22),56,56);gap(to,5);layout(to,centered(requester.name,15,ink,true),-1,-2);
        people.addView(to,new LinearLayout.LayoutParams(0,-2,1));layout(panel,people,-1,-2);gap(panel,14);
        layout(panel,label("Presenta "+subject.name+" a "+requester.name+". Entrambi dovranno dare il consenso prima di scambiarsi il contatto.",14,muted,false),-1,-2);
        dialogBuilder().setTitle("Conferma presentazione").setView(panel).setPositiveButton("Presenta",(d,w)->{if(runtime.introduce(requester,subject,id))introSent();}).setNegativeButton("Annulla",null).show();
    }
    private String introStatus(IntroBook.Entry e){
        switch(e.state){
            case IntroBook.CHOOSE:return "Scegli un contatto";
            case IntroBook.OFFER_A:return "Presentazione proposta";
            case IntroBook.OFFER_C:return "Richiesta di contatto";
            case IntroBook.READY:return "Contatto disponibile";
            case IntroBook.WAIT_P:return "In attesa di una proposta";
            case IntroBook.WAIT_A:return "In attesa del destinatario";
            case IntroBook.WAIT_C:case IntroBook.WAIT_GRANT:return "In attesa del consenso";
            case IntroBook.GRANTED:return "Invito autorizzato";
            case IntroBook.FORWARDED:return runtime.introGrantQueued(e)?"Invito in coda":"Invito inoltrato";
            case IntroBook.DONE:return "Contatto aggiunto";
            case IntroBook.REFUSED:return "Non accettata";
            default:return "In attesa";
        }
    }
    private String introTitle(IntroBook.Entry e){
        if(e.role.equals(IntroBook.BROKER)){
            if(!e.subject.isEmpty())return runtime.introName(e.subject)+" → "+runtime.introName(e.requester);
            return runtime.introName(e.requester);
        }
        if(e.role.equals(IntroBook.SUBJECT)){
            try{return IntroWire.parseRequest(e.request,System.currentTimeMillis()).name;}
            catch(Exception ignored){return store.find(e.requester)!=null?runtime.introName(e.requester):runtime.introName(e.broker);}
        }
        if(!e.subject.isEmpty()){
            ChatStore.Contact known=store.find(e.subject);if(known!=null)return known.name;
            try{long now=System.currentTimeMillis();return IntroWire.parseGrant(e.grant,IntroWire.parseRequest(e.request,now),now).name;}catch(Exception ignored){}
        }
        return runtime.introName(e.broker);
    }
    private String introDescription(IntroBook.Entry e){
        switch(e.state){
            case IntroBook.CHOOSE:return "Ti chiede di presentargli un tuo contatto. Scegli chi vuoi fargli conoscere.";
            case IntroBook.OFFER_A:return runtime.introName(e.broker)+" propone di presentarti una persona. Autorizzando condividi il tuo nome, la chiave e l'indirizzo Onion solo per questa presentazione. Conoscerai l'altra persona dopo il suo consenso.";
            case IntroBook.OFFER_C:
                try{IntroWire.Request r=IntroWire.parseRequest(e.request,System.currentTimeMillis());return (e.direct?"Ti chiede il contatto dal gruppo.":"Vuole conoscerti tramite "+runtime.introName(e.broker)+".")+" Autorizzando condividi il tuo invito privato soltanto con questa persona.\nImpronta: "+Alias.shortCode(r.code);}
                catch(Exception ignored){return "Richiesta non valida o scaduta.";}
            case IntroBook.READY:
                try{long now=System.currentTimeMillis();IntroWire.Grant g=IntroWire.parseGrant(e.grant,IntroWire.parseRequest(e.request,now),now);return "Ha accettato. Puoi aggiungere il contatto.\nImpronta: "+Alias.shortCode(g.code);}
                catch(Exception ignored){return "Invito non valido o scaduto.";}
            case IntroBook.WAIT_P:return "La richiesta verrà ricevuta quando entrambi siete raggiungibili.";
            case IntroBook.WAIT_A:return "L’altra persona deve accettare la proposta.";
            case IntroBook.WAIT_C:case IntroBook.WAIT_GRANT:return "Attendi l'approvazione prima di scambiare il contatto.";
            case IntroBook.GRANTED:return "L’invito è valido solo per la persona approvata. Puoi revocarlo prima dell’uso.";
            case IntroBook.FORWARDED:return runtime.introGrantQueued(e)?"In attesa della conferma di consegna.":"Il destinatario può aggiungere il contatto.";
            case IntroBook.DONE:return "Il contatto è nella rubrica YapOn.";
            case IntroBook.REFUSED:return "La presentazione non è andata a buon fine.";
            default:return "";
        }
    }
    private void showIntroductions(){
        if(isFinishing()||isDestroyed()||setup!=null)return;
        closeAttachmentGallery();
        if(filterInput!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(filterInput.getWindowToken(),0);
        if(composer!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(composer.getWindowToken(),0);
        picker=null;
        if(screen!=INTRODUCTIONS){introReturn=screen;screen=INTRODUCTIONS;stopAudio();}
        render();
    }
    private void backIntroductions(){screen=introReturn==INTRODUCTIONS?CHATS:introReturn;render();}
    private void renderIntroductions(){
        titleBar("Presentazioni private",this::backIntroductions);scrollBody(16);introScroll=(ScrollView)body.getParent();fillIntroductions();
    }
    private void introSection(String title,int count,Runnable clear){
        LinearLayout heading=row();heading.setPadding(dp(2),dp(6),0,dp(5));
        heading.addView(label(title+" ("+count+")",16,ink,true),new LinearLayout.LayoutParams(0,-2,1));
        if(clear!=null){TextView delete=label("Svuota",14,danger,true);delete.setPadding(dp(12),dp(12),dp(7),dp(12));delete.setOnClickListener(v->clear.run());layout(heading,delete,-2,-2);}
        layout(body,heading,-1,-2);gap(body,4);
    }
    private void fillIntroductions(){
        if(screen!=INTRODUCTIONS||picker!=null||introScroll==null)return;
        int y=introScroll.getScrollY();body.removeAllViews();
        LinearLayout choices=column();choices.setPadding(dp(12),dp(10),dp(12),dp(9));choices.setBackground(outline(surface,edge,17));
        settingRow(choices,"person_add","Presenta un contatto","Fai conoscere due persone",this::startPresentation,accent);line(choices);
        settingRow(choices,"contacts","Chiedi un contatto","Chiedi a un amico di presentarti qualcuno",()->chooseIntroContact("A chi vuoi chiedere?",null,this::confirmAskIntro),accent);
        layout(body,choices,-1,-2);gap(body,9);layout(body,label("Solo con il consenso di entrambi. Scadenza: 48 ore. Nessuna rubrica condivisa.",12,muted,false),-1,-2);gap(body,10);
        List<IntroBook.Entry> entries=runtime.introList();ArrayList<IntroBook.Entry> todo=new ArrayList<>(),waiting=new ArrayList<>(),history=new ArrayList<>();
        for(IntroBook.Entry e:entries){if(e.action())todo.add(e);else if(runtime.introHistory(e))history.add(e);else waiting.add(e);}
        if(!todo.isEmpty()){introSection("Da rispondere",todo.size(),null);for(IntroBook.Entry e:todo)introCard(e,false);}
        if(!waiting.isEmpty()){introSection("In attesa",waiting.size(),null);for(IntroBook.Entry e:waiting)introCard(e,false);}
        if(!history.isEmpty()){introSection("Cronologia",history.size(),()->dialogBuilder().setTitle("Svuotare la cronologia?").setMessage("Elimina da questo telefono le presentazioni concluse. I contatti e le richieste in corso restano invariati.").setPositiveButton("Svuota",(d,w)->{if(runtime.clearIntroductionHistory())fillIntroductions();}).setNegativeButton("Annulla",null).show());for(IntroBook.Entry e:history)introCard(e,true);}
        if(entries.isEmpty()){
            gap(body,20);Glyph icon=new Glyph(this,"contacts",accent);icon.setBackground(shape(mint,22));
            LinearLayout empty=column();empty.setGravity(Gravity.CENTER_HORIZONTAL);layout(empty,icon,64,64);gap(empty,12);
            layout(empty,centered("Nessuna presentazione",19,ink,true),-1,-2);gap(empty,5);layout(empty,centered("Le nuove richieste e gli aggiornamenti appariranno qui.",14,muted,false),-1,-2);layout(body,empty,-1,-2);
        }
        final ScrollView sc=introScroll;sc.post(()->{if(introScroll==sc)sc.scrollTo(0,y);});
    }
    private void introCard(IntroBook.Entry e,boolean historical){
        LinearLayout card=column();card.setPadding(dp(13),dp(12),dp(13),dp(12));card.setBackground(outline(surface,edge,16));
        LinearLayout header=row();Glyph person=new Glyph(this,e.role.equals(IntroBook.BROKER)?"contacts":"profile",accent);person.setBackground(shape(mint,15));layout(header,person,43,43);horizontalGap(header,10);
        LinearLayout words=column();layout(words,label(introTitle(e),16,ink,true),-1,-2);
        layout(words,label(new SimpleDateFormat("dd/MM · HH:mm",Locale.ITALIAN).format(new Date(e.created)),11,muted,false),-1,-2);
        header.addView(words,new LinearLayout.LayoutParams(0,-2,1));
        if(historical)layout(header,iconButton("trash",danger,false,"Elimina presentazione",()->deleteIntroduction(e.id)),46,48);
        layout(card,header,-1,-2);gap(card,8);
        TextView state=label(introStatus(e),13,e.action()?accent:e.state.equals(IntroBook.REFUSED)?muted:historical?accent:ink,true);state.setPadding(dp(10),dp(5),dp(10),dp(5));state.setBackground(shape(e.action()||historical&&!e.state.equals(IntroBook.REFUSED)?mint:secondary,10));layout(card,state,-2,-2);
        gap(card,7);layout(card,label(introDescription(e),14,muted,false),-1,-2);
        if(e.action()){
            gap(card,10);LinearLayout buttons=row();String primary=e.state.equals(IntroBook.CHOOSE)?"Scegli contatto":e.state.equals(IntroBook.READY)?"Aggiungi":"Autorizza";
            TextView decline=action("Rifiuta",false,()->{if(runtime.resolveIntro(e.id,false))fillIntroductions();});
            buttons.addView(decline,new LinearLayout.LayoutParams(0,-2,1));horizontalGap(buttons,8);buttons.addView(action(primary,true,()->resolveIntroCard(e.id)),new LinearLayout.LayoutParams(0,-2,1.4f));layout(card,buttons,-1,-2);
        }else if(!historical){
            gap(card,8);TextView cancel=label(e.state.equals(IntroBook.GRANTED)?"Revoca invito":"Annulla presentazione",14,danger,true);cancel.setGravity(Gravity.CENTER_VERTICAL);cancel.setMinHeight(dp(44));cancel.setOnClickListener(v->deleteIntroduction(e.id));layout(card,cancel,-1,-2);
        }
        layout(body,card,-1,-2);gap(body,10);
    }
    private IntroBook.Entry findIntroduction(String id){for(IntroBook.Entry e:runtime.introList())if(e.id.equals(id))return e;return null;}
    private void resolveIntroCard(String id){
        IntroBook.Entry e=findIntroduction(id);if(e==null||!e.action()){fillIntroductions();return;}
        if(e.state.equals(IntroBook.CHOOSE)){
            ChatStore.Contact recipient=store.find(e.requester);
            if(!runtime.directIntroPeer(recipient)){showError("Il contatto non è disponibile.");return;}
            chooseIntroContact("Chi vuoi presentare?",recipient.code,subject->confirmIntroduce(recipient,subject,id));
        }else{
            boolean adding=e.state.equals(IntroBook.READY);String subject=e.subject;
            if(runtime.resolveIntro(id,true)){
                if(adding){ChatStore.Contact contact=store.find(subject);if(contact!=null&&!contact.groupOnly){openContact(contact.code,contact.name);return;}}
                ensureService();fillIntroductions();
            }
        }
    }
    private void deleteIntroduction(String id){
        IntroBook.Entry e=findIntroduction(id);if(e==null){fillIntroductions();return;}
        boolean history=runtime.introHistory(e);
        String title=history?"Eliminare presentazione?":e.state.equals(IntroBook.GRANTED)?"Revocare l’invito?":"Annullare presentazione?";
        String message=history?"Viene rimossa da questo telefono. Le chat e i contatti già aggiunti non cambiano.":"Interrompe questa presentazione su questo telefono e annulla eventuali inviti locali non ancora usati. Gli altri verranno avvisati tramite Tor quando possibile; le loro copie non vengono cancellate.";
        dialogBuilder().setTitle(title).setMessage(message).setPositiveButton(history?"Elimina":"Annulla presentazione",(d,w)->{if(runtime.dismissIntroduction(id))fillIntroductions();}).setNegativeButton("Indietro",null).show();
    }
    private void addContact(){
        if(filterInput!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(filterInput.getWindowToken(),0);
        previousScreen=screen;screen=ADD;render();
    }
    private void renderAdd(){
        titleBar("Nuovo contatto",()->{screen=previousScreen==ADD?CHATS:previousScreen;render();});scrollBody(18);gap(body,8);
        int presentationCount=runtime.introActions();layout(body,action(presentationCount==0?"Presentazioni private":"Presentazioni private · "+presentationCount,false,this::showIntroductions),-1,-2);gap(body,8);
        LinearLayout tiles=row();LinearLayout scan=column();scan.setGravity(Gravity.CENTER);scan.setBackground(shape(primaryFill(),18));layout(scan,new Glyph(this,"qr",Color.WHITE),47,47);layout(scan,centered("Scansiona QR",15,Color.WHITE,true),-1,-2);scan.setContentDescription("Scansiona QR");scan.setOnClickListener(v->scanQr());tiles.addView(scan,new LinearLayout.LayoutParams(0,dp(120),1));horizontalGap(tiles,10);
        LinearLayout paste=column();paste.setGravity(Gravity.CENTER);paste.setBackground(shape(mint,18));layout(paste,new Glyph(this,"link",accent),47,47);layout(paste,centered("Incolla invito",15,ink,true),-1,-2);paste.setContentDescription("Incolla invito");paste.setOnClickListener(v->pasteInvite());tiles.addView(paste,new LinearLayout.LayoutParams(0,dp(120),1));layout(body,tiles,-1,-2);gap(body,16);
        LinearLayout codeCard=column();codeCard.setBackground(outline(surface,edge,16));codeCard.setPadding(dp(13),dp(13),dp(13),dp(13));
        layout(codeCard,label("Cerca nei tuoi contatti",16,ink,true),-1,-2);gap(codeCard,8);
        EditText code=new EditText(this);shortCodeInput=code;code.setSingleLine(true);code.setTextSize(20);code.setTextColor(ink);code.setHintTextColor(muted);code.setGravity(Gravity.CENTER);code.setHint("0000-0000-0000-0000");code.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789-"));code.setRawInputType(android.text.InputType.TYPE_CLASS_NUMBER);code.setText(ShortCodeFormat.format(shortCodeDraft));code.setSelectAllOnFocus(false);
        code.addTextChangedListener(new android.text.TextWatcher(){
            boolean formatting;String before="";int start,count,after;
            public void beforeTextChanged(CharSequence t,int a,int c,int n){if(!formatting){before=t.toString();start=a;count=c;after=n;}}
            public void onTextChanged(CharSequence t,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable e){if(formatting)return;String now=e.toString();int caret=Math.max(0,code.getSelectionStart());int digits=ShortCodeFormat.digits(now.substring(0,Math.min(caret,now.length()))).length();
                if(count==1&&after==0&&start<before.length()&&before.charAt(start)=='-'&&start>0&&start<=now.length()){now=now.substring(0,start-1)+now.substring(start);digits=Math.max(0,digits-1);}
                String f=ShortCodeFormat.format(now);formatting=true;try{if(!f.equals(e.toString()))e.replace(0,e.length(),f);code.setSelection(ShortCodeFormat.cursor(f,digits));}finally{formatting=false;}shortCodeDraft=f;
            }
        });
        layout(codeCard,code,-1,56);gap(codeCard,8);layout(codeCard,action("Cerca codice",true,()->findShortCode(code)),-1,-2);gap(codeCard,9);
        layout(codeCard,label("Per aggiungere una persona nuova usa il suo QR o link firmato. Non esiste una rubrica pubblica.",13,muted,false),-1,-2);
        layout(body,codeCard,-1,-2);gap(body,13);
        LinearLayout privateNote=row();layout(privateNote,new Glyph(this,"shield",muted),34,38);privateNote.addView(label("Condividi l'invito solo con chi conosci.",14,muted,false),new LinearLayout.LayoutParams(0,-2,1));layout(body,privateNote,-1,-2);gap(body,14);line(body);
        int count=runtime.requestList().size();settingRow(body,"contacts","Richieste ricevute",count==0?"Nessuna richiesta in attesa":count+" in attesa",this::showRequests);line(body);gap(body,10);layout(body,action("Mostra il mio invito",false,()->{displayed=null;screen=PROFILE;render();}),-1,-2);
    }
    private void findShortCode(EditText field){
        String digits=ShortCodeFormat.digits(field.getText().toString());if(digits.length()!=16){field.setError("Inserisci 16 cifre.");return;}
        String code=ShortCodeFormat.format(digits);if(code.equals(Alias.shortCode(me.code))){showError("Questo è il tuo codice.");return;}
        ArrayList<ChatStore.Contact> results=new ArrayList<>();for(ChatStore.Contact c:store.contacts)if(!c.isGroup()&&!c.groupOnly&&code.equals(Alias.shortCode(c.code)))results.add(c);
        if(results.isEmpty()){dialogBuilder().setTitle("Contatto non trovato").setMessage("Il codice è un'impronta, non un indirizzo Tor. Chiedi alla persona il QR o il link privato per aggiungerla senza server di ricerca.").setPositiveButton("Scansiona QR",(d,w)->scanQr()).setNeutralButton("Incolla link",(d,w)->pasteInvite()).setNegativeButton("Chiudi",null).show();return;}
        if(results.size()==1){ChatStore.Contact c=results.get(0);openContact(c.code,c.name);return;}
        startPicker("Più contatti con questo codice",results,1,selected->showIdentity(selected.get(0)));
    }
    private void pasteInvite(){
        LinearLayout form=column();form.setPadding(dp(20),dp(8),dp(20),dp(8));layout(form,label("Incolla il link privato oppure l’invito completo. Non esiste un elenco pubblico di utenti.",14,muted,false),-1,-2);
        EditText input=new EditText(this);input.setHint("Incolla il link di invito");input.setMinLines(2);input.setMaxLines(5);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);layout(form,input,-1,-2);
        AlertDialog d=dialogBuilder().setTitle("Incolla invito").setView(form).setPositiveButton("Importa",null).setNegativeButton("Annulla",null).create();d.show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{TorInvite i=InviteLink.parse(input.getText().toString());if(i.code.equals(me.code))throw new IllegalArgumentException();d.dismiss();importInvite(i);}catch(Exception e){input.setError("Invito non valido o firma errata.");}});
    }

    private void importInvite(TorInvite i){
        if(i.code.equals(me.code)){showError("Questo è il tuo invito.");return;}ChatStore.Contact old=store.find(i.code);boolean changed=old!=null&&!old.onion.isEmpty()&&!old.onion.equals(i.onion);
        dialogBuilder().setTitle(changed?"Indirizzo Onion modificato":"Nuovo contatto").setMessage("Impronta: "+Alias.shortCode(i.code)+"\n\n"+(changed?"La chiave dell'app corrisponde ma l'indirizzo Onion è cambiato. Verifica tramite un canale fidato prima di sostituirlo.":"Confronta l'impronta con la persona che ti ha consegnato l'invito. Per una verifica forte confronta anche la chiave completa.")).setNeutralButton("Identità",(d,w)->dialogBuilder().setTitle("Chiave pubblica e Onion").setMessage(i.code+"\n\n"+i.onion+".onion").setPositiveButton("Torna all’invito",(x,y)->importInvite(i)).setNegativeButton("Annulla",null).show()).setPositiveButton(changed?"Aggiorna":"Aggiungi",(d,w)->{
            ChatStore.Contact c=store.find(i.code);boolean fresh=c==null;if(fresh){c=new ChatStore.Contact(i.code,"Contatto "+Alias.shortCode(i.code).substring(0,4));store.contacts.add(c);}String previous=c.onion,cap=c.inviteCap;boolean visibleBefore=c.chatVisible,hiddenBefore=c.groupOnly;c.onion=i.onion;c.inviteCap=i.cap;c.chatVisible=true;c.groupOnly=false;
            if(!persist()){c.onion=previous;c.inviteCap=cap;c.chatVisible=visibleBefore;c.groupOnly=hiddenBefore;if(fresh)store.contacts.remove(c);return;}runtime.forget(c);displayed=c;screen=0;connect(c);render();
        }).setNegativeButton("Annulla",null).show();
    }
    private void scanQr(){dialogBuilder().setTitle("Leggi QR invito").setItems(new String[]{"Fotografa QR","Scegli immagine QR"},(d,w)->{
        try{if(w==0){if(checkSelfPermission(android.Manifest.permission.CAMERA)!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.CAMERA},QR_CAMERA);return;}launchQrCamera();}else startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),QR_IMAGE);}catch(Exception e){if(qrCapture!=null){qrCapture.delete();qrCapture=null;}showError("Fotocamera o selettore non disponibile.");}
    }).show();}
    private void launchQrCamera(){try{qrCapture=new File(CaptureProvider.dir(this),UUID.randomUUID()+".jpg");if(!qrCapture.createNewFile())throw new IOException();Uri u=Uri.parse("content://"+getPackageName()+".capture/"+qrCapture.getName());Intent intent=new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).putExtra(android.provider.MediaStore.EXTRA_OUTPUT,u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);intent.setClipData(ClipData.newRawUri("QR invito",u));startActivityForResult(intent,QR_CAMERA);}catch(Exception e){if(qrCapture!=null){qrCapture.delete();qrCapture=null;}showError("Fotocamera non disponibile.");}}
    private void decodeQr(MediaActions.Source source,Runnable cleanup){media.io.execute(()->{try{BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;try(InputStream in=source.open()){BitmapFactory.decodeStream(in,null,o);}if(o.outWidth<=0||o.outHeight<=0||(long)o.outWidth*o.outHeight>80_000_000L)throw new IOException();o.inSampleSize=1;while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>2200)o.inSampleSize*=2;o.inJustDecodeBounds=false;Bitmap b;try(InputStream in=source.open()){b=BitmapFactory.decodeStream(in,null,o);}if(b==null)throw new IOException();try{TorInvite i=InviteLink.parse(QrCode.decode(b));runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())importInvite(i);});}finally{b.recycle();}
        }catch(Exception|OutOfMemoryError e){runOnUiThread(()->showError("QR non leggibile o invito non valido."));}finally{if(cleanup!=null)cleanup.run();}});}
    private void rotateInvite(){dialogBuilder().setTitle("Rigenerare l'invito?").setMessage("I vecchi inviti non ancora utilizzati non saranno più validi. I contatti già autorizzati rimangono.").setPositiveButton("Rigenera",(d,w)->{try{runtime.rotateInvite();updateProfileQr();showError("Invito aggiornato.");}catch(Exception e){showError("Operazione non riuscita.");}}).setNegativeButton("Annulla",null).show();}
    private void toggleProtection(){
        if(runtime.protection.enabled()){runtime.setProtection(false);render();return;}
        dialogBuilder().setTitle("Attivare l’antivirus locale?").setMessage("Analizza gli allegati prima di mostrarli in chat e controlla i collegamenti nei messaggi. Firme pubbliche aggiornate tramite Tor; nessun contenuto viene inviato alla fonte. I file sospetti o non ispezionabili restano isolati. Non garantisce il rilevamento di tutti i malware.").setPositiveButton("Attiva",(d,w)->{runtime.setProtection(true);render();}).setNegativeButton("Annulla",null).show();
    }
    private void protectionSettings(){settingsPage(PROTECTION);}
    private void renderProtection(){
        titleBar("Antivirus",this::settingsBack);scrollBody(20);
        layout(body,label("Protezione sul dispositivo",22,ink,true),-1,-2);gap(body,6);
        layout(body,label("Scansione privata degli allegati ricevuti, prima della consegna. Nessun file o hash viene inviato a servizi esterni.",14,muted,false),-1,-2);gap(body,12);
        switchRow(body,"shield","Antivirus attivo",runtime.protection.enabled(),this::toggleProtection);line(body);
        switchRow(body,"lock","Modalità rigorosa",runtime.protection.strict(),()->{runtime.protection.strict(!runtime.protection.strict());render();});
        layout(body,label("In aggiunta, isola eseguibili riconosciuti e alcuni contenuti attivi, anche legittimi.",12,muted,false),-1,-2);line(body);
        settingRow(body,"refresh","Aggiorna firme","Automaticamente ogni 24 ore con Tor attivo",()->runtime.updateProtection());
        protectionStatus=label("",13,muted,false);layout(body,protectionStatus,-1,-2);line(body);
        settingRow(body,"file","Importa firme locali",runtime.protection.customStatus(),this::importAvPack);line(body);
        settingRow(body,"shield","Quarantena","Visualizza ed elimina gli allegati isolati",()->{screen=QUARANTINE;render();});
        quarantineStatus=label("",13,muted,false);layout(body,quarantineStatus,-1,-2);line(body);
        gap(body,14);layout(body,label("Controllo SHA-256, firme di contenuto, indicatori euristici, ZIP e GZIP. Gli archivi non leggibili o oltre i limiti vengono isolati. Il database pubblico SI-CERT non copre tutte le minacce. Non è un antivirus di sistema.",12,muted,false),-1,-2);updateStatus();
    }
    private void importAvPack(){
        dialogBuilder().setTitle("Importa firme locali").setMessage("Seleziona un file .hsb (hash SHA-256) o .ndb (soltanto sequenze esadecimali letterali, tipo 0 e offset *). Le regole incompatibili vengono ignorate. Il nuovo pacchetto sostituisce le firme personalizzate precedenti; usa solo fonti fidate.").setPositiveButton("Scegli file",(d,w)->{try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),AV_IMPORT);}catch(Exception e){showError("Selettore non disponibile.");}}).setNegativeButton("Annulla",null).show();
    }
    private void renderQuarantine(){
        titleBar("Quarantena",()->{screen=PROTECTION;render();});scrollBody(20);
        layout(body,label("Gli allegati isolati non possono essere aperti, condivisi o ripristinati. Restano cifrati sul dispositivo.",14,muted,false),-1,-2);gap(body,12);
        java.util.List<QuarantineStore.Entry> entries=runtime.quarantine.list();
        if(entries.isEmpty()){layout(body,centered("Nessun allegato in quarantena",16,muted,true),-1,100);return;}
        settingRow(body,"trash","Svuota quarantena",entries.size()+" allegati · eliminazione definitiva",()->dialogBuilder().setTitle("Svuotare la quarantena?").setMessage("Tutti gli allegati isolati verranno eliminati definitivamente.").setPositiveButton("Elimina",(d,w)->{if(!runtime.quarantine.clear())showError("Eliminazione non riuscita.");render();}).setNegativeButton("Annulla",null).show(),danger);line(body);
        for(QuarantineStore.Entry e:entries){
            String kind=e.verdict==DeepScanner.Verdict.MALICIOUS?"Firma rilevata":e.verdict==DeepScanner.Verdict.SUSPICIOUS?"Sospetto":"Non ispezionabile";
            settingRow(body,"shield",e.name,kind+" · "+e.reason+" · "+(e.meta.size/1024+1)+" KB",()->dialogBuilder().setTitle("Allegato isolato").setMessage(kind+"\n"+e.reason+"\n"+new java.text.SimpleDateFormat("dd/MM/yyyy HH:mm",Locale.ITALIAN).format(new Date(e.time))+"\n\nIl contenuto non è accessibile dalla chat.").setPositiveButton("Elimina",(d,w)->{if(!runtime.quarantine.delete(e))showError("Eliminazione non riuscita.");render();}).setNegativeButton("Chiudi",null).show());line(body);
        }
    }
    private void toggleAvatarShare(){boolean next=!runtime.shareAvatar;Runnable change=()->{try{runtime.setAvatarShare(next);render();}catch(Exception e){showError("Impostazione non salvata.");}};
        if(next)dialogBuilder().setTitle("Condividere la foto profilo?").setMessage("La tua foto può rivelare la tua identità ai contatti. L'immagine viene ricodificata senza EXIF.").setPositiveButton("Consenti",(d,w)->change.run()).setNegativeButton("Annulla",null).show();else change.run();}
    private void openContact(String full,String name){
        picker=null;
        stopAudio();historyLimit=250;ChatStore.Contact c=store.find(full);if(c!=null&&c.groupOnly)return;if(c!=null&&c.isGroup()&&c.groupState!=GroupWire.ACTIVE){if(c.groupState==GroupWire.PENDING)groupInvitation(c);return;}if(c==null)return;
        c.chatVisible=true;runtime.cleanupEphemeral(c);persist();displayed=c;screen=CHATS;
        if(!notificationMessage.isEmpty())for(int i=0;i<c.messages.size();i++)if(c.messages.get(i).id.equals(notificationMessage)){historyLimit=Math.max(historyLimit,c.messages.size()-i);break;}
        connect(c);render();
    }
    private void updateContactTitle(ChatStore.Contact c){if(displayed==c&&chatTitle!=null)chatTitle.setText(c.name);else if(displayed==null&&screen!=2&&contactRows!=null){contactRows.removeAllViews();renderContacts(screen==0);}}
    private void deleteChat(ChatStore.Contact c,boolean contact){
        if(c==null)return;if(c.isGroup()&&contact){leaveGroup(c);return;}dialogBuilder().setTitle(contact?"Elimina contatto?":"Cancella chat?")
          .setMessage(contact?"Rimuove il contatto, la cronologia e le eventuali richieste di cancellazione non ancora confermate da questo dispositivo.":"Elimina la cronologia, annulla gli invii e le richieste di cancellazione ancora in attesa. Il contatto resta nella rubrica. Non ritira eventuali copie già ricevute.")
          .setPositiveButton("Elimina",(d,w)->{
              ArrayList<ChatStore.Message> old=new ArrayList<>(c.messages);boolean before=c.chatVisible;int unreadBefore=c.unread;
              LinkedHashSet<String> oldIds=new LinkedHashSet<>(c.deletedIds),oldRevokes=new LinkedHashSet<>(c.pendingRevokes);LinkedHashMap<String,LinkedHashSet<String>> oldGroupRevokes=new LinkedHashMap<>(c.groupRevokes);boolean oldBlocked=c.revokeBlocked;int index=store.contacts.indexOf(c);
              if(contact)store.contacts.remove(c);
              else{for(ChatStore.Message m:c.messages)if(!m.out)c.deletedIds.add(m.id);while(c.deletedIds.size()>2000)c.deletedIds.remove(c.deletedIds.iterator().next());c.messages.clear();c.pendingRevokes.clear();c.groupRevokes.clear();c.revokeBlocked=false;c.chatVisible=false;c.unread=0;}
              if(!persist()){if(contact)store.contacts.add(Math.max(0,index),c);else{c.messages.addAll(old);c.deletedIds.clear();c.deletedIds.addAll(oldIds);c.pendingRevokes.addAll(oldRevokes);c.groupRevokes.putAll(oldGroupRevokes);c.revokeBlocked=oldBlocked;c.chatVisible=before;c.unread=unreadBefore;}return;}
              runtime.forget(c);if(contact)runtime.repairGroupRoutes();stopAudio();for(ChatStore.Message m:old)if(m.attachment()){ClipboardMediaProvider.invalidate(m.blob);OpenAttachmentProvider.invalidate(m.blob);runtime.deleteBlobIfUnused(m.blob);thumbs.evictAll();audioAnalysis.remove(m.blob);}if(contact){runtime.deleteBlobIfUnused(c.avatar);thumbs.evictAll();}if(displayed==c)displayed=null;drafts.remove(c.code);if(composerContact.equals(c.code)){composer=null;composerContact="";}screen=contact?CONTACTS:CHATS;render();
          }).setNegativeButton("Annulla",null).show();
    }
    private Runnable validContact(ChatStore.Contact c,Runnable action){
        return ()->{if(store.find(c.code)==c)action.run();};
    }
    private void contactMenu(View anchor,ChatStore.Contact c){
        if(c.isGroup()&&c.groupState==GroupWire.PENDING){groupInvitation(c);return;}
        YapOnMenu menu=newActionMenu();
        if(c.isGroup()){
            menu.add("chat","Apri gruppo",validContact(c,()->openContact(c.code,c.name)))
                .add("info","Info gruppo",validContact(c,()->groupDetails(c))).divider()
                .danger("trash","Cancella chat",validContact(c,()->deleteChat(c,false)))
                .danger("exit","Abbandona gruppo",validContact(c,()->leaveGroup(c)));
        }else{
            menu.add("chat","Apri chat",validContact(c,()->openContact(c.code,c.name)))
                .add("phone","Chiamata vocale",validContact(c,()->{displayed=c;startCall(false);}))
                .add("videocam","Videochiamata",validContact(c,()->{displayed=c;startCall(true);}))
                .add("profile","Informazioni contatto",validContact(c,()->contactDetails(c)));
            if(runtime.directIntroPeer(c))menu.add("person_add","Presenta a un amico",validContact(c,()->presentFrom(c)));
            menu.divider()
                .danger("trash","Cancella chat",validContact(c,()->deleteChat(c,false)))
                .danger("person_remove","Elimina contatto",validContact(c,()->deleteChat(c,true)));
        }
        menu.show(anchor);
    }
    private View buildScrollDownButton(){
        GradientDrawable bg=new GradientDrawable();bg.setShape(GradientDrawable.OVAL);bg.setColor(night?0xCC192936:0xCCFFFFFF);bg.setStroke(dp(1),night?0xff30424E:0xffE3E9EA);
        Glyph arrow=new Glyph(this,"arrow_down",night?0xffEAF2F5:0xff15243C);arrow.setBackground(bg);arrow.setElevation(dp(4));
        arrow.setOnClickListener(v->{if(messageScroll!=null&&messageList!=null)messageScroll.smoothScrollTo(0,messageList.getHeight());});
        return arrow;
    }
    private void chatMenu(View anchor){
        ChatStore.Contact c=displayed;if(c==null)return;
        YapOnMenu menu=newActionMenu();
        if(c.isGroup()){
            menu.add("info","Info gruppo",validContact(c,()->groupDetails(c)))
                .add("timer","Messaggi effimeri",validContact(c,()->ephemeralPicker(c)))
                .add("image","Tema della chat",this::wallpaperPicker)
                .sub("more","Altro",()->chatMenuAltro(anchor,c));
        }else{
            menu.add("profile","Visualizza contatto",validContact(c,()->contactDetails(c)))
                .add("timer","Messaggi effimeri",validContact(c,()->ephemeralPicker(c)))
                .add("image","Tema della chat",this::wallpaperPicker)
                .sub("more","Altro",()->chatMenuAltro(anchor,c));
        }
        menu.show(anchor);
    }
    private void chatMenuAltro(View anchor,ChatStore.Contact c){
        YapOnMenu sub=newActionMenu();
        if(c.isGroup()){
            sub.add("refresh","Riprova Tor",validContact(c,()->runtime.retry(c)))
                .add("shortcut","Aggiungi collegamento",validContact(c,()->addLauncherShortcut(c)))
                .divider()
                .danger("trash","Svuota chat",validContact(c,()->clearChat(c)))
                .danger("exit","Abbandona gruppo",validContact(c,()->leaveGroup(c)));
        }else{
            sub.add("refresh","Riprova Tor",validContact(c,()->{runtime.retry(c);if(!runtime.consent)askConsent();}))
                .add("info","Dettagli connessione",validContact(c,()->connectionDiagnostics(c)))
                .add("shield","Verifica identità",validContact(c,()->showIdentity(c)));
            if(runtime.directIntroPeer(c))sub.divider().add("person_add","Presenta un contatto",validContact(c,()->presentTo(c))).add("contacts","Chiedi un contatto",validContact(c,()->confirmAskIntro(c)));
            sub.divider().add("shortcut","Aggiungi collegamento",validContact(c,()->addLauncherShortcut(c)))
                .divider()
                .danger("trash","Svuota chat",validContact(c,()->clearChat(c)))
                .danger("person_remove","Elimina contatto",validContact(c,()->deleteChat(c,true)));
        }
        sub.show(anchor);
    }
    private void clearChat(ChatStore.Contact c){
        dialogBuilder().setTitle("Svuotare la chat?").setMessage("Elimina tutti i messaggi di questa chat. Il contatto resta nella rubrica.")
            .setPositiveButton("Svuota",(d,w)->{
                ArrayList<ChatStore.Message> old=new ArrayList<>(c.messages);int unreadBefore=c.unread;
                for(ChatStore.Message m:c.messages)if(!m.out)c.deletedIds.add(m.id);while(c.deletedIds.size()>2000)c.deletedIds.remove(c.deletedIds.iterator().next());
                c.messages.clear();c.unread=0;
                if(!persist()){c.messages.addAll(old);c.unread=unreadBefore;return;}
                stopAudio();for(ChatStore.Message m:old)if(m.attachment()){ClipboardMediaProvider.invalidate(m.blob);OpenAttachmentProvider.invalidate(m.blob);runtime.deleteBlobIfUnused(m.blob);thumbs.evictAll();audioAnalysis.remove(m.blob);}
                render();
            }).setNegativeButton("Annulla",null).show();
    }
    private void ephemeralPicker(ChatStore.Contact c){
        long current=c.ephemeralTimer;long[] values={0L,86400000L,604800000L,7776000000L};
        String[] labels={"No","24 ore","7 giorni","90 giorni"};
        String[] descs={"I messaggi non vengono eliminati automaticamente","I messaggi spariscono dopo 24 ore","I messaggi spariscono dopo 7 giorni","I messaggi spariscono dopo 90 giorni"};
        int sel=0;for(int i=0;i<values.length;i++)if(values[i]==current){sel=i;break;}final int[] selected={sel};
        LinearLayout root=column();root.setBackgroundColor(bg);
        LinearLayout top=row();top.setPadding(dp(12),dp(6),dp(12),dp(6));top.setBackgroundColor(bg);
        layout(top,iconButton("back",ink,false,"Chiudi",()->{if(root.getTag()instanceof Dialog)((Dialog)root.getTag()).dismiss();}),43,48);
        top.addView(label("Messaggi effimeri",19,ink,true),new LinearLayout.LayoutParams(0,-2,1));
        root.addView(top,new LinearLayout.LayoutParams(-1,-2));
        ScrollView scroll=new ScrollView(this);LinearLayout body=column();body.setPadding(dp(24),dp(16),dp(24),dp(24));
        Glyph icon=new Glyph(this,"timer",accent);icon.setBackground(shape(mint,24));layout(body,icon,72,72);gap(body,16);
        layout(body,label("Messaggi effimeri",24,ink,true),-1,-2);gap(body,10);
        layout(body,label("Quando attivi i messaggi effimeri, i messaggi inviati e ricevuti in questa chat verranno eliminati automaticamente dopo il periodo scelto. Questa impostazione si applica a tutti i messaggi della conversazione.",14,muted,false),-1,-2);gap(body,20);
        LinearLayout options=column();options.setBackground(outline(surface,edge,16));options.setPadding(dp(4),dp(4),dp(4),dp(4));
        for(int i=0;i<labels.length;i++){final int idx=i;
            LinearLayout opt=row();opt.setPadding(dp(14),dp(14),dp(14),dp(14));opt.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout text=column();layout(text,label(labels[i],16,ink,true),-1,-2);layout(text,label(descs[i],13,muted,false),-1,-2);
            opt.addView(text,new LinearLayout.LayoutParams(0,-2,1));
            View radio=new View(this);int sz=dp(22);radio.setMinimumWidth(sz);radio.setMinimumHeight(sz);
            radio.setBackground(shape(selected[0]==i?accent:edge,11));if(selected[0]==i){radio.setForeground(shape(Color.WHITE,6));radio.setForegroundGravity(Gravity.CENTER);}
            layout(opt,radio,22,22);
            opt.setOnClickListener(v->{selected[0]=idx;runtime.setEphemeralTimer(c,values[idx]);
                showError(values[idx]==0?"Messaggi effimeri disattivati":"I messaggi spariranno dopo "+labels[idx]);
                if(root.getTag()instanceof Dialog)((Dialog)root.getTag()).dismiss();render();});
            layout(options,opt,-1,-2);
            if(i<labels.length-1){View line=new View(this);line.setBackgroundColor(edge);layout(options,line,-1,1);}
        }
        layout(body,options,-1,-2);gap(body,16);
        layout(body,label("I messaggi già presenti nella chat non vengono eliminati retroattivamente quando si cambia l'impostazione.",13,muted,false),-1,-2);
        scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        AlertDialog d=new AlertDialog.Builder(this).setView(root).create();root.setTag(d);
        if(d.getWindow()!=null){d.getWindow().setLayout(-1,-1);d.getWindow().setBackgroundDrawableResource(android.R.color.transparent);d.getWindow().setStatusBarColor(bg);d.getWindow().getDecorView().setSystemUiVisibility(night?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);}
        d.show();
    }
    private void addLauncherShortcut(ChatStore.Contact c){
        if(Build.VERSION.SDK_INT<Build.VERSION_CODES.O){showError("Non supportato su questa versione di Android.");return;}
        ShortcutManager sm=getSystemService(ShortcutManager.class);
        if(sm==null||!sm.isRequestPinShortcutSupported()){showError("Il launcher non supporta i collegamenti.");return;}
        Intent chat=new Intent(this,MainActivity.class);chat.setAction("OPEN_CHAT");chat.putExtra("contact",c.code);chat.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int s=dp(108);Bitmap bmp=Bitmap.createBitmap(s,s,Bitmap.Config.ARGB_8888);Canvas cv=new Canvas(bmp);
        Bitmap avatar=null;
        try{BlobStore.Meta m=contactMeta(c);if(m!=null){byte[] data=blobs.read(m,0);if(data!=null)avatar=BitmapFactory.decodeByteArray(data,0,data.length);}}catch(Exception ignored){}
        if(avatar!=null){Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);float r=s/2f;Path clip=new Path();clip.addCircle(r,r,r,Path.Direction.CW);cv.clipPath(clip);cv.drawBitmap(avatar,new Rect(0,0,avatar.getWidth(),avatar.getHeight()),new RectF(0,0,s,s),p);}
        else{Paint bp=new Paint(Paint.ANTI_ALIAS_FLAG);bp.setColor(accent);cv.drawCircle(s/2f,s/2f,s/2f,bp);Paint tp=new Paint(Paint.ANTI_ALIAS_FLAG);tp.setColor(Color.WHITE);tp.setTextSize(s*0.45f);tp.setTextAlign(Paint.Align.CENTER);String ini=c.name.isEmpty()?"?":c.name.substring(0,1).toUpperCase();tp.getTextBounds(ini,0,1,new Rect());cv.drawText(ini,s/2f,s/2f-((tp.descent()+tp.ascent())/2),tp);}
        android.graphics.drawable.Icon icon=android.graphics.drawable.Icon.createWithBitmap(bmp);
        ShortcutInfo info=new ShortcutInfo.Builder(this,"chat_"+c.code).setShortLabel(c.name).setLongLabel(c.name).setIcon(icon).setIntent(chat).build();
        sm.requestPinShortcut(info,null);
    }
    private String ringtoneName(String uri){
        if(uri==null||uri.isEmpty())return "Predefinito Android";
        try{Ringtone r=RingtoneManager.getRingtone(this,Uri.parse(uri));if(r!=null){String n=r.getTitle(this);r.stop();return n;}}catch(Exception ignored){}
        return "Personalizzato";
    }
    private void pickAppNotificationSound(){
        Intent i=new Intent(RingtoneManager.ACTION_RINGTONE_PICKER);i.putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE,RingtoneManager.TYPE_NOTIFICATION);
        i.putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE,"Suono notifiche");i.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT,true);i.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT,true);
        if(!runtime.notificationSoundUri.isEmpty())i.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,Uri.parse(runtime.notificationSoundUri));
        else i.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,android.provider.Settings.System.DEFAULT_NOTIFICATION_URI);
        try{startActivityForResult(i,RINGTONE_APP);}catch(Exception e){showError("Selettore suoni non disponibile.");}
    }
    private void pickContactNotificationSound(ChatStore.Contact c){
        Intent i=new Intent(RingtoneManager.ACTION_RINGTONE_PICKER);i.putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE,RingtoneManager.TYPE_NOTIFICATION);
        i.putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE,"Suono per "+c.name);i.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT,true);i.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT,true);
        String existing=c.notificationSound.isEmpty()||"default".equals(c.notificationSound)?runtime.notificationSoundUri:c.notificationSound;
        if(!existing.isEmpty())i.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,Uri.parse(existing));
        else i.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,android.provider.Settings.System.DEFAULT_NOTIFICATION_URI);
        try{startActivityForResult(i,RINGTONE_CONTACT);}catch(Exception e){showError("Selettore suoni non disponibile.");}
    }
    private boolean wallpaperDarkMode;
    private int themeActiveTab;
    private void wallpaperPicker(){
        wallpaperDarkMode=night;boolean dark=wallpaperDarkMode;themeActiveTab=0;
        Dialog dialog=fullScreenDialog();
        LinearLayout root=column();root.setBackgroundColor(bg);
        LinearLayout header=row();header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(4),dp(8),dp(16),dp(8));header.setBackgroundColor(headerColor);
        Glyph back=new Glyph(this,"back",Color.WHITE);back.setPadding(dp(12),dp(12),dp(12),dp(12));back.setOnClickListener(v->dialog.dismiss());layout(header,back,48,48);
        TextView titleV=label("Tema della chat",18,Color.WHITE,true);titleV.setPadding(dp(8),0,0,0);header.addView(titleV,new LinearLayout.LayoutParams(0,-2,1));
        layout(root,header,-1,-2);
        FrameLayout preview=new FrameLayout(this);preview.setMinimumHeight(dp(160));
        LinearLayout tabBar=row();tabBar.setBackgroundColor(surface);tabBar.setGravity(Gravity.CENTER);
        TextView tabBubble=label("Bolla della chat",14,ink,true);tabBubble.setGravity(Gravity.CENTER);tabBubble.setPadding(dp(16),dp(12),dp(16),dp(12));
        TextView tabBg=label("Sfondo",14,muted,true);tabBg.setGravity(Gravity.CENTER);tabBg.setPadding(dp(16),dp(12),dp(16),dp(12));
        LinearLayout tabBubbleWrap=column();tabBubbleWrap.setGravity(Gravity.CENTER_HORIZONTAL);tabBubbleWrap.addView(tabBubble);View ind1=new View(this);ind1.setBackgroundColor(accent);tabBubbleWrap.addView(ind1,new LinearLayout.LayoutParams(-1,dp(3)));
        LinearLayout tabBgWrap=column();tabBgWrap.setGravity(Gravity.CENTER_HORIZONTAL);tabBgWrap.addView(tabBg);View ind2=new View(this);ind2.setBackgroundColor(Color.TRANSPARENT);tabBgWrap.addView(ind2,new LinearLayout.LayoutParams(-1,dp(3)));
        tabBar.addView(tabBubbleWrap,new LinearLayout.LayoutParams(0,-2,1));tabBar.addView(tabBgWrap,new LinearLayout.LayoutParams(0,-2,1));
        layout(root,preview,-1,dp(180));layout(root,tabBar,-1,-2);
        FrameLayout content=new FrameLayout(this);
        Runnable[] refreshPreview={null};
        refreshPreview[0]=()->{
            preview.removeAllViews();preview.setBackground(null);
            int bc2=dark?runtime.bubbleDark:runtime.bubbleLight;int defB=hex(dark?"#1F4D4B":"#C9F0E7");int bCol=bc2!=-1?bc2:defB;
            int wc=dark?runtime.wallpaperDark:runtime.wallpaperLight;int ws=dark?runtime.wallpaperStyleDark:runtime.wallpaperStyleLight;
            String wi=dark?runtime.wallpaperImageDark:runtime.wallpaperImageLight;
            if(wi!=null&&!wi.isEmpty()){try{Bitmap bmp=BitmapFactory.decodeFile(wi);if(bmp!=null){android.widget.ImageView iv=new android.widget.ImageView(this);iv.setImageBitmap(bmp);iv.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);preview.addView(iv,new FrameLayout.LayoutParams(-1,-1));}}catch(Exception ignored){}}
            else{preview.setBackground(new VeyloWallpaper(wc!=-1?wc:chatBg,dark,getResources().getDisplayMetrics().density,wc!=-1?ws:VeyloWallpaper.STYLE_MESH));}
            LinearLayout cp=column();cp.setPadding(dp(16),dp(16),dp(16),dp(16));
            LinearLayout ir=row();ir.setGravity(Gravity.LEFT);TextView im=label("Ciao, come stai? \uD83D\uDE0A",14,ink,false);im.setBackground(shape(surface,16));im.setPadding(dp(12),dp(8),dp(12),dp(8));layout(ir,im,-2,-2);layout(cp,ir,-1,-2);gap(cp,6);
            LinearLayout or2=row();or2.setGravity(Gravity.RIGHT);TextView om=label("Tutto bene, grazie!",14,isLightColor(bCol)?0xFF15243C:Color.WHITE,false);om.setBackground(shape(bCol,16));om.setPadding(dp(12),dp(8),dp(12),dp(8));layout(or2,om,-2,-2);layout(cp,or2,-1,-2);gap(cp,6);
            LinearLayout ir2=row();ir2.setGravity(Gravity.LEFT);TextView im2=label("Ci vediamo stasera?",14,ink,false);im2.setBackground(shape(surface,16));im2.setPadding(dp(12),dp(8),dp(12),dp(8));layout(ir2,im2,-2,-2);layout(cp,ir2,-1,-2);
            preview.addView(cp,new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER_VERTICAL));
        };
        Runnable[] refreshTab={null};
        refreshTab[0]=()->{
            content.removeAllViews();
            if(themeActiveTab==0){content.addView(buildBubbleTab(dark,refreshPreview[0],refreshTab[0]));tabBubble.setTextColor(ink);tabBg.setTextColor(muted);ind1.setBackgroundColor(accent);ind2.setBackgroundColor(Color.TRANSPARENT);}
            else{content.addView(buildBackgroundTab(dark,refreshPreview[0],refreshTab[0]));tabBubble.setTextColor(muted);tabBg.setTextColor(ink);ind1.setBackgroundColor(Color.TRANSPARENT);ind2.setBackgroundColor(accent);}
        };
        tabBubbleWrap.setOnClickListener(v->{themeActiveTab=0;refreshTab[0].run();});
        tabBgWrap.setOnClickListener(v->{themeActiveTab=1;refreshTab[0].run();});
        refreshPreview[0].run();refreshTab[0].run();
        ScrollView scroll=new ScrollView(this);scroll.addView(content,new FrameLayout.LayoutParams(-1,-2));
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        dialog.setContentView(root);showFullScreenDialog(dialog);
    }
    private LinearLayout buildBubbleTab(boolean dark,Runnable refreshPreview,Runnable refreshTab){
        LinearLayout panel=column();panel.setPadding(dp(16),dp(16),dp(16),dp(16));
        int currentBubble=dark?runtime.bubbleDark:runtime.bubbleLight;
        int defaultBubble=hex(dark?"#1F4D4B":"#C9F0E7");
        int[][] bubbleColors={
            {hex("#007D81"),hex("#C9F0E7"),hex("#2962FF"),hex("#BBDEFB")},
            {hex("#5C6BC0"),hex("#D1C4E9"),hex("#00695C"),hex("#CFD8DC")},
            {hex("#AB47BC"),hex("#E1BEE7"),hex("#424242"),hex("#BDBDBD")},
            {hex("#EF5350"),hex("#FFCDD2"),hex("#2E7D32"),hex("#C8E6C9")},
            {hex("#00897B"),hex("#E0F2F1"),hex("#880E4F"),hex("#F8BBD0")},
            {hex("#795548"),hex("#D7CCC8"),hex("#AFB42B"),hex("#F0F4C3")},
            {hex("#9CCC65"),hex("#DCEDC8"),hex("#E91E63"),hex("#FCE4EC")},
            {hex("#F44336"),hex("#FFEBEE"),hex("#FF5722"),hex("#FBE9E7")}
        };
        LinearLayout grid=new LinearLayout(this);grid.setOrientation(LinearLayout.VERTICAL);
        for(int[] rowColors:bubbleColors){
            LinearLayout r=row();
            for(int color:rowColors){
                View cell=new View(this);
                GradientDrawable gd=new GradientDrawable();gd.setColor(color);gd.setCornerRadius(dp(50));
                if(color==currentBubble||(currentBubble==-1&&color==defaultBubble)){gd.setStroke(dp(3),ink);GradientDrawable outer=new GradientDrawable();outer.setColor(Color.TRANSPARENT);outer.setCornerRadius(dp(50));outer.setStroke(dp(2),bg);cell.setBackground(new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{gd,outer}));}
                else cell.setBackground(gd);
                cell.setOnClickListener(v->{try{runtime.setBubbleColor(dark,color);render();refreshPreview.run();refreshTab.run();}catch(Exception e){showError("Non salvato.");}});
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(52),dp(52));lp.setMargins(dp(6),dp(6),dp(6),dp(6));r.addView(cell,lp);
            }
            r.setGravity(Gravity.CENTER);layout(grid,r,-1,-2);
        }
        layout(panel,grid,-1,-2);gap(panel,16);
        layout(panel,action("Ripristina predefinito",false,()->{try{runtime.resetBubbleColor(dark);render();refreshPreview.run();refreshTab.run();}catch(Exception e){showError("Non salvato.");}}),-1,-2);
        return panel;
    }
    private LinearLayout buildBackgroundTab(boolean dark,Runnable refreshPreview,Runnable refreshTab){
        LinearLayout panel=column();panel.setPadding(dp(16),dp(16),dp(16),dp(16));
        int current=dark?runtime.wallpaperDark:runtime.wallpaperLight;
        int currentStyle=dark?runtime.wallpaperStyleDark:runtime.wallpaperStyleLight;
        String currentImage=dark?runtime.wallpaperImageDark:runtime.wallpaperImageLight;
        int[] colors={hex("#142832"),hex("#1B2838"),hex("#1A2E1A"),hex("#2C1A2E"),hex("#1A1A2E"),hex("#2E2A1A"),hex("#0D1B2A"),hex("#1B1B1B"),hex("#DFEDEE"),hex("#E8E0D0"),hex("#D0E8D6"),hex("#E0D0E8"),hex("#D0D8E8"),hex("#E8E4D0"),hex("#F5F5DC"),hex("#FFFFFF")};
        layout(panel,label("Colore",14,accent,true),-1,-2);gap(panel,8);
        LinearLayout grid=new LinearLayout(this);grid.setOrientation(LinearLayout.VERTICAL);
        for(int row=0;row<colors.length;row+=4){
            LinearLayout r=row();r.setGravity(Gravity.CENTER);
            for(int col=0;col<4&&row+col<colors.length;col++){
                final int color=colors[row+col];
                FrameLayout cell=new FrameLayout(this);cell.setBackground(shape(color,12));
                if(color==current&&currentImage.isEmpty()){TextView check=centered("✓",16,isLightColor(color)?Color.BLACK:Color.WHITE,true);check.setGravity(Gravity.CENTER);cell.addView(check,new FrameLayout.LayoutParams(-1,-1));}
                cell.setOnClickListener(v->{try{runtime.setWallpaperImage(dark,"");runtime.setWallpaper(dark,color,currentStyle);render();refreshPreview.run();refreshTab.run();}catch(Exception e){showError("Non salvato.");}});
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(52),1);lp.setMargins(dp(3),dp(3),dp(3),dp(3));r.addView(cell,lp);
            }
            layout(grid,r,-1,-2);
        }
        layout(panel,grid,-1,-2);gap(panel,12);
        layout(panel,label("Stile",14,accent,true),-1,-2);gap(panel,6);
        String[] styleNames={"Reticolo","Tinta unita","Puntini","Onde","Gradiente"};
        int[] styles={VeyloWallpaper.STYLE_MESH,VeyloWallpaper.STYLE_SOLID,VeyloWallpaper.STYLE_DOTS,VeyloWallpaper.STYLE_WAVES,VeyloWallpaper.STYLE_GRADIENT};
        LinearLayout styleRow=row();
        for(int i=0;i<styles.length;i++){
            final int s=styles[i];
            TextView btn=label(styleNames[i],12,s==currentStyle&&currentImage.isEmpty()?accentText:ink,true);btn.setGravity(Gravity.CENTER);btn.setPadding(dp(6),dp(8),dp(6),dp(8));
            btn.setBackground(shape(s==currentStyle&&currentImage.isEmpty()?accent:edge,10));
            btn.setOnClickListener(v->{try{runtime.setWallpaperImage(dark,"");int c2=dark?runtime.wallpaperDark:runtime.wallpaperLight;runtime.setWallpaper(dark,c2!=-1?c2:chatBg,s);render();refreshPreview.run();refreshTab.run();}catch(Exception e){showError("Non salvato.");}});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(2),0,dp(2),0);styleRow.addView(btn,lp);
        }
        layout(panel,styleRow,-1,-2);gap(panel,16);
        layout(panel,action("Scegli immagine dalla galleria",false,this::pickWallpaperImage),-1,42);gap(panel,8);
        if(!currentImage.isEmpty()){layout(panel,centered("Immagine personalizzata impostata",12,accent,true),-1,-2);gap(panel,8);}
        layout(panel,action("Ripristina predefinito",false,()->{try{runtime.resetWallpaper(dark);render();refreshPreview.run();refreshTab.run();}catch(Exception e){showError("Non salvato.");}}),-1,-2);
        return panel;
    }
    private boolean isLightColor(int color){double r=(Color.red(color)/255.0),g=(Color.green(color)/255.0),b=(Color.blue(color)/255.0);return 0.299*r+0.587*g+0.114*b>0.5;}
    private void pickWallpaperImage(){
        try{Intent i=new Intent(Intent.ACTION_PICK,android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI);i.setType("image/*");startActivityForResult(i,WALLPAPER_IMAGE);}catch(Exception e){showError("Galleria non disponibile.");}
    }
    private void saveWallpaperImage(Uri uri){
        try{
            java.io.File dir=runtime.wallpaperDir();
            java.io.File out=new java.io.File(dir,(wallpaperDarkMode?"dark":"light")+".jpg");
            try(java.io.InputStream in=getContentResolver().openInputStream(uri);java.io.FileOutputStream fos=new java.io.FileOutputStream(out)){
                if(in==null)throw new java.io.IOException();
                Bitmap bmp=BitmapFactory.decodeStream(in);if(bmp==null)throw new java.io.IOException("Immagine non valida");
                int maxDim=1920;if(bmp.getWidth()>maxDim||bmp.getHeight()>maxDim){float scale=Math.min((float)maxDim/bmp.getWidth(),(float)maxDim/bmp.getHeight());bmp=Bitmap.createScaledBitmap(bmp,(int)(bmp.getWidth()*scale),(int)(bmp.getHeight()*scale),true);}
                bmp.compress(Bitmap.CompressFormat.JPEG,85,fos);bmp.recycle();
            }
            runtime.setWallpaperImage(wallpaperDarkMode,out.getAbsolutePath());render();
        }catch(Exception e){showError("Immagine non salvata.");}
    }
    private void showColorPicker(boolean dark,int currentStyle){
        LinearLayout panel=column();panel.setPadding(dp(16),dp(12),dp(16),dp(12));
        layout(panel,label("Trascina per scegliere il colore",14,muted,false),-1,-2);gap(panel,10);
        android.widget.SeekBar hueBar=new android.widget.SeekBar(this);hueBar.setMax(360);hueBar.setProgress(180);
        android.widget.SeekBar satBar=new android.widget.SeekBar(this);satBar.setMax(100);satBar.setProgress(50);
        android.widget.SeekBar lightBar=new android.widget.SeekBar(this);lightBar.setMax(100);lightBar.setProgress(dark?25:75);
        View preview=new View(this);float[] hsv={180f,0.5f,dark?0.25f:0.75f};preview.setBackground(shape(Color.HSVToColor(hsv),14));
        layout(panel,preview,-1,dp(48));gap(panel,10);
        layout(panel,label("Tonalità",12,muted,false),-1,-2);layout(panel,hueBar,-1,-2);gap(panel,4);
        layout(panel,label("Saturazione",12,muted,false),-1,-2);layout(panel,satBar,-1,-2);gap(panel,4);
        layout(panel,label("Luminosità",12,muted,false),-1,-2);layout(panel,lightBar,-1,-2);
        android.widget.SeekBar.OnSeekBarChangeListener listener=new android.widget.SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(android.widget.SeekBar s,int p,boolean u){hsv[0]=hueBar.getProgress();hsv[1]=satBar.getProgress()/100f;hsv[2]=lightBar.getProgress()/100f;preview.setBackground(shape(Color.HSVToColor(hsv),14));}
            public void onStartTrackingTouch(android.widget.SeekBar s){}public void onStopTrackingTouch(android.widget.SeekBar s){}
        };
        hueBar.setOnSeekBarChangeListener(listener);satBar.setOnSeekBarChangeListener(listener);lightBar.setOnSeekBarChangeListener(listener);
        dialogBuilder().setTitle("Colore personalizzato").setView(panel).setPositiveButton("Applica",(d,w)->{
            try{int color=Color.HSVToColor(hsv);runtime.setWallpaperImage(dark,"");runtime.setWallpaper(dark,color,currentStyle);render();}catch(Exception e){showError("Non salvato.");}
        }).setNegativeButton("Annulla",null).show();
    }
    private void share(){
        if(!runtime.torReady||runtime.onion.isEmpty()){showError("Attendi la connessione Tor per generare l'invito.");return;}
        try{
            String invite=TorInvite.make(me,runtime.onion,runtime.inviteCap),link=InviteLink.make(invite);
            LinearLayout card=column();card.setPadding(dp(20),dp(8),dp(20),dp(8));ImageView qr=new ImageView(this);qr.setImageBitmap(QrCode.render(this,invite,480));qr.setScaleType(ImageView.ScaleType.FIT_CENTER);layout(card,qr,-1,200);gap(card,5);layout(card,centered(Alias.shortCode(me.code),20,accent,true),-1,-2);gap(card,8);
            layout(card,label("Chi riceve il QR o il link può chiederti di chattare. Condividilo solo con una persona fidata.",13,muted,false),-1,-2);gap(card,8);
            layout(card,action("Condividi QR come immagine",true,()->externalInvite(()->shareQr(invite))),-1,-2);gap(card,8);
            layout(card,action("Condividi link",false,()->externalInvite(()->{try{startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,link),"Condividi invito"));}catch(Exception e){showError("Condivisione non disponibile.");}})),-1,-2);gap(card,8);
            layout(card,action("Copia link",false,()->copyPrivate(link)),-1,-2);gap(card,8);
            layout(card,action("Invia via SMS",false,()->externalInvite(()->{try{startActivity(new Intent(Intent.ACTION_SENDTO,Uri.parse("smsto:")).putExtra("sms_body","Chatta con me su YapOn!\n"+link));}catch(Exception e){showError("SMS non disponibile.");}})),-1,-2);
            dialogBuilder().setTitle("Il mio invito privato").setView(card).setPositiveButton("Chiudi",null).show();
        }catch(Exception e){showError("Invito non disponibile.");}
    }
    private void externalInvite(Runnable send){dialogBuilder().setTitle("Condivisione esterna").setMessage("L'app scelta potrebbe registrare l'invito e collegarlo alla tua identità. Usalo solo con un canale fidato.").setPositiveButton("Continua",(d,w)->send.run()).setNegativeButton("Annulla",null).show();}
    private void shareQr(String invite){
        File f=null;Bitmap bitmap=null;try{
            InviteShareProvider.prune(this);f=new File(InviteShareProvider.dir(this),UUID.randomUUID()+".png");bitmap=QrCode.render(this,invite,720);
            try(FileOutputStream out=new FileOutputStream(f)){if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException();}
            Uri uri=Uri.parse("content://"+getPackageName()+".invite/"+f.getName());Intent send=new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);send.setClipData(ClipData.newRawUri("Invito privato",uri));
            startActivity(Intent.createChooser(send,"Condividi QR"));
            final File shared=f;timer.postDelayed(()->{try{revokeUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}shared.delete();},3600000L);
        }catch(Exception e){if(f!=null)f.delete();showError("Condivisione QR non riuscita.");}finally{if(bitmap!=null)bitmap.recycle();}
    }
    private void copyPrivate(String invite){android.content.ClipboardManager cb=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);ClipData clip=ClipData.newPlainText("Invito privato",invite);if(Build.VERSION.SDK_INT>=33){PersistableBundle data=new PersistableBundle();data.putBoolean("android.content.extra.IS_SENSITIVE",true);clip.getDescription().setExtras(data);}cb.setPrimaryClip(clip);showError("Invito copiato. Incollalo solo in un canale fidato.");}
    private void leaveChat(){if(media.isRecording())media.finishRecord(false);if(dynamicComposer!=null)dynamicComposer.closeEmoji(false);closeAttachmentGallery();stopAudio();if(composer!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(composer.getWindowToken(),0);displayed=null;screen=0;render();}
    @Override public void onBackPressed(){if(runtime!=null&&runtime.backupBusy)return;if(media!=null&&media.isRecording()){media.finishRecord(false);return;}if(dynamicComposer!=null&&dynamicComposer.isEmojiOpen()){dynamicComposer.closeEmoji(false);return;}if(setup!=null){setupBack();return;}if(!selectedIds.isEmpty()){clearSelection();return;}if(picker!=null){finishPicker();return;}if(screen==INTRODUCTIONS){backIntroductions();return;}if(screen==OUTBOX){backOutbox();return;}if(isSettingsPage(screen)){settingsBack();return;}if(screen==ADD){screen=previousScreen==screen?CHATS:previousScreen;render();return;}if(displayed!=null){leaveChat();return;}if(screen!=CHATS){contactFilter="";screen=CHATS;render();return;}super.onBackPressed();}

    @Override protected void onSaveInstanceState(Bundle b){saveSetupDraftQuietly();super.onSaveInstanceState(b);if(media!=null)media.save(b);if(qrCapture!=null)b.putString("qrCapture",qrCapture.getName());if(displayed!=null)b.putString("displayedContact",displayed.code);b.putInt("screen",screen);b.putInt("previousScreen",previousScreen);b.putInt("settingsReturn",settingsReturn);b.putInt("introReturn",introReturn);}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==BACKUP_CREATE||request==BACKUP_OPEN){if(result==RESULT_OK&&data!=null&&data.getData()!=null){if(!LocalBackup.isLocalDocument(this,data.getData())){showError("Scegli una cartella locale del dispositivo (Memoria interna o Download).");return;}if(setup!=null&&!setupChosen&&request==BACKUP_OPEN){wizardRestoring=true;wizardRestoreError=null;if(!runtime.startBackup(data.getData(),true)){wizardRestoreError="File non valido o non leggibile. Verifica che il file sia un backup YapOn della stessa installazione.";}render();return;}screen=BACKUP;render();runtime.startBackup(data.getData(),request==BACKUP_OPEN);updateBackupUi();}return;}if(runtime.backupBusy)return;if(request==AV_IMPORT){if(result==RESULT_OK&&data!=null&&data.getData()!=null&&"content".equals(data.getData().getScheme()))runtime.protection.importPack(this,data.getData(),msg->{if(!isFinishing()&&!isDestroyed()){showError(msg);if(screen==PROTECTION)render();}});return;}if(request==QR_CAMERA){File f=qrCapture;qrCapture=null;if(f==null)return;revokeUriPermission(Uri.parse("content://"+getPackageName()+".capture/"+f.getName()),Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);if(result==RESULT_OK)decodeQr(()->new FileInputStream(f),f::delete);else f.delete();return;}if(request==QR_IMAGE){if(result==RESULT_OK&&data!=null&&data.getData()!=null&&"content".equals(data.getData().getScheme())){Uri u=data.getData();decodeQr(()->getContentResolver().openInputStream(u),null);}return;}if(request==RINGTONE_APP||request==RINGTONE_CONTACT){if(result==RESULT_OK&&data!=null){Uri uri=data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);String s=uri!=null?uri.toString():"";try{if(request==RINGTONE_APP)runtime.setNotificationSound(s);else if(ringtoneContact!=null)runtime.setContactNotificationSound(ringtoneContact,s.isEmpty()?"default":s);}catch(Exception e){showError("Non salvato.");}ringtoneContact=null;if(screen==NOTIFICATIONS)render();}return;}if(request==WALLPAPER_IMAGE){if(result==RESULT_OK&&data!=null&&data.getData()!=null){saveWallpaperImage(data.getData());}return;}if(media!=null)media.result(request,result,data);}
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] result){super.onRequestPermissionsResult(code,p,result);if(code==QR_CAMERA){if(result.length>0&&result[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)launchQrCamera();return;}if(code>=SETUP_NOTIFICATIONS&&code<=SETUP_LOCATION){setupPermissionPending=false;if(setup!=null&&!isFinishing()&&!isDestroyed())render();return;}if(code==NOTIFICATION_PERMISSION){return;}if(code==GALLERY_PERMISSION){galleryPermissionPending=false;if(attachmentGallery!=null&&running)attachmentGallery.resumeGallery();return;}if(code==CALL_PERMS){boolean ok=true;for(int r:result)if(r!=android.content.pm.PackageManager.PERMISSION_GRANTED){ok=false;break;}if(ok)doStartCall(pendingCallVideo);return;}if(media!=null)media.permission(code);}
    private static String sizeText(long n){return n>=1048576?String.format(Locale.ITALIAN,"%.1f MB",n/1048576d):n>=1024?String.format(Locale.ITALIAN,"%.0f KB",n/1024d):n+" B";}
    private void chooseAvatar(String code,String purpose){
        if(!"OWN_AVATAR".equals(purpose))return;
        dialogBuilder().setTitle("Foto profilo").setItems(new String[]{"Scatta una foto","Scegli dalla galleria"},(d,w)->media.pick(code,purpose,w==0)).show();
    }
    private void closeAttachmentGallery(){if(attachmentGallery!=null){AttachmentGallery old=attachmentGallery;attachmentGallery=null;old.dismiss();scheduleVisibleScan();}}
    private void requestGalleryAccess(){
        if(attachmentGallery==null||galleryPermissionPending)return;
        galleryPermissionPending=true;attachmentGallery.suspendGallery();
        try{requestPermissions(GalleryAccess.permissions(),GALLERY_PERMISSION);}
        catch(Exception e){galleryPermissionPending=false;if(attachmentGallery!=null)attachmentGallery.resumeGallery();showError("Accesso foto non disponibile.");}
    }
    private void attachmentSheet(){
        if(displayed==null||!running||media.isRecording())return;if(dynamicComposer!=null)dynamicComposer.closeEmoji(false);final String code=displayed.code;
        if(composer!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(composer.getWindowToken(),0);
        closeAttachmentGallery();
        AttachmentGallery sheet=new AttachmentGallery(this,new AttachmentGallery.Actions(){
            public void requestGallery(){requestGalleryAccess();}
            public void browse(){if(attachmentTarget(code))media.pick(code,"PHOTO",false);}
            public void camera(){if(attachmentTarget(code))media.pick(code,"PHOTO",true);}
            public void file(){if(attachmentTarget(code))media.pick(code,"FILE",false);}
            public void position(){if(attachmentTarget(code))privacyShare("posizione GPS",()->{if(attachmentTarget(code))media.position(code);});}
            public void contact(){if(attachmentTarget(code))introAttachment(displayed);}
            public void sendPhotos(List<Uri> uris){
                if(!attachmentTarget(code)||GalleryAccess.access(MainActivity.this)==GalleryAccess.NONE)return;
                // Import only the immutable, explicitly confirmed selection into the existing encrypted queue.
                if(uris.size()>GalleryAccess.MAX_SELECTION)return;
                for(Uri uri:uris)if(GalleryAccess.isLocalImage(uri))media.importUri(code,"PHOTO","foto.jpg","image/jpeg",uri);
            }
        },night,screenPrivate,surface,ink,muted,edge,accent,primaryFill(),mint);
        attachmentGallery=sheet;sheet.setOnDismissListener(d->{if(attachmentGallery==sheet){attachmentGallery=null;scheduleVisibleScan();}});sheet.open();
    }
    boolean composerResumed(){return resumed;}
    boolean canRecord(String code){return resumed&&attachmentTarget(code);}
    void recordingUiChanged(String code,boolean recording,long at){
        if(dynamicComposer!=null&&composerContact.equals(code)&&displayed!=null&&displayed.code.equals(code))dynamicComposer.recording(recording,at);
    }
    private boolean attachmentTarget(String code){return running&&screen==CHATS&&displayed!=null&&displayed.code.equals(code)&&store.find(code)==displayed;}

    private BlobStore.Meta contactMeta(ChatStore.Contact c){try{return !c.avatar.isEmpty()?new BlobStore.Meta(c.avatar,c.avatarSize,c.avatarHash):null;}catch(Exception e){return null;}}
    private View contactAvatar(ChatStore.Contact c,int size){if(c.isGroup()){Glyph g=new Glyph(this,"contacts",accent);g.setBackground(shape(mint,60));return g;}return photoAvatar(c.name,size,contactMeta(c));}
    private View photoAvatar(String name,int size,BlobStore.Meta m){
        if(m==null)return avatar(name,size);FrameLayout frame=new FrameLayout(this);frame.setBackground(shape(secondary,60));frame.setClipToOutline(true);frame.addView(avatar(name,size),new FrameLayout.LayoutParams(-1,-1));ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);frame.addView(image,new FrameLayout.LayoutParams(-1,-1));loadThumb(m,FileWire.AVATAR_LIMIT,256,image);return frame;
    }
    private void loadThumb(BlobStore.Meta m,int limit,int max,ImageView view){
        String cacheKey=m.blob+":"+max;Bitmap old=thumbs.get(cacheKey);if(old!=null){view.setImageBitmap(old);return;}
        if(m.size>limit||isDestroyed())return;if(loadingThumbs.containsKey(cacheKey)){List<java.lang.ref.WeakReference<ImageView>> queue=loadingThumbs.get(cacheKey);if(queue.size()<16)queue.add(new java.lang.ref.WeakReference<>(view));return;}if(loadingThumbs.size()>=24)return;List<java.lang.ref.WeakReference<ImageView>> queue=new ArrayList<>();queue.add(new java.lang.ref.WeakReference<>(view));loadingThumbs.put(cacheKey,queue);media.io.execute(()->{try{byte[] data=blobs.small(m,limit);BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(data,0,data.length,o);if(o.outWidth<=0||o.outHeight<=0||(long)o.outWidth*o.outHeight>40_000_000L)return;int n=1;while(Math.max(o.outWidth,o.outHeight)/n>max*2)n*=2;o.inJustDecodeBounds=false;o.inSampleSize=n;Bitmap b=BitmapFactory.decodeByteArray(data,0,data.length,o);if(b!=null)runOnUiThread(()->{thumbs.put(cacheKey,b);for(java.lang.ref.WeakReference<ImageView> ref:queue){ImageView v=ref.get();if(v!=null)v.setImageBitmap(b);}});}catch(Exception|OutOfMemoryError ignored){}finally{runOnUiThread(()->loadingThumbs.remove(cacheKey));}});
    }
    private void refreshAvatarUi(){if(displayed==null){render();return;}if(chatTitle!=null){View head=(View)chatTitle.getParent().getParent();if(head instanceof LinearLayout){LinearLayout h=(LinearLayout)head;View old=h.getChildAt(1);if(old!=null){h.removeViewAt(1);View av=contactAvatar(displayed,15);av.setOnClickListener(v->contactDetails(displayed));h.addView(av,1,new LinearLayout.LayoutParams(dp(44),dp(44)));}}}}
    private void renderVideoAttachment(LinearLayout card,ChatStore.Message m,int width){
        FrameLayout frame=new FrameLayout(this);frame.setBackground(shape(0xff20252a,12));frame.setClipToOutline(true);
        ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);frame.addView(image,new FrameLayout.LayoutParams(-1,-1));
        Glyph play=new Glyph(this,"play",Color.WHITE);play.setBackground(shape(0x99000000,30));FrameLayout.LayoutParams center=new FrameLayout.LayoutParams(dp(54),dp(54),Gravity.CENTER);frame.addView(play,center);
        TextView duration=label("Video",12,Color.WHITE,true);duration.setPadding(dp(6),dp(3),dp(6),dp(3));duration.setBackground(shape(0x99000000,6));FrameLayout.LayoutParams bottom=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.RIGHT);bottom.setMargins(dp(6),dp(6),dp(6),dp(6));frame.addView(duration,bottom);
        layout(card,frame,width,Math.min(220,width*9/16));gap(card,4);layout(card,label(sizeText(m.size),11,muted,false),-2,-2);
        String key=m.blob+":video";Bitmap cached=thumbs.get(key);if(cached!=null)image.setImageBitmap(cached);
        if(loadingThumbs.size()<24&&!loadingThumbs.containsKey(key)){
            List<java.lang.ref.WeakReference<ImageView>> queue=new ArrayList<>();queue.add(new java.lang.ref.WeakReference<>(image));loadingThumbs.put(key,queue);
            media.io.execute(()->{Uri uri=null;android.media.MediaMetadataRetriever retriever=new android.media.MediaMetadataRetriever();try{
                uri=OpenAttachmentProvider.issue(this,blobs,m.meta(),m.name,m.mime);
                try(ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(uri,"r")){
                    if(fd==null)return;retriever.setDataSource(fd.getFileDescriptor());
                    String value=retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
                    long millis=value==null?0:Long.parseLong(value);
                    Bitmap bitmap=cached==null?(Build.VERSION.SDK_INT>=27?retriever.getScaledFrameAtTime(0,android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC,480,270):null):cached;
                    runOnUiThread(()->{if(isDestroyed())return;if(bitmap!=null){thumbs.put(key,bitmap);for(java.lang.ref.WeakReference<ImageView> ref:queue){ImageView target=ref.get();if(target!=null)target.setImageBitmap(bitmap);}}duration.setText(audioClock((int)Math.min(Integer.MAX_VALUE,millis)));});
                }
            }catch(Exception|OutOfMemoryError ignored){}finally{try{retriever.release();}catch(Exception ignored){}if(uri!=null)OpenAttachmentProvider.revoke(uri);runOnUiThread(()->loadingThumbs.remove(key));}});
        }else if(loadingThumbs.containsKey(key)){List<java.lang.ref.WeakReference<ImageView>> queue=loadingThumbs.get(key);if(queue.size()<16)queue.add(new java.lang.ref.WeakReference<>(image));}
        if(m.out&&!m.delivered&&!m.declined)renderTransferProgress(card,m,width);
        card.setOnClickListener(v->{if(displayed!=null&&runtime.exists(displayed,m)&&m.revocation==DeleteWire.NONE){stopAudio();MediaViewerActivity.show(this,displayed,m,displayed.name);}});
    }
    private void renderAttachment(LinearLayout card,ChatStore.Message m){
        if(LocationPacket.MIME.equals(m.mime)){renderLocationAttachment(card,m);return;}
        int width=(int)Math.min(360,Math.max(135,(getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density-50)*.70f));
        if(AttachmentMime.resolve(m.name,m.mime).startsWith("video/")){renderVideoAttachment(card,m,width);return;}
        if(m.kind.equals("PHOTO")){ImageView iv=new ImageView(this);iv.setScaleType(ImageView.ScaleType.FIT_CENTER);iv.setAdjustViewBounds(true);iv.setMaxWidth(dp(width));iv.setMaxHeight(dp(420));iv.setMinimumHeight(dp(90));iv.setMinimumWidth(dp(Math.min(150,width)));iv.setBackground(shape(secondary,12));iv.setClipToOutline(true);layout(card,iv,-2,-2);try{loadThumb(m.meta(),FileWire.PHOTO_LIMIT,480,iv);}catch(Exception ignored){}gap(card,6);}
        LinearLayout info=row();Glyph g=new Glyph(this,m.kind.equals("AUDIO")?"play":m.kind.equals("PHOTO")?"image":"file",accent);g.setBackground(shape(m.kind.equals("AUDIO")?mint:secondary,m.kind.equals("AUDIO")?22:14));layout(info,g,42,42);horizontalGap(info,9);LinearLayout details=column();TextView name=label(m.kind.equals("PHOTO")?"Foto":m.kind.equals("AUDIO")?"Audio · "+m.name:m.name,15,ink,true);name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.END);layout(details,name,-1,-2);
        String mediaNote=sizeText(m.size)+(m.out&&m.declined?" · Non consegnato":"");
        if(m.kind.equals("AUDIO")){
            name.setText(m.name.equals("messaggio-vocale.m4a")?"Messaggio vocale":m.name);name.setSingleLine(true);name.setTextSize(13);
            WaveformSeekBar progress=new WaveformSeekBar(this,accent,night?0xff4B666D:0xffACBEC2);
            AudioWaveform.Result analyzed=audioAnalysis.get(m.blob);if(analyzed!=null)progress.waveform(analyzed.peaks);
            layout(details,progress,-1,36);
            LinearLayout bottom=row();TextView audioLabel=label(mediaNote,11,muted,false);bottom.addView(audioLabel,new LinearLayout.LayoutParams(0,-2,1));
            TextView speed=centered(speedText(media.playbackSpeed()),12,accent,true);speed.setBackground(shape(secondary,12));speed.setContentDescription("Velocità riproduzione");layout(bottom,speed,40,26);
            speed.setOnClickListener(v->{float current=media.playbackSpeed();media.speed(current==1f?1.5f:current==1.5f?2f:1f);updateAudioUi();});layout(details,bottom,-1,-2);
            progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onStartTrackingTouch(SeekBar bar){seeking.add(m.id);}
                public void onProgressChanged(SeekBar bar,int value,boolean user){if(user&&playingMessage.equals(m.id)&&media.playbackReady()){int duration=media.playbackDuration();audioLabel.setText(audioClock((int)((long)duration*value/1000))+" / "+audioClock(duration));}}
                public void onStopTrackingTouch(SeekBar bar){seeking.remove(m.id);if(playingMessage.equals(m.id)&&media.playbackReady())media.seekFraction(bar.getProgress());}
            });
            audioMessages.put(m.id,m);playButtons.put(m.id,g);playBars.put(m.id,progress);playLabels.put(m.id,audioLabel);playDefaultLabels.put(m.id,mediaNote);speedButtons.put(m.id,speed);
            g.setBackground(shape(primaryFill(),24));g.setInk(Color.WHITE);g.setContentDescription("Riproduci audio");g.setOnClickListener(v->toggleAudio(m));
        }
        else layout(details,label(mediaNote,12,muted,false),-1,-2);info.addView(details,new LinearLayout.LayoutParams(0,-2,1));if(!m.kind.equals("PHOTO"))layout(card,info,width,-2);
        if(m.out&&!m.delivered&&!m.declined)renderTransferProgress(card,m,width);
        card.setOnClickListener(v->{try{if(m.kind.equals("AUDIO"))toggleAudio(m);else if(m.mime!=null&&(m.mime.startsWith("image/")||m.mime.startsWith("video/"))){MediaViewerActivity.show(this,displayed,m,displayed.name);}else openFile(displayed,m);}catch(Exception e){showError("Allegato non disponibile.");}});
    }
    private void openFile(ChatStore.Contact c,ChatStore.Message m){
        if(!runtime.exists(c,m)||m.revocation!=DeleteWire.NONE)return;
        Runnable open=()->{if(runtime.exists(c,m)&&m.revocation==DeleteWire.NONE)try{media.open(m.meta(),m.name,m.mime);}catch(Exception e){showError("Allegato non disponibile.");}};
        if(AttachmentMime.APK.equals(AttachmentMime.resolve(m.name,m.mime)))dialogBuilder().setTitle("Apri applicazione Android?").setMessage(m.name+"\nApri e installa APK soltanto da fonti fidate. L’installazione richiede la tua conferma in Android.").setPositiveButton("Apri con…",(d,w)->open.run()).setNegativeButton("Annulla",null).show();else open.run();
    }
    private void renderTransferProgress(LinearLayout card,ChatStore.Message m,int width){
        TextView progress=label("",11,muted,false);layout(card,progress,width,-2);
        ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);bar.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(edge));
        layout(card,bar,width,7);progressViews.put(m.id,progress);transferBars.put(m.id,bar);
        updateTransferProgress(m);
    }
    private void updateTransferProgress(ChatStore.Message m){
        TextView v=progressViews.get(m.id);if(v==null||displayed==null)return;
        if(!ChatRuntime.pendingSend(m)){v.setVisibility(View.GONE);ProgressBar old=transferBars.get(m.id);if(old!=null)old.setVisibility(View.GONE);return;}
        DeliveryUi.State state=runtime.transferState(displayed,m);
        String value=DeliveryUi.message(state,displayed.name,displayed.isGroup(),runtime.retrySeconds(displayed));
        long done=Math.max(0,Math.min(m.size,transferProgress.getOrDefault(m.id,0L)));
        boolean showBar=m.attachment()&&DeliveryUi.showProgress(state)&&done>0;
        if(showBar&&done>0)value+="\n"+sizeText(done)+" / "+sizeText(m.size)+" · "+(done*100/Math.max(1,m.size))+"%";
        if(!value.contentEquals(v.getText()))v.setText(value);
        ProgressBar bar=transferBars.get(m.id);if(bar!=null){int progress=(int)(done*1000/Math.max(1,m.size));bar.setVisibility(showBar?View.VISIBLE:View.GONE);if(bar.getProgress()!=progress)bar.setProgress(progress);}
    }
    private void refreshTransferStatus(){
        if(displayed==null||progressViews.isEmpty())return;
        for(ChatStore.Message m:displayed.messages)if(progressViews.containsKey(m.id))updateTransferProgress(m);
    }
    private void toggleAudio(ChatStore.Message m){try{
        if(playingMessage.equals(m.id)&&media.playbackActive()){media.togglePause();updateAudioUi();return;}
        media.play(m.meta());playingMessage=m.id;requestWaveform(m);timer.removeCallbacks(audioTick);audioTick.run();
    }catch(Exception e){showError("Audio non disponibile.");}}
    private void stopAudio(){if(media!=null)media.stopPlayer();playingMessage="";timer.removeCallbacks(audioTick);updateAudioUi();}
    private String audioClock(int ms){int sec=Math.max(0,ms/1000);return String.format(Locale.ITALIAN,"%d:%02d",sec/60,sec%60);}
    private String speedText(float v){return v==2f?"2×":v==1.5f?"1,5×":"1×";}
    private void updateAudioUi(){
        if(media==null)return;if(!playingMessage.isEmpty()&&!media.playbackActive())playingMessage="";
        for(String id:playButtons.keySet()){
            boolean active=id.equals(playingMessage),ready=active&&media.playbackReady(),playing=active&&media.playbackPlaying();
            Glyph button=playButtons.get(id);button.setKind(playing?"pause":"play");button.setContentDescription(playing?"Pausa audio":"Riproduci audio");
            ChatStore.Message m=audioMessages.get(id);AudioWaveform.Result result=m==null?null:audioAnalysis.get(m.blob);
            int duration=ready?media.playbackDuration():result==null?0:result.duration,position=ready?media.playbackPosition():0;
            WaveformSeekBar bar=playBars.get(id);bar.setEnabled(ready);if(!seeking.contains(id))bar.setProgress(duration>0?(int)Math.min(1000,position*1000L/duration):0);
            if(!seeking.contains(id))playLabels.get(id).setText(active?(ready?audioClock(position)+" / "+audioClock(duration):"Apertura audio…"):duration>0?audioClock(duration):playDefaultLabels.get(id));
            speedButtons.get(id).setText(speedText(media.playbackSpeed()));
        }
    }
    private void renderLocationAttachment(LinearLayout card,ChatStore.Message m){
        int width=(int)Math.min(360,Math.max(145,(getResources().getDisplayMetrics().widthPixels/getResources().getDisplayMetrics().density-50)*.72f));
        FrameLayout frame=new FrameLayout(this);frame.setBackground(shape(secondary,12));frame.setClipToOutline(true);
        ImageView mapImage=new ImageView(this);mapImage.setScaleType(ImageView.ScaleType.CENTER_CROP);mapImage.setMinimumHeight(dp(160));
        frame.addView(mapImage,new FrameLayout.LayoutParams(-1,dp(160)));
        layout(card,frame,width,-2);
        LinearLayout addrRow=column();addrRow.setPadding(dp(4),dp(6),dp(4),dp(2));
        TextView addrLabel=label("Caricamento…",13,ink,true);addrLabel.setMaxLines(2);addrLabel.setEllipsize(TextUtils.TruncateAt.END);
        layout(addrRow,addrLabel,-1,-2);
        layout(card,addrRow,width,-2);
        if(m.out&&!m.delivered&&!m.declined)renderTransferProgress(card,m,width);
        java.lang.ref.WeakReference<FrameLayout> frameRef=new java.lang.ref.WeakReference<>(frame);
        java.lang.ref.WeakReference<TextView> addrRef=new java.lang.ref.WeakReference<>(addrLabel);
        frame.post(()->{if(isDestroyed()||!frame.isAttachedToWindow())return;media.io.execute(()->{try{
            FrameLayout f=frameRef.get();if(f==null||!f.isAttachedToWindow())return;
            LocationPacket original=LocationPacket.decode(blobs.small(m.meta(),LocationPacket.MAX));
            byte[] imgData=original.image;String addr=original.address;String cred=original.credit;
            if(imgData.length==0){byte[] osm=OsmHelper.fetchMapImage(original.lat,original.lon);if(osm.length>0){imgData=osm;cred=OsmHelper.CREDIT;}}
            if(imgData.length==0){LocationPacket fallback=BuiltinAtlas.position(this,original.lat,original.lon);imgData=fallback.image;if(addr.isEmpty())addr=fallback.address;cred=fallback.credit;}
            if(addr.isEmpty()){String osmAddr=OsmHelper.reverseGeocode(original.lat,original.lon);if(!osmAddr.isEmpty())addr=osmAddr;}
            LocationPacket p=new LocationPacket(original.lat,original.lon,addr,cred.isEmpty()&&imgData.length>0?OsmHelper.CREDIT:cred,imgData);
            Bitmap image=imgData.length>0?android.graphics.BitmapFactory.decodeByteArray(imgData,0,imgData.length):null;
            runOnUiThread(()->{
                FrameLayout fv=frameRef.get();TextView av=addrRef.get();
                if(fv==null||isDestroyed()||!fv.isAttachedToWindow()){if(image!=null)image.recycle();return;}
                if(image!=null){ImageView mv=(ImageView)fv.getChildAt(0);mv.setImageBitmap(image);}
                if(av!=null)av.setText(p.address.isEmpty()?p.coordinates():p.address);
                Runnable openLoc=()->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(String.format(Locale.ROOT,"geo:%f,%f?q=%f,%f(%s)",p.lat,p.lon,p.lat,p.lon,Uri.encode(p.address.isEmpty()?"Posizione":p.address)))));}catch(Exception e){openMap(p.lat,p.lon);}};
                fv.setOnClickListener(x->openLoc.run());
                if(av!=null)av.setOnClickListener(x->openLoc.run());
                ChatStore.Contact current=displayed;if(current!=null&&current.messages.contains(m))bindMessageMenu(fv,current,m);
            });
        }catch(Exception|OutOfMemoryError e){runOnUiThread(()->{TextView av=addrRef.get();if(av!=null)av.setText("Posizione non disponibile");});}});});
    }
    private void openMap(double lat,double lon){openAtlasViewer(lat,lon,true);}
    private void openAtlasViewer(double lat,double lon,boolean pin){
        LinearLayout form=column();form.setPadding(dp(18),dp(6),dp(18),dp(8));
        ImageView image=new ImageView(this);image.setAdjustViewBounds(true);image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setBackground(shape(secondary,10));image.setContentDescription("Cartografia offline");layout(form,image,-1,-2);gap(form,7);
        TextView info=label("Preparazione della mappa locale…",13,muted,false);layout(form,info,-1,-2);gap(form,8);
        LinearLayout zoom=row();double[] km={pin?0:1000};int[] generation={0};Bitmap[] current={null};boolean[] closed={false};
        TextView minus=action("−",false,()->{}),plus=action("+",false,()->{});zoom.addView(minus,new LinearLayout.LayoutParams(0,dp(48),1));horizontalGap(zoom,10);zoom.addView(plus,new LinearLayout.LayoutParams(0,dp(48),1));layout(form,zoom,-1,-2);
        AlertDialog.Builder builder=dialogBuilder().setTitle(pin?"Posizione offline":"Anteprima cartografia").setView(form).setNegativeButton("Chiudi",null);
        if(pin)builder.setNeutralButton("Altra app",(d,w)->openExternalMap(lat,lon));
        AlertDialog dialog=builder.create();
        Runnable load=()->{
            int id=++generation[0];double requested=km[0];minus.setEnabled(false);plus.setEnabled(false);info.setText("Lettura della cartografia inclusa…");
            OfflineMaps.WORKER.execute(()->{
                BuiltinAtlas.Result result=null;try{result=BuiltinAtlas.render(getApplicationContext(),lat,lon,requested,pin);}catch(Exception|OutOfMemoryError ignored){}
                BuiltinAtlas.Result r=result;
                runOnUiThread(()->{
                    if(closed[0]||id!=generation[0]||isDestroyed()){if(r!=null)r.image.recycle();return;}
                    if(r==null){info.setText("Cartografia non disponibile. "+String.format(Locale.ROOT,"%.6f, %.6f",lat,lon));minus.setEnabled(false);plus.setEnabled(false);return;}
                    Bitmap old=current[0];current[0]=r.image;image.setImageBitmap(r.image);if(old!=null)old.recycle();km[0]=r.widthKm;
                    info.setText((pin?String.format(Locale.ROOT,"%.6f, %.6f\n",lat,lon):"")+(r.address.isEmpty()||!pin?"":r.address+"\n")+r.credit+"\n"+String.format(Locale.ITALIAN,"Larghezza mappa: %.1f km",r.widthKm));
                    minus.setEnabled(r.widthKm<8000);plus.setEnabled(r.widthKm>(r.detailed?1.5:35)+.01);minus.setAlpha(minus.isEnabled()?1f:.45f);plus.setAlpha(plus.isEnabled()?1f:.45f);
                });
            });
        };
        minus.setOnClickListener(v->{km[0]=Math.min(8000,Math.max(1.5,km[0])*2);load.run();});
        plus.setOnClickListener(v->{km[0]=Math.max(1.5,km[0]/2);load.run();});
        dialog.setOnDismissListener(d->{closed[0]=true;generation[0]++;image.setImageDrawable(null);if(current[0]!=null){current[0].recycle();current[0]=null;}});
        dialog.show();load.run();
    }
    private void openExternalMap(double lat,double lon){
        dialogBuilder().setTitle("Aprire una mappa esterna?").setMessage("La mappa in YapOn è offline. L’app che scegli potrebbe inviare le coordinate ai propri server. Scegli un’app configurata per l’uso offline.").setPositiveButton("Scegli app",(d,w)->{try{
            Intent intent=new Intent(Intent.ACTION_VIEW,Uri.parse("geo:"+lat+","+lon+"?q="+lat+","+lon));startActivity(Intent.createChooser(intent,"Apri posizione con"));
        }catch(Exception e){showError("Nessuna app di mappe disponibile.");}}).setNegativeButton("Annulla",null).show();
    }
    private void renderCard(LinearLayout card,CardCodec c){
        LinearLayout info=row();Glyph g=new Glyph(this,c.kind.equals("LOCATION")?"location":"contacts",accent);g.setBackground(shape(secondary,12));layout(info,g,40,40);horizontalGap(info,9);LinearLayout words=column();layout(words,label(c.title,16,ink,true),-2,-2);layout(words,label(c.detail,13,muted,false),-2,-2);layout(info,words,-2,-2);layout(card,info,-2,-2);
        card.setOnClickListener(v->{
            if(c.kind.equals("CONTACT")){
                LinearLayout panel=column();panel.setPadding(dp(16),dp(12),dp(16),dp(8));
                View av=contactAvatarForName(c.title,18);layout(panel,av,64,64);gap(panel,8);
                layout(panel,centered(c.title,20,ink,true),-1,-2);gap(panel,4);
                layout(panel,centered(c.detail,16,accent,false),-1,-2);gap(panel,16);
                layout(panel,action("Chiama",true,()->{try{startActivity(new Intent(Intent.ACTION_DIAL,Uri.parse("tel:"+c.detail)));}catch(Exception e){showError("Telefono non disponibile.");}}),-1,46);gap(panel,8);
                layout(panel,action("Salva in rubrica",false,()->{try{Intent i=new Intent(Intent.ACTION_INSERT,android.provider.ContactsContract.Contacts.CONTENT_URI);i.putExtra(android.provider.ContactsContract.Intents.Insert.NAME,c.title);i.putExtra(android.provider.ContactsContract.Intents.Insert.PHONE,c.detail);startActivity(i);}catch(Exception e){showError("Rubrica non disponibile.");}}),-1,46);gap(panel,8);
                layout(panel,action("Copia numero",false,()->{((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Numero",c.detail));showError("Numero copiato.");}),-1,46);
                dialogBuilder().setView(panel).setNegativeButton("Chiudi",null).show();
            }else{
                LinearLayout panel=column();panel.setPadding(dp(16),dp(12),dp(16),dp(8));
                layout(panel,centered("Posizione",18,ink,true),-1,-2);gap(panel,4);
                layout(panel,centered(c.detail,14,muted,false),-1,-2);gap(panel,16);
                layout(panel,action("Apri mappa offline",true,()->openMap(c.lat,c.lon)),-1,46);gap(panel,8);
                layout(panel,action("Apri in Mappe",false,()->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(String.format(Locale.ROOT,"geo:%f,%f?q=%f,%f",c.lat,c.lon,c.lat,c.lon))));}catch(Exception e){showError("App mappe non disponibile.");}}),-1,46);gap(panel,8);
                layout(panel,action("Copia coordinate",false,()->{((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Coordinate",c.detail));showError("Coordinate copiate.");}),-1,46);
                dialogBuilder().setView(panel).setNegativeButton("Chiudi",null).show();
            }
        });
    }
    private void showIdentity(ChatStore.Contact c){if(c.isGroup()){groupDetails(c);return;}
        dialogBuilder().setTitle("Verifica identità").setMessage("Confronta di persona o tramite un canale fidato la chiave pubblica completa e l’indirizzo Onion del contatto (non solo l’impronta breve).\n\n"+c.code+"\n"+(c.onion.isEmpty()?"Invito Onion necessario":c.onion+".onion")+"\n\nLa mia chiave:\n"+me.code).setPositiveButton("OK",null).show();
    }
    private void applyScreenPrivacy(){if(screenPrivate)getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);}
    private void toggleScreenPrivacy(){if(!screenPrivate){setScreenPrivacy(true);return;}dialogBuilder().setTitle("Consentire screenshot?").setMessage("Disabilitando la protezione, lo schermo può essere acquisito o registrato da altre app autorizzate.").setPositiveButton("Disattiva",(d,w)->setScreenPrivacy(false)).setNegativeButton("Annulla",null).show();}
    private void setScreenPrivacy(boolean p){try{vault.put("private_screen",new byte[]{(byte)(p?1:0)});screenPrivate=p;applyScreenPrivacy();render();}catch(Exception e){showError("Impostazione non salvata.");}}
    private void privacyShare(String what,Runnable run){dialogBuilder().setTitle("Condividere dati personali?").setMessage("Il destinatario potrà conoscere "+what+". Tor non rende anonimi i dati che decidi volontariamente di inviare.").setPositiveButton("Continua",(d,w)->run.run()).setNegativeButton("Annulla",null).show();}
}
