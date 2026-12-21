package com.buddyapps.dpitunnel;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.net.ProxyInfo;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;

public class MyVpnService extends VpnService {
    public static volatile boolean running = false;
    public static volatile int port = 8080;
    public static volatile int split = 2;
    private ProxyServer server;
    private ParcelFileDescriptor vpnInterface;

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "STOP".equals(intent.getAction())) {
            stopVpn();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (intent != null) {
            port = intent.getIntExtra("port", 8080);
            split = intent.getIntExtra("split", 2);
        }
        if (running) return START_STICKY;
        try {
            startFg();
            server = new ProxyServer(port, split,
                new ProxyServer.Logger() {
                    @Override public void log(String status, boolean run, String msg) {
                        broadcast("ERROR".equals(status) ? "Hata" : status, run, msg);
                    }
                },
                new ProxyServer.Protector() {
                    @Override public boolean protect(java.net.Socket s) { return MyVpnService.this.protect(s); }
                });
            new Thread(server, "dpi-proxy").start();
            if (!server.awaitReady(5000)) {
                broadcast("Hata", false, "Proxy hazırlanamadı.");
                stopVpn();
                stopSelf();
                return START_NOT_STICKY;
            }

            Builder b = new Builder();
            b.setSession("ÖzgürNet");
            // establish() requires at least one VPN address.
            b.addAddress("10.1.10.1", 32);
            // No hardcoded route/MTU: the same setup must work on every device.
            // The system-wide HTTP proxy below is what routes traffic
            // through the local proxy.
            // Do NOT set VPN DNS servers: leave DNS to the system (including
            // Private DNS/DoT) so "Özel DNS" doesn't break connectivity.
            b.setBlocking(false);
            // Route HTTP/HTTPS through our local desync proxy (VPN mode)
            b.setHttpProxy(ProxyInfo.buildDirectProxy("127.0.0.1", port));
            // exclude our own app to avoid loops
            try { b.addDisallowedApplication(getPackageName()); } catch (Exception ignored) {}
            vpnInterface = b.establish();
            if (vpnInterface == null) {
                broadcast("Kapalı", false, "VPN kurulamadı.");
                stopSelf();
                return START_NOT_STICKY;
            }
            running = true;
            broadcast("Açık", true, "VPN başladı.");
        } catch (Exception e) {
            android.util.Log.d("OzgurNet", "Başlatma hatası", e);
            broadcast("Hata", false, "Başlatma hatası.");
            stopVpn();
        }
        return START_STICKY;
    }

    private void startFg() {
        String ch = "dpitunnel";
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel nc = new NotificationChannel(ch, "ÖzgürNet", NotificationManager.IMPORTANCE_LOW);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(nc);
        }
        Intent pi = new Intent(this, MainActivity.class);
        PendingIntent content = PendingIntent.getActivity(this, 0, pi,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, ch)
                .setContentTitle("ÖzgürNet açık")
                .setContentText("Korumayı kapatmak için dokun")
                .setSmallIcon(android.R.drawable.ic_menu_send)
                .setContentIntent(content)
                .setOngoing(true)
                .build();
        startForeground(1, n);
    }

    public void broadcast(String status, boolean run, String log) {
        Intent i = new Intent("com.buddyapps.dpitunnel.STATUS");
        i.setPackage(getPackageName());
        i.putExtra("status", status);
        i.putExtra("running", run);
        i.putExtra("log", log);
        sendBroadcast(i);
    }

    private void stopVpn() {
        running = false;
        if (server != null) { server.stop(); server = null; }
        if (vpnInterface != null) {
            try { vpnInterface.close(); } catch (Exception ignored) {}
            vpnInterface = null;
        }
        broadcast("Kapalı", false, "VPN durduruldu.");
    }

    @Override public void onDestroy() {
        stopVpn();
        super.onDestroy();
    }

    @Override public void onRevoke() {
        stopVpn();
        super.onRevoke();
    }
}
