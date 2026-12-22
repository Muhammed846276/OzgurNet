package com.buddyapps.dpitunnel;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Cihaz yeniden açıldığında periyodik güncelleme kontrolünü yeniden kurar. */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())) {
            UpdateChecker.schedule(c);
        }
    }
}
