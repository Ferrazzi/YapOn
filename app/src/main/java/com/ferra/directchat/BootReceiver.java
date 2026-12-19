package com.ferra.directchat;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.UserManager;
import android.util.Log;

/** System-only, credential-protected receiver. No Direct Boot keys, alarms,
 * external triggers, or activity launches. The service rechecks Vault consent
 * before connecting to Tor, even if the request raced with a settings change. */
public final class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        if(intent==null||!BootPolicy.accepts(intent.getAction()))return;
        try{
            UserManager users=context.getSystemService(UserManager.class);
            if(users==null||!users.isUserUnlocked())return;
            ChatService.ensureAutomatic(context);
        }catch(RuntimeException e){Log.w("YapOn","Android did not permit automatic startup");}
    }
}
