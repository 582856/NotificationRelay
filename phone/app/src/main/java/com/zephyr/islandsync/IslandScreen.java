package com.zephyr.islandsync;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.PowerManager;

final class IslandScreen {
    static boolean sourceMaySend(Context c, boolean phone) {
        if (!phone) return true;
        PowerManager power = c.getSystemService(PowerManager.class);
        return power != null && !power.isInteractive();
    }
    static boolean receiverMayDisplay(Context c, boolean phone) {
        if (phone) return true;
        PowerManager power = c.getSystemService(PowerManager.class);
        return power != null && power.isInteractive();
    }
    static void listen(Context c, Handler handler, Runnable refresh) {
        IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        c.registerReceiver(new BroadcastReceiver() {
            public void onReceive(Context unused, Intent intent) { refresh.run(); }
        }, filter, null, handler, Context.RECEIVER_NOT_EXPORTED);
    }
}
