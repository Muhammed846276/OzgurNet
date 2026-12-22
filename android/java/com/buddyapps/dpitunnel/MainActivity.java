package com.buddyapps.dpitunnel;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.VpnService;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final int REQ_VPN = 100;
    private TextView status;
    private WaterDropView drop;
    private ImageView logo;
    private LinearLayout updateBar;
    private TextView updateLabel;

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
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.parseColor("#131B22"), Color.parseColor("#101418")});
        root.setBackground(bg);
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

        // Yeni sürüm geldiğinde ekranda beliren ince cam şerit
        updateBar = new LinearLayout(this);
        updateBar.setOrientation(LinearLayout.HORIZONTAL);
        updateBar.setGravity(Gravity.CENTER_VERTICAL);
        updateBar.setPadding(dp(14), dp(10), dp(10), dp(10));
        GradientDrawable barBg = new GradientDrawable();
        barBg.setShape(GradientDrawable.RECTANGLE);
        barBg.setCornerRadius(dp(18));
        barBg.setColor(Color.parseColor("#22323E"));
        barBg.setStroke(dp(1), Color.parseColor("#4A6575"));
        updateBar.setBackground(barBg);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        barLp.topMargin = dp(4);
        barLp.bottomMargin = dp(8);
        updateBar.setVisibility(View.GONE);
        root.addView(updateBar, barLp);

        updateLabel = new TextView(this);
        updateLabel.setTextSize(13);
        updateLabel.setTextColor(Color.parseColor("#E8FBFF"));
        LinearLayout.LayoutParams lblLp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        updateBar.addView(updateLabel, lblLp);

        Button updateBtn = new Button(this);
        updateBtn.setText(getString(R.string.update_action));
        updateBtn.setTextSize(12);
        updateBtn.setAllCaps(false);
        updateBtn.setTextColor(Color.WHITE);
        updateBtn.setBackgroundColor(Color.parseColor("#2E7D5B"));
        updateBtn.setPadding(dp(12), dp(4), dp(12), dp(4));
        updateBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                SharedPreferences p = UpdateChecker.prefs(MainActivity.this);
                UpdateChecker.download(MainActivity.this,
                        p.getString("pending_tag", ""), p.getString("pending_url", ""));
                p.edit().remove("pending_tag").remove("pending_url").apply();
                updateBar.setVisibility(View.GONE);
            }
        });
        updateBar.addView(updateBtn);

        Button dismissBtn = new Button(this);
        dismissBtn.setText("×");
        dismissBtn.setTextSize(16);
        dismissBtn.setTextColor(Color.parseColor("#B0BEC5"));
        dismissBtn.setBackgroundColor(Color.TRANSPARENT);
        dismissBtn.setPadding(dp(8), dp(4), dp(4), dp(4));
        dismissBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                UpdateChecker.prefs(MainActivity.this).edit()
                        .remove("pending_key").remove("pending_tag").remove("pending_url").apply();
                updateBar.setVisibility(View.GONE);
            }
        });
        updateBar.addView(dismissBtn);

        status = new TextView(this);
        status.setTextSize(18);
        status.setTypeface(Typeface.DEFAULT_BOLD);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, dp(10), 0, dp(32));
        root.addView(status);

        // Su damlası küresi + tam ortasında dönen güç logosu (üst üste, ortalanmış)
        FrameLayout orb = new FrameLayout(this);
        drop = new WaterDropView(this);
        logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_power);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setPadding(dp(48), dp(48), dp(48), dp(48));
        int size = dp(220);
        FrameLayout.LayoutParams orbLp = new FrameLayout.LayoutParams(size, size, Gravity.CENTER);
        orb.addView(drop, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
        orb.addView(logo, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
        orb.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggle(); }
        });
        root.addView(orb, new LinearLayout.LayoutParams(size, size));

        setContentView(root);
        askNotif();
        setStatus(getString(MyVpnService.running ? R.string.status_on : R.string.status_off), MyVpnService.running);

        // Güncelleme kontrolünü kur ve açılışta (6 saatte bir) çalıştır
        UpdateChecker.schedule(this);
        UpdateChecker.check(this, null);
        showPendingUpdate(getIntent());

        // Hızlı Ayarlar kutucuğundan gelildiyse VPN iznini hemen iste/başlat.
        if (getIntent() != null && getIntent().getBooleanExtra("prepare", false)) {
            Intent prep = VpnService.prepare(this);
            if (prep != null) startActivityForResult(prep, REQ_VPN);
            else startVpn();
        }
    }

    private void showPendingUpdate(Intent intent) {
        SharedPreferences p = UpdateChecker.prefs(this);
        String tag = intent != null ? intent.getStringExtra(UpdateChecker.EXTRA_TAG) : null;
        String url = intent != null ? intent.getStringExtra(UpdateChecker.EXTRA_URL) : null;
        if (tag != null && url != null) {
            p.edit().putString("pending_tag", tag).putString("pending_url", url).apply();
        } else {
            tag = p.getString("pending_tag", "");
            url = p.getString("pending_url", "");
        }
        if (tag == null || tag.isEmpty() || url == null || url.isEmpty()) return;
        updateLabel.setText(getString(R.string.update_banner, tag));
        updateBar.setVisibility(View.VISIBLE);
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

        // Su damlası rengi değişir, dalga yayılır; güç ikonu 180° döner.
        drop.setActive(running);
        logo.animate().rotation(running ? 180f : 0f).setDuration(450).start();
    }

    @Override protected void onResume() {
        super.onResume();
        IntentFilter f = new IntentFilter("com.buddyapps.dpitunnel.STATUS");
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(recv, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(recv, f);
        setStatus(getString(MyVpnService.running ? R.string.status_on : R.string.status_off), MyVpnService.running);
        showPendingUpdate(getIntent());
    }

    @Override protected void onPause() {
        super.onPause();
        try { unregisterReceiver(recv); } catch (Exception ignored) {}
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        showPendingUpdate(intent);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
