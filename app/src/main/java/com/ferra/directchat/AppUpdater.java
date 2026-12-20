package com.ferra.directchat;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;

final class AppUpdater {
    private static final String VERSION_URL = "https://raw.githubusercontent.com/Ferrazzi/YapOn/main/update/version.json";
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static File lastApk;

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
                            showUpToDate(activity);
                    });
                    return;
                }
                main.post(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    showUpdateAvailable(activity, remoteName, size, log, apkUrl);
                });
            } catch (Exception ignored) {
                if (!silent) main.post(() -> {
                    if (!activity.isFinishing() && !activity.isDestroyed())
                        showError(activity);
                });
            }
        }, "update-check").start();
    }

    private static boolean isNight(Activity a) {
        return (a.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }
    private static int hex(String h) { return Color.parseColor(h); }
    private static int dp(Activity a, float x) { return (int) (x * a.getResources().getDisplayMetrics().density + 0.5f); }
    private static GradientDrawable shape(Activity a, int color, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(a, radius)); return d;
    }
    private static TextView label(Activity a, String text, int size, int color, boolean bold) {
        TextView t = new TextView(a); t.setText(text); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        return t;
    }

    private static void showUpToDate(Activity activity) {
        boolean night = isNight(activity);
        int bg = hex(night ? "#192936" : "#FFFFFF");
        int ink = hex(night ? "#EAF2F5" : "#15243C");
        int accent = hex(night ? "#48D2C7" : "#007D81");
        int muted = hex(night ? "#A9BBC4" : "#52656D");
        int surface = hex(night ? "#24353F" : "#E6EEEF");

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(activity, 24), dp(activity, 24), dp(activity, 24), dp(activity, 20));
        root.setBackground(shape(activity, bg, 20));

        Glyph icon = new Glyph(activity, "shield", accent);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(activity, 48), dp(activity, 48));
        iconLp.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(icon, iconLp);

        TextView title = label(activity, "Tutto aggiornato", 20, ink, true);
        title.setGravity(Gravity.CENTER); title.setPadding(0, dp(activity, 12), 0, dp(activity, 6));
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView sub = label(activity, "Hai già l'ultima versione disponibile.", 14, muted, false);
        sub.setGravity(Gravity.CENTER); sub.setPadding(0, 0, 0, dp(activity, 20));
        root.addView(sub, new LinearLayout.LayoutParams(-1, -2));

        TextView btn = label(activity, "OK", 16, Color.WHITE, true);
        btn.setGravity(Gravity.CENTER); btn.setPadding(0, dp(activity, 12), 0, dp(activity, 12));
        btn.setBackground(shape(activity, accent, 12));
        root.addView(btn, new LinearLayout.LayoutParams(-1, -2));

        AlertDialog dialog = new AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
                .setView(root).create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(shape(activity, bg, 20));
            dialog.getWindow().setDimAmount(0.5f);
        }
        btn.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private static void showError(Activity activity) {
        boolean night = isNight(activity);
        int bg = hex(night ? "#192936" : "#FFFFFF");
        int ink = hex(night ? "#EAF2F5" : "#15243C");
        int accent = hex(night ? "#48D2C7" : "#007D81");
        int muted = hex(night ? "#A9BBC4" : "#52656D");
        int danger = hex(night ? "#FF9390" : "#B32631");

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(activity, 24), dp(activity, 24), dp(activity, 24), dp(activity, 20));
        root.setBackground(shape(activity, bg, 20));

        Glyph icon = new Glyph(activity, "info", danger);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(activity, 48), dp(activity, 48));
        iconLp.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(icon, iconLp);

        TextView title = label(activity, "Errore di connessione", 20, ink, true);
        title.setGravity(Gravity.CENTER); title.setPadding(0, dp(activity, 12), 0, dp(activity, 6));
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView sub = label(activity, "Impossibile verificare aggiornamenti.\nControlla la connessione e riprova.", 14, muted, false);
        sub.setGravity(Gravity.CENTER); sub.setPadding(0, 0, 0, dp(activity, 20));
        root.addView(sub, new LinearLayout.LayoutParams(-1, -2));

        TextView btn = label(activity, "OK", 16, Color.WHITE, true);
        btn.setGravity(Gravity.CENTER); btn.setPadding(0, dp(activity, 12), 0, dp(activity, 12));
        btn.setBackground(shape(activity, accent, 12));
        root.addView(btn, new LinearLayout.LayoutParams(-1, -2));

        AlertDialog dialog = new AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
                .setView(root).create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(shape(activity, bg, 20));
            dialog.getWindow().setDimAmount(0.5f);
        }
        btn.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private static void showUpdateAvailable(Activity activity, String version, String size, JSONArray log, String apkUrl) {
        boolean night = isNight(activity);
        int bg = hex(night ? "#192936" : "#FFFFFF");
        int ink = hex(night ? "#EAF2F5" : "#15243C");
        int accent = hex(night ? "#48D2C7" : "#007D81");
        int muted = hex(night ? "#A9BBC4" : "#52656D");
        int surface = hex(night ? "#24353F" : "#E6EEEF");
        int headerBg = hex(night ? "#102B37" : "#006E72");

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(shape(activity, bg, 20));
        root.setClipToOutline(true);

        // Header
        LinearLayout header = new LinearLayout(activity);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setGravity(Gravity.CENTER);
        header.setPadding(dp(activity, 24), dp(activity, 20), dp(activity, 24), dp(activity, 16));
        header.setBackgroundColor(headerBg);

        Glyph icon = new Glyph(activity, "download", Color.WHITE);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(activity, 44), dp(activity, 44));
        iconLp.gravity = Gravity.CENTER_HORIZONTAL;
        header.addView(icon, iconLp);

        TextView title = label(activity, "Aggiornamento disponibile", 18, Color.WHITE, true);
        title.setGravity(Gravity.CENTER); title.setPadding(0, dp(activity, 8), 0, 0);
        header.addView(title, new LinearLayout.LayoutParams(-1, -2));

        String vInfo = "Versione " + version;
        if (size != null && !size.isEmpty()) vInfo += " · " + size;
        TextView vLabel = label(activity, vInfo, 13, hex("#FFFFFFCC"), false);
        vLabel.setGravity(Gravity.CENTER); vLabel.setPadding(0, dp(activity, 4), 0, 0);
        header.addView(vLabel, new LinearLayout.LayoutParams(-1, -2));

        root.addView(header, new LinearLayout.LayoutParams(-1, -2));

        // Changelog
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(activity, 24), dp(activity, 16), dp(activity, 24), dp(activity, 8));

        if (log != null && log.length() > 0) {
            TextView novita = label(activity, "Novità", 14, ink, true);
            novita.setPadding(0, 0, 0, dp(activity, 8));
            content.addView(novita, new LinearLayout.LayoutParams(-1, -2));
            for (int i = 0; i < log.length(); i++) {
                try {
                    LinearLayout row = new LinearLayout(activity);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setPadding(0, dp(activity, 3), 0, dp(activity, 3));

                    TextView bullet = label(activity, "•", 14, accent, true);
                    bullet.setPadding(0, 0, dp(activity, 8), 0);
                    row.addView(bullet, new LinearLayout.LayoutParams(-2, -2));

                    TextView item = label(activity, log.getString(i), 14, muted, false);
                    row.addView(item, new LinearLayout.LayoutParams(0, -2, 1));

                    content.addView(row, new LinearLayout.LayoutParams(-1, -2));
                } catch (Exception ignored) {}
            }
        }
        root.addView(content, new LinearLayout.LayoutParams(-1, -2));

        // Buttons
        LinearLayout buttons = new LinearLayout(activity);
        buttons.setOrientation(LinearLayout.VERTICAL);
        buttons.setPadding(dp(activity, 24), dp(activity, 8), dp(activity, 24), dp(activity, 20));

        TextView updateBtn = label(activity, "Aggiorna ora", 16, Color.WHITE, true);
        updateBtn.setGravity(Gravity.CENTER); updateBtn.setPadding(0, dp(activity, 13), 0, dp(activity, 13));
        updateBtn.setBackground(shape(activity, accent, 12));
        buttons.addView(updateBtn, new LinearLayout.LayoutParams(-1, -2));

        TextView laterBtn = label(activity, "Più tardi", 15, muted, false);
        laterBtn.setGravity(Gravity.CENTER); laterBtn.setPadding(0, dp(activity, 12), 0, dp(activity, 4));
        buttons.addView(laterBtn, new LinearLayout.LayoutParams(-1, -2));

        root.addView(buttons, new LinearLayout.LayoutParams(-1, -2));

        AlertDialog dialog = new AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
                .setView(root).setCancelable(true).create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(shape(activity, bg, 20));
            dialog.getWindow().setDimAmount(0.5f);
        }
        updateBtn.setOnClickListener(v -> { dialog.dismiss(); startDownload(activity, apkUrl, version); });
        laterBtn.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private static void startDownload(Activity activity, String apkUrl, String version) {
        boolean night = isNight(activity);
        int bg = hex(night ? "#192936" : "#FFFFFF");
        int ink = hex(night ? "#EAF2F5" : "#15243C");
        int accent = hex(night ? "#48D2C7" : "#007D81");
        int muted = hex(night ? "#A9BBC4" : "#52656D");

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(activity, 24), dp(activity, 24), dp(activity, 24), dp(activity, 24));
        root.setBackground(shape(activity, bg, 20));

        Glyph icon = new Glyph(activity, "download", accent);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(activity, 48), dp(activity, 48));
        iconLp.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(icon, iconLp);

        TextView title = label(activity, "Download in corso…", 18, ink, true);
        title.setGravity(Gravity.CENTER); title.setPadding(0, dp(activity, 12), 0, dp(activity, 4));
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView percent = label(activity, "0%", 14, muted, false);
        percent.setGravity(Gravity.CENTER); percent.setPadding(0, 0, 0, dp(activity, 16));
        root.addView(percent, new LinearLayout.LayoutParams(-1, -2));

        ProgressBar progressBar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100); progressBar.setProgress(0);
        progressBar.setIndeterminate(false);
        progressBar.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
        progressBar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(hex(night ? "#30424E" : "#E3E9EA")));
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(-1, dp(activity, 6));
        barLp.bottomMargin = dp(activity, 16);
        root.addView(progressBar, barLp);

        TextView status = label(activity, "Preparazione…", 13, muted, false);
        status.setGravity(Gravity.CENTER);
        root.addView(status, new LinearLayout.LayoutParams(-1, -2));

        AlertDialog dialog = new AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
                .setView(root).setCancelable(false).create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(shape(activity, bg, 20));
            dialog.getWindow().setDimAmount(0.5f);
        }
        dialog.show();

        new Thread(() -> {
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(apkUrl).openConnection();
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(15000);
                conn.setRequestProperty("User-Agent", "YapOn-Updater");
                int total = conn.getContentLength();
                InputStream in = conn.getInputStream();
                File apkFile = new File(activity.getCacheDir(), "YapOn-" + version + ".apk");
                FileOutputStream out = new FileOutputStream(apkFile);
                byte[] buffer = new byte[8192];
                int read, downloaded = 0;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                    downloaded += read;
                    int pct = total > 0 ? (int) (downloaded * 100L / total) : -1;
                    String sizeText = formatSize(downloaded) + (total > 0 ? " / " + formatSize(total) : "");
                    int finalPct = pct;
                    main.post(() -> {
                        if (finalPct >= 0) {
                            progressBar.setProgress(finalPct);
                            percent.setText(finalPct + "%");
                        } else {
                            progressBar.setIndeterminate(true);
                            percent.setText("");
                        }
                        status.setText(sizeText);
                    });
                }
                out.close(); in.close(); conn.disconnect();
                lastApk = apkFile;

                main.post(() -> {
                    dialog.dismiss();
                    installApk(activity, apkFile);
                });
            } catch (Exception e) {
                main.post(() -> {
                    dialog.dismiss();
                    showDownloadError(activity);
                });
            }
        }, "update-download").start();
    }

    private static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(java.util.Locale.US, "%.0f KB", bytes / 1024.0);
        return String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    private static void installApk(Activity activity, File apkFile) {
        try {
            Uri uri = Uri.parse("content://" + activity.getPackageName() + ".update/" + apkFile.getName());
            Intent install = new Intent(Intent.ACTION_VIEW);
            install.setDataAndType(uri, "application/vnd.android.package-archive");
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(install);
        } catch (Exception e) {
            try {
                Uri uri = Uri.parse("content://" + activity.getPackageName() + ".update/" + apkFile.getName());
                Intent install = new Intent(Intent.ACTION_INSTALL_PACKAGE);
                install.setData(uri);
                install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                install.putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true);
                install.putExtra(Intent.EXTRA_RETURN_RESULT, true);
                activity.startActivity(install);
            } catch (Exception e2) {
                android.util.Log.e("YapOn", "Install failed", e2);
            }
        }
    }

    private static void showDownloadError(Activity activity) {
        boolean night = isNight(activity);
        int bg = hex(night ? "#192936" : "#FFFFFF");
        int ink = hex(night ? "#EAF2F5" : "#15243C");
        int accent = hex(night ? "#48D2C7" : "#007D81");
        int muted = hex(night ? "#A9BBC4" : "#52656D");
        int danger = hex(night ? "#FF9390" : "#B32631");

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(activity, 24), dp(activity, 24), dp(activity, 24), dp(activity, 20));
        root.setBackground(shape(activity, bg, 20));

        Glyph icon = new Glyph(activity, "info", danger);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(activity, 48), dp(activity, 48));
        iconLp.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(icon, iconLp);

        TextView title = label(activity, "Download non riuscito", 20, ink, true);
        title.setGravity(Gravity.CENTER); title.setPadding(0, dp(activity, 12), 0, dp(activity, 6));
        root.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView sub = label(activity, "Verifica la connessione e riprova.", 14, muted, false);
        sub.setGravity(Gravity.CENTER); sub.setPadding(0, 0, 0, dp(activity, 20));
        root.addView(sub, new LinearLayout.LayoutParams(-1, -2));

        TextView btn = label(activity, "OK", 16, Color.WHITE, true);
        btn.setGravity(Gravity.CENTER); btn.setPadding(0, dp(activity, 12), 0, dp(activity, 12));
        btn.setBackground(shape(activity, accent, 12));
        root.addView(btn, new LinearLayout.LayoutParams(-1, -2));

        AlertDialog dialog = new AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_NoActionBar)
                .setView(root).create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(shape(activity, bg, 20));
            dialog.getWindow().setDimAmount(0.5f);
        }
        btn.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    static File getLastApk() { return lastApk; }

    public static final class UpdateProvider extends ContentProvider {
        @Override public boolean onCreate() { return true; }
        @Override public Cursor query(Uri uri, String[] projection, String sel, String[] selArgs, String sort) {
            File f = resolve(uri);
            if (f == null) return null;
            MatrixCursor c = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
            c.addRow(new Object[]{f.getName(), f.length()});
            return c;
        }
        @Override public String getType(Uri uri) { return "application/vnd.android.package-archive"; }
        @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
            File f = resolve(uri);
            if (f == null) throw new FileNotFoundException(uri.toString());
            return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
        }
        @Override public Uri insert(Uri uri, ContentValues values) { return null; }
        @Override public int delete(Uri uri, String sel, String[] selArgs) { return 0; }
        @Override public int update(Uri uri, ContentValues values, String sel, String[] selArgs) { return 0; }
        private File resolve(Uri uri) {
            String name = uri.getLastPathSegment();
            if (name == null || !name.endsWith(".apk")) return null;
            File f = new File(getContext().getCacheDir(), name);
            return f.exists() ? f : null;
        }
    }
}
