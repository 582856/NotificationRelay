package com.zephyr.islandsync;

import android.app.KeyguardManager;
import android.content.*;
import android.os.*;

final class UnlockGrace {
    private final Context context;
    private final UnlockWindow window = new UnlockWindow();
    private Handler handler;
    private Runnable refresh;
    private long scheduled;

    UnlockGrace(Context c) { context = c; window.observe(lockedOrAsleep(), false, SystemClock.elapsedRealtime()); }
    private boolean lockedOrAsleep() {
        PowerManager p=context.getSystemService(PowerManager.class);
        KeyguardManager k=context.getSystemService(KeyguardManager.class);
        return p!=null && k!=null && (!p.isInteractive() || k.isKeyguardLocked() || k.isDeviceLocked());
    }
    private boolean observe(boolean locked, boolean present) {
        long now = SystemClock.elapsedRealtime();
        long deadline = window.observe(locked, present, now);
        if (handler != null && scheduled != deadline) {
            scheduled = deadline;
            handler.removeCallbacks(refresh);
            if (deadline > now) handler.postDelayed(refresh, deadline - now);
        }
        return deadline == -1 || now < deadline;
    }
    boolean mayRetain() { return observe(lockedOrAsleep(), false); }
    void listen(Handler h, Runnable onChange) {
        handler = h; refresh = onChange;
        IntentFilter f=new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON); f.addAction(Intent.ACTION_USER_PRESENT);
        context.registerReceiver(new BroadcastReceiver(){ public void onReceive(Context c,Intent i){
            boolean present = Intent.ACTION_USER_PRESENT.equals(i.getAction());
            observe(!present && (Intent.ACTION_SCREEN_OFF.equals(i.getAction()) || lockedOrAsleep()), present);
            refresh.run();
        }}, f,null,h,Context.RECEIVER_NOT_EXPORTED);
    }
}
