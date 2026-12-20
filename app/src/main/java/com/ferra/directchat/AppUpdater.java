package com.ferra.directchat;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

final class AppUpdater {
    private static final String VERSION_URL = "https://www.carboxlauncher.com/yapon/Update/version.json";
    private static final Handler main = new Handler(Looper.getMainLooper());

    static void check(Activity activity, int currentVersionCode, boolean silent) {
        new Thread(() -> {
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(VERSION_URL).openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("User-Agent", "YapOn/" + currentVersionCode);
                InputStream in = conn.getInputStream();
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                byte[] tmp = new byte[4096];
                int n;
                while ((n = in.read(tmp)) != -1) buf.write(tmp, 0, n);
                in.close();
                conn.disconnect();
                JSONObject json = new JSONObject(buf.toString("UTF-8"));
                int remoteCode = json.getInt("versionCode");
                String remoteName = json.getString("versionName");
                String apkUrl = json.getString("apkUrl");
                String size = json.optString("size", "");
                JSONArray log = json.optJSONArray("changelog");
                if (remoteCode <= currentVersionCode) {
                    if (!silent) main.post(() -> {
                        if (!activity.isFinishing() && !activity.isDestroyed())
                            new AlertDialog.Builder(activity).setTitle("Aggiornamento").setMessage("Hai già l'ultima versione disponibile.").setPositiveButton("OK", null).show();
                    });
                    return;
                }
                StringBuilder changes = new StringBuilder();
                changes.append("Versione ").append(remoteName);
                if (!size.isEmpty()) changes.append(" · ").append(size);
                changes.append("\n\n");
                if (log != null) for (int i = 0; i < log.length(); i++) changes.append("• ").append(log.getString(i)).append("\n");
                main.post(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    new AlertDialog.Builder(activity)
                        .setTitle("Aggiornamento disponibile")
                        .setMessage(changes.toString().trim())
                        .setPositiveButton("Scarica", (d, w) -> {
                            Intent browser = new Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl));
                            activity.startActivity(browser);
                        })
                        .setNegativeButton("Dopo", null)
                        .show();
                });
            } catch (Exception ignored) {
                if (!silent) main.post(() -> {
                    if (!activity.isFinishing() && !activity.isDestroyed())
                        new AlertDialog.Builder(activity).setTitle("Aggiornamento").setMessage("Nessun aggiornamento disponibile o connessione non riuscita.").setPositiveButton("OK", null).show();
                });
            }
        }, "update-check").start();
    }
}
