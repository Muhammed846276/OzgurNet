package com.buddyapps.dpitunnel;

import android.app.DownloadManager;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/** GitHub sürümünü kontrol edip yeni APK geldiğinde ekrana bildirim düşürür. */
public final class UpdateChecker {
    private static final String PREFS = "ozgurnet_updates";
    private static final String KEY_SEEN = "seen_key";
    private static final String KEY_PENDING_TAG = "pending_tag";
    private static final String KEY_PENDING_URL = "pending_url";
    private static final String KEY_PENDING_KEY = "pending_key";
    private static final String KEY_LAST_CHECK = "last_check_ms";
    static final String EXTRA_TAG = "update_tag";
    static final String EXTRA_URL = "update_url";
    private static final String CHANNEL = "ozgurnet-update";
    private static final int JOB_ID = 4101;
    private static final long CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L;
    private static final String API = "https://api.github.com/repos/Muhammed846276/OzgurNet/releases/latest";

    private UpdateChecker() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** 6 saatte bir arka planda kontrol (yeniden açılışta da devam eder). */
    static void schedule(Context c) {
        try {
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) return;
            JobInfo.Builder b = new JobInfo.Builder(JOB_ID,
                    new android.content.ComponentName(c, UpdateJobService.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(CHECK_INTERVAL_MS, 15L * 60L * 1000L)
                    .setPersisted(true);
            js.schedule(b.build());
        } catch (Exception e) {
            Log.d("OzgurNet", "Güncelleme zamanlayıcısı kurulamadı", e);
        }
    }

    /** Açılışta ve periyodik işte çağrılır; usually throttled. */
    static void check(Context c, Runnable done) {
        long now = System.currentTimeMillis();
        SharedPreferences p = prefs(c);
        if (done == null && now - p.getLong(KEY_LAST_CHECK, 0L) < CHECK_INTERVAL_MS) return;
        p.edit().putLong(KEY_LAST_CHECK, now).apply();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    checkNow(c);
                } catch (Exception e) {
                    Log.d("OzgurNet", "Güncelleme kontrolü başarısız", e);
                } finally {
                    if (done != null) done.run();
                }
            }
        }, "ozgurnet-update").start();
    }

    private static void checkNow(Context c) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(API).openConnection();
        conn.setRequestMethod("GET");
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        conn.setRequestProperty("User-Agent", "OzgurNet-Android");
        conn.setConnectTimeout(6000);
        conn.setReadTimeout(6000);
        String body;
        try {
            if (conn.getResponseCode() != 200) return;
            BufferedReader r = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) sb.append(line);
            r.close();
            body = sb.toString();
        } finally {
            conn.disconnect();
        }
        JSONObject rel = new JSONObject(body);
        String tag = rel.optString("tag_name", "");
        String apkUrl = rel.optString("html_url", "");
        String apkUpdated = "";
        JSONArray assets = rel.optJSONArray("assets");
        if (assets != null) {
            for (int i = 0; i < assets.length(); i++) {
                JSONObject a = assets.optJSONObject(i);
                if (a != null && a.optString("name", "").toLowerCase().endsWith(".apk")) {
                    apkUrl = a.optString("browser_download_url", apkUrl);
                    apkUpdated = a.optString("updated_at", "");
                    break;
                }
            }
        }
        if (tag.isEmpty()) return;
        String key = tag + "|" + apkUpdated;
        SharedPreferences p = prefs(c);
        String seen = p.getString(KEY_SEEN, "");
        if (seen.isEmpty()) {
            // İlk kontrol: mevcut sürümü "görüldü" olarak kaydet, gereksiz bildirim atma.
            p.edit().putString(KEY_SEEN, key).remove(KEY_PENDING_TAG)
                    .remove(KEY_PENDING_URL).remove(KEY_PENDING_KEY).apply();
            return;
        }
        if (key.equals(seen)) return;
        String dismissed = p.getString(KEY_PENDING_KEY, "");
        if (dismissed.equals(key)) return;
        p.edit().putString(KEY_SEEN, key).putString(KEY_PENDING_TAG, tag)
                .putString(KEY_PENDING_URL, apkUrl).putString(KEY_PENDING_KEY, key).apply();
        notifyUpdate(c, tag);
    }

    static void notifyUpdate(Context c, String tag) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm != null) {
                NotificationChannel nc = new NotificationChannel(CHANNEL,
                        c.getString(R.string.update_channel_name), NotificationManager.IMPORTANCE_HIGH);
                nc.setDescription(c.getString(R.string.update_channel_desc));
                nm.createNotificationChannel(nc);
            }
        }
        Intent ui = new Intent(c, MainActivity.class);
        ui.putExtra(EXTRA_TAG, tag);
        ui.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(c, 77, ui, flags);

        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(c, CHANNEL) : new Notification.Builder(c);
        b.setSmallIcon(R.drawable.ic_power)
                .setContentTitle(c.getString(R.string.update_title))
                .setContentText(c.getString(R.string.update_text, tag))
                .setStyle(new Notification.BigTextStyle().bigText(c.getString(R.string.update_text, tag)))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_SYSTEM)
                .setPriority(Notification.PRIORITY_HIGH);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(4101, b.build());
    }

    /** Tek dokunuşla APK'yı indirir; Android bitince "Yükle" bildirimini gösterir. */
    static void download(Context c, String tag, String url) {
        try {
            DownloadManager dm = (DownloadManager) c.getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm == null) return;
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
            req.setTitle(c.getString(R.string.update_title));
            req.setDescription(c.getString(R.string.update_text, tag));
            req.setMimeType("application/vnd.android.package-archive");
            req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,
                    "OzgurNet-" + tag.replaceAll("[^A-Za-z0-9._-]", "") + ".apk");
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            req.setAllowedNetworkTypes(DownloadManager.Request.NETWORK_WIFI | DownloadManager.Request.NETWORK_MOBILE);
            dm.enqueue(req);
        } catch (Exception e) {
            Log.d("OzgurNet", "Güncelleme indirilemedi", e);
        }
    }
}
