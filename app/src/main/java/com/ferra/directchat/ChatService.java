package com.ferra.directchat;

import android.app.Service;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import android.net.*;
import java.util.Objects;

/** Started by the user, a system reboot/update broadcast after unlock, or Android's sticky restart. No push server or exported service. */
public final class ChatService extends Service {
    static final String STOP="com.ferra.directchat.STOP_TOR",AUTO_START="com.ferra.directchat.AUTO_START";
    private ChatRuntime runtime;private ChatNotifications notices;private PowerManager.WakeLock wake;
    private String lastText="";
    private final Handler timer=new Handler(Looper.getMainLooper());
    private ConnectivityManager connectivity;private ConnectivityManager.NetworkCallback callback;
    private Network lastNetwork;private boolean networkKnown,wasAvailable;
    private final Runnable networkRefresh=this::refreshNetwork;
    private void scheduleNetwork(){timer.removeCallbacks(networkRefresh);timer.postDelayed(networkRefresh,1000);}
    private void watchNetwork(){
        if(callback!=null)return;
        try{
            connectivity=getSystemService(ConnectivityManager.class);
            ConnectivityManager.NetworkCallback watch=new ConnectivityManager.NetworkCallback(){
                @Override public void onAvailable(Network n){scheduleNetwork();}
                @Override public void onLost(Network n){scheduleNetwork();}
                @Override public void onCapabilitiesChanged(Network n,NetworkCapabilities capabilities){scheduleNetwork();}
            };
            connectivity.registerDefaultNetworkCallback(watch,timer);callback=watch;
            refreshNetwork();
        }catch(Exception ignored){callback=null;}
    }
    private void refreshNetwork(){
        if(runtime==null||connectivity==null)return;
        try{
            Network n=connectivity.getActiveNetwork();NetworkCapabilities cap=n==null?null:connectivity.getNetworkCapabilities(n);
            boolean available=cap!=null&&cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
            boolean changed=networkKnown&&wasAvailable&&available&&!Objects.equals(lastNetwork,n);
            if(!networkKnown||changed||available!=wasAvailable){networkKnown=true;lastNetwork=n;wasAvailable=available;runtime.networkChanged(available,changed);}
        }catch(Exception ignored){}
    }
    private void unwatchNetwork(){timer.removeCallbacks(networkRefresh);if(callback!=null&&connectivity!=null)try{connectivity.unregisterNetworkCallback(callback);}catch(Exception ignored){}callback=null;connectivity=null;networkKnown=false;lastNetwork=null;}
    static void ensure(Context c){try{c.startForegroundService(new Intent(c,ChatService.class));}catch(Exception ignored){}}
    static void ensureAutomatic(Context c){c.startForegroundService(new Intent(c,ChatService.class).setAction(AUTO_START));}
    static void halt(Context c){c.stopService(new Intent(c,ChatService.class));}
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public void onCreate(){super.onCreate();notices=new ChatNotifications(this);}
    @Override public int onStartCommand(Intent intent,int flags,int id){
        // Foreground promotion must precede keystore/disk operations.
        try{
            if(Build.VERSION.SDK_INT>=34)startForeground(ChatNotifications.SERVICE_ID,notices.service("Avvio connessione privata…"),ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            else startForeground(ChatNotifications.SERVICE_ID,notices.service("Avvio connessione privata…"));
            lastText="";
            runtime=ChatRuntime.get(this);
            if(intent!=null&&STOP.equals(intent.getAction())){runtime.setEnabled(false);stopSelf();return START_NOT_STICKY;}
            boolean automatic=intent!=null&&AUTO_START.equals(intent.getAction());
            // A disabled auto-start only blocks an unattended launch. It must not
            // stop an already running service which the user started manually.
            if(!BootPolicy.mayContinue(runtime.profileConfirmed,runtime.profileName,runtime.consent,runtime.autoStart,automatic,runtime.running)){stopSelf();return START_NOT_STICKY;}
            if(automatic&&!runtime.running){
                UserManager users=getSystemService(UserManager.class);
                if(!BootPolicy.mayStart(users!=null&&users.isUserUnlocked(),runtime.profileConfirmed,runtime.profileName,runtime.consent,runtime.autoStart)){stopSelf();return START_NOT_STICKY;}
            }
            if(wake==null){wake=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"YapOn:PrivateConnection");wake.setReferenceCounted(false);wake.acquire();}
            runtime.activate(this);watchNetwork();refresh();return START_STICKY;
        }catch(Exception|LinkageError e){if(runtime!=null)runtime.release(this);stopSelf();return START_NOT_STICKY;}
    }
    void refresh(){
        if(runtime==null||notices==null)return;int[] counts=runtime.queueCounts();
        String text=runtime.backupBusy?"Backup o ripristino locale in corso":(!runtime.networkAvailable?"In attesa di Internet":runtime.torReady?"Tor connesso":runtime.running?"Tor in connessione":"Tor sospeso")+(counts[0]+counts[1]>0?OutboxPolicy.suffix(counts[0],counts[1]):runtime.networkAvailable&&runtime.torReady?runtime.onionPublished?" · In ascolto":" · Pubblicazione in corso":"");
        if(!text.equals(lastText)){lastText=text;notices.updateService(text);}
    }
    @Override public void onTaskRemoved(Intent rootIntent){super.onTaskRemoved(rootIntent);/* deliberately keep foreground service alive */}
    @Override public void onDestroy(){
        unwatchNetwork();if(runtime!=null)runtime.release(this);if(wake!=null&&wake.isHeld())wake.release();wake=null;
        stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
    }
}
