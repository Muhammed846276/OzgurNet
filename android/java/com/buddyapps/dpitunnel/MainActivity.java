package com.buddyapps.dpitunnel;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final int REQ_VPN = 100;
    private TextView status;
    private ImageView logo;

    private final BroadcastReceiver recv = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            String s = i.getStringExtra("status");
            if (s != null) setStatus(s, i.getBooleanExtra("running", false));
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.parseColor("#101418"));
        int pad = dp(24);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText(getString(R.string.app_name));
        title.setTextSize(34);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText(getString(R.string.subtitle_scope));
        subtitle.setTextSize(14);
        subtitle.setTextColor(Color.parseColor("#B0BEC5"));
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setPadding(0, dp(6), 0, dp(10));
        root.addView(subtitle);

        status = new TextView(this);
        status.setTextSize(18);
        status.setTypeface(Typeface.DEFAULT_BOLD);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, dp(10), 0, dp(32));
        root.addView(status);

        logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_power);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setPadding(dp(48), dp(48), dp(48), dp(48));
        logo.setOnClickListener(new android.view.View.OnClickListener() {
            @Override public void onClick(android.view.View v) { toggle(); }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(220), dp(220));
        lp.gravity = Gravity.CENTER;
        root.addView(logo, lp);

        setContentView(root);
        askNotif();
        setStatus(getString(MyVpnService.running ? R.string.status_on : R.string.status_off), MyVpnService.running);

        // Hızlı Ayarlar kutucuğundan gelildiyse VPN iznini hemen iste/başlat.
        if (getIntent() != null && getIntent().getBooleanExtra("prepare", false)) {
            Intent prep = VpnService.prepare(this);
            if (prep != null) startActivityForResult(prep, REQ_VPN);
            else startVpn();
        }
    }

    private void askNotif() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1);
            }
        }
    }

    private void toggle() {
        if (MyVpnService.running) {
            Intent i = new Intent(this, MyVpnService.class);
            i.setAction("STOP");
            // Servis zaten foreground'da: normal startService() yeterli.
            // startForegroundService() kullanmak, STOP dalı startForeground()
            // çağırmadığı için Android 26+'ta "did not then call startForeground()"
            // istisnasına yol açabiliyordu.
            startService(i);
            setStatus(getString(R.string.status_closing), false);
        } else {
            Intent prep = VpnService.prepare(this);
            if (prep != null) {
                startActivityForResult(prep, REQ_VPN);
            } else {
                startVpn();
            }
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_VPN) {
            if (res == RESULT_OK) {
                startVpn();
            } else {
                setStatus(getString(R.string.status_off), false);
            }
        }
    }

    private void startVpn() {
        Intent i = new Intent(this, MyVpnService.class);
        i.putExtra("port", 8080);
        i.putExtra("split", 1);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
        else startService(i);
        setStatus(getString(R.string.status_opening), false);
    }

    private void setStatus(String s, boolean running) {
        status.setText(getString(running ? R.string.status_connected : R.string.status_disconnected));
        if (getString(R.string.status_opening).equals(s) || getString(R.string.status_closing).equals(s)) status.setText(s);
        status.setTextColor(Color.parseColor(running ? "#FF8A80" : "#7CE7C4"));
        logo.setContentDescription(getString(running ? R.string.button_close : R.string.button_open));

        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Color.parseColor(running ? "#C62828" : "#2E7D5B"));
        bg.setStroke(dp(6), Color.parseColor(running ? "#FF8A80" : "#7CE7C4"));
        logo.setBackground(bg);

        // Kapalıyken yukarı, açıkken aşağı dönük; basınca yumuşak geçiş.
        logo.animate().rotation(running ? 180f : 0f).setDuration(450).start();
    }

    @Override protected void onResume() {
        super.onResume();
        IntentFilter f = new IntentFilter("com.buddyapps.dpitunnel.STATUS");
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(recv, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(recv, f);
        setStatus(getString(MyVpnService.running ? R.string.status_on : R.string.status_off), MyVpnService.running);
    }

    @Override protected void onPause() {
        super.onPause();
        try { unregisterReceiver(recv); } catch (Exception ignored) {}
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
