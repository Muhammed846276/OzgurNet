package com.buddyapps.dpitunnel;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.net.VpnService;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Hızlı Ayarlar panelindeki tek dokunuşlu AÇ/KAPAT kutucuğu. */
public class OzgurNetTile extends TileService {
    private final BroadcastReceiver recv = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { updateTile(); }
    };

    @Override public void onTileAdded() {
        super.onTileAdded();
        updateTile();
    }

    @Override public void onStartListening() {
        super.onStartListening();
        IntentFilter f = new IntentFilter("com.buddyapps.dpitunnel.STATUS");
        try {
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(recv, f, Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(recv, f);
        } catch (Exception ignored) {}
        updateTile();
    }

    @Override public void onStopListening() {
        super.onStopListening();
        try { unregisterReceiver(recv); } catch (Exception ignored) {}
    }

    @Override public void onClick() {
        super.onClick();
        if (MyVpnService.running) {
            Intent stop = new Intent(this, MyVpnService.class);
            stop.setAction("STOP");
            startService(stop);
        } else {
            Intent prep = VpnService.prepare(this);
            if (prep != null) {
                // VPN izni gerekiyor: uygulamayı açıp onay akışını orada yürüt.
                Intent ui = new Intent(this, MainActivity.class);
                ui.putExtra("prepare", true);
                ui.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivityAndCollapse(ui);
                return;
            }
            Intent start = new Intent(this, MyVpnService.class);
            start.putExtra("port", 8080);
            start.putExtra("split", 1);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(start);
            else startService(start);
        }
        updateTile();
    }

    private void updateTile() {
        Tile tile = getQsTile();
        if (tile == null) return;
        boolean on = MyVpnService.running;
        tile.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.setLabel(getString(R.string.app_name));
        tile.setSubtitle(getString(on ? R.string.status_on : R.string.status_off));
        tile.setIcon(makeIcon(on));
        tile.updateTile();
    }

    private Icon makeIcon(boolean on) {
        int size = 96;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(Color.parseColor(on ? "#C62828" : "#2E7D5B"));
        c.drawCircle(size / 2f, size / 2f, size / 2f - 4f, p);
        Drawable d = getDrawable(R.drawable.ic_power);
        if (d != null) {
            d.setBounds(20, 20, size - 20, size - 20);
            d.draw(c);
        }
        return Icon.createWithBitmap(bmp);
    }
}
