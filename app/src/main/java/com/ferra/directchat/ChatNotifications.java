package com.ferra.directchat;

import android.app.*;
import android.content.*;
import java.util.UUID;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import android.net.Uri;

/** Private notification by default; optional user-enabled sender and message preview. */
final class ChatNotifications {
    static final int SERVICE_ID=100;
    static final String SERVICE_CHANNEL="veylo_connection_v1";
    private static final String MESSAGE_CHANNEL_BASE="veylo_private_v",PREVIEW_CHANNEL_BASE="veylo_preview_v";
    static String MESSAGE_CHANNEL="veylo_private_v1",PREVIEW_CHANNEL="veylo_preview_v1";
    static final String OPEN_REQUESTS="com.ferra.directchat.OPEN_REQUESTS",OPEN_CHAT="com.ferra.directchat.OPEN_CHAT",OPEN_INTROS="com.ferra.directchat.OPEN_INTROS",OPEN_OUTBOX="com.ferra.directchat.OPEN_OUTBOX";
    private final Context context;private final NotificationManager manager;
    ChatNotifications(Context c){
        context=c.getApplicationContext();manager=context.getSystemService(NotificationManager.class);
        android.content.SharedPreferences prefs=context.getSharedPreferences("notification_channels",Context.MODE_PRIVATE);
        int ver=prefs.getInt("channel_version",1);
        MESSAGE_CHANNEL=MESSAGE_CHANNEL_BASE+ver;PREVIEW_CHANNEL=PREVIEW_CHANNEL_BASE+ver;
        NotificationChannel connection=new NotificationChannel(SERVICE_CHANNEL,"Connessione in background",NotificationManager.IMPORTANCE_LOW);
        connection.setDescription("Mantiene Tor e gli invii in funzione.");connection.setShowBadge(false);connection.setLockscreenVisibility(Notification.VISIBILITY_SECRET);
        NotificationChannel messages=new NotificationChannel(MESSAGE_CHANNEL,"Avvisi privati",NotificationManager.IMPORTANCE_DEFAULT);
        messages.setDescription("Messaggi, richieste e trasferimenti senza anteprima.");messages.setLockscreenVisibility(Notification.VISIBILITY_SECRET);
        NotificationChannel preview=new NotificationChannel(PREVIEW_CHANNEL,"Messaggi con anteprima",NotificationManager.IMPORTANCE_DEFAULT);
        preview.setDescription("Nome del mittente e contenuto ricevuto, se abilitato in YapOn.");preview.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        manager.createNotificationChannel(connection);manager.createNotificationChannel(messages);manager.createNotificationChannel(preview);
    }
    void updateChannelSound(String soundUri){
        android.content.SharedPreferences prefs=context.getSharedPreferences("notification_channels",Context.MODE_PRIVATE);
        int oldVer=prefs.getInt("channel_version",1);int newVer=oldVer+1;
        prefs.edit().putInt("channel_version",newVer).apply();
        manager.deleteNotificationChannel(MESSAGE_CHANNEL);manager.deleteNotificationChannel(PREVIEW_CHANNEL);
        MESSAGE_CHANNEL=MESSAGE_CHANNEL_BASE+newVer;PREVIEW_CHANNEL=PREVIEW_CHANNEL_BASE+newVer;
        android.media.AudioAttributes attr=new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
        Uri sound=soundUri!=null&&!soundUri.isEmpty()?Uri.parse(soundUri):android.provider.Settings.System.DEFAULT_NOTIFICATION_URI;
        NotificationChannel messages=new NotificationChannel(MESSAGE_CHANNEL,"Avvisi privati",NotificationManager.IMPORTANCE_DEFAULT);
        messages.setDescription("Messaggi, richieste e trasferimenti senza anteprima.");messages.setLockscreenVisibility(Notification.VISIBILITY_SECRET);messages.setSound(sound,attr);
        NotificationChannel preview=new NotificationChannel(PREVIEW_CHANNEL,"Messaggi con anteprima",NotificationManager.IMPORTANCE_DEFAULT);
        preview.setDescription("Nome del mittente e contenuto ricevuto, se abilitato in YapOn.");preview.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);preview.setSound(sound,attr);
        manager.createNotificationChannel(messages);manager.createNotificationChannel(preview);
    }
    private static String token(Context c){
        SharedPreferences p=c.getSharedPreferences("private_notification_route",Context.MODE_PRIVATE);String token=p.getString("token",null);
        if(token==null){token=UUID.randomUUID().toString();if(!p.edit().putString("token",token).commit())throw new IllegalStateException("Notification route unavailable");}
        return token;
    }
    static boolean authenticated(Context c,Intent i){
        String proof=i.getStringExtra("private_route");if(proof==null)return false;
        try{return MessageDigest.isEqual(token(c).getBytes(StandardCharsets.US_ASCII),proof.getBytes(StandardCharsets.US_ASCII));}catch(Exception e){return false;}
    }
    static Intent sharedChat(Context c,String code){
        return new Intent(c,MainActivity.class).setAction(OPEN_CHAT).putExtra("private_route",token(c)).putExtra("contact_code",code)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }
    private PendingIntent open(String action,String code){return open(action,code,"");}
    private PendingIntent open(String action,String code,String messageId){
        Intent i=new Intent(context,MainActivity.class).setAction(action).putExtra("private_route",token(context)).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if(code!=null&&!code.isEmpty()){
            // Use one stable private intent per contact, without exposing the identity in a URI.
            i.putExtra("contact_code",code);if(!messageId.isEmpty())i.putExtra("message_id",FileWire.uuid(messageId));
            // Hash collisions must not redirect to another contact: the URI contains a cryptographic digest only.
            try{i.setData(Uri.parse("veylo-private://chat/"+NoticeContent.routeKey(code,messageId)));}catch(Exception e){return open(Intent.ACTION_MAIN,"");}
        }
        return PendingIntent.getActivity(context,0,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private Notification.Builder base(String channel,String title,String content,PendingIntent intent){
        return new Notification.Builder(context,channel).setSmallIcon(R.drawable.ic_stat_chat).setContentTitle(title).setContentText(content).setContentIntent(intent)
            .setVisibility(Notification.VISIBILITY_SECRET).setShowWhen(false).setLocalOnly(true).setOnlyAlertOnce(true);
    }
    Notification service(String text){
        Intent stop=new Intent(context,ChatService.class).setAction(ChatService.STOP);
        PendingIntent s=PendingIntent.getService(context,0,stop,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return base(SERVICE_CHANNEL,"YapOn",text,open(OPEN_OUTBOX,"")).setStyle(new Notification.BigTextStyle().bigText(text)).setCategory(Notification.CATEGORY_SERVICE).setOngoing(true)
            .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,"Sospendi Tor",s).build()).build();
    }
    void updateService(String text){try{manager.notify(SERVICE_ID,service(text));}catch(Exception ignored){}}
    private void post(String tag,int id,String title,String text,PendingIntent p){
        try{manager.notify(tag,id,base(MESSAGE_CHANNEL,title,text,p).setCategory(Notification.CATEGORY_MESSAGE).setAutoCancel(true).build());}catch(Exception ignored){}
    }
    private String tag(String code){try{return SignalCrypto.hex(SignalCrypto.sha(SignalCrypto.bytes(code)));}catch(Exception e){return "private";}}
    void message(String code,int unread,String id,String name,String preview,boolean full,String soundUri){
        PendingIntent route=open(OPEN_CHAT,code,id);NoticeContent content=NoticeContent.build(full,unread,name,preview);
        if(!content.preview){Notification.Builder b=base(MESSAGE_CHANNEL,content.title,content.text,route).setCategory(Notification.CATEGORY_MESSAGE).setAutoCancel(true);if(soundUri!=null&&!soundUri.isEmpty())b.setSound(Uri.parse(soundUri));try{manager.notify(tag(code),101,b.build());}catch(Exception ignored){}return;}
        try{
            Notification publicVersion=base(MESSAGE_CHANNEL,"YapOn",content.generic,route).setCategory(Notification.CATEGORY_MESSAGE).build();
            Notification.Builder b=base(PREVIEW_CHANNEL,content.title,content.text,route).setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(publicVersion)
                .setStyle(new Notification.BigTextStyle().bigText(content.text)).setCategory(Notification.CATEGORY_MESSAGE).setAutoCancel(true);
            if(soundUri!=null&&!soundUri.isEmpty())b.setSound(Uri.parse(soundUri));
            manager.notify(tag(code),101,b.build());
        }catch(Exception ignored){}
    }
    void groupInvite(String code){post(tag(code),101,"YapOn","Invito a un gruppo privato",open(OPEN_CHAT,code));}
    void request(int count){post("requests",102,"YapOn",count>1?count+" richieste di contatto":"Nuova richiesta di contatto",open(OPEN_REQUESTS,""));}
    void transfer(String code,boolean ok){post(tag(code),103,"YapOn",ok?"Allegato consegnato":"Allegato non consegnato · riprova",open(OPEN_CHAT,code));}
    void security(){post("security",106,"YapOn","Contenuto sospetto bloccato · apri YapOn",open(Intent.ACTION_MAIN,""));}
    void problem(){post("problem",104,"YapOn","Operazione non riuscita · apri YapOn",open(Intent.ACTION_MAIN,""));}
    void clearMessage(String code){manager.cancel(tag(code),101);manager.cancel(tag(code),103);}
    void clearTransferAlerts(){try{for(android.service.notification.StatusBarNotification n:manager.getActiveNotifications())if(n.getId()==103)manager.cancel(n.getTag(),103);}catch(Exception ignored){}}
    void clearMessageAlerts(){try{for(android.service.notification.StatusBarNotification n:manager.getActiveNotifications())if(n.getId()==101)manager.cancel(n.getTag(),101);}catch(Exception ignored){}}
    void introduction(int count){post("intro",105,"YapOn",count>1?count+" presentazioni private":"Nuova presentazione privata",open(OPEN_INTROS,""));}
    void clearIntroduction(){manager.cancel("intro",105);}
    void clearRequests(){manager.cancel("requests",102);}
    void clearAlerts(){for(android.service.notification.StatusBarNotification n:manager.getActiveNotifications())if(n.getId()!=SERVICE_ID)manager.cancel(n.getTag(),n.getId());}
}
