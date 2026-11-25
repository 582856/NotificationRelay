package com.zephyr.notificationrelay;

import android.content.Context;
import android.database.ContentObserver;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;

public final class IslandPreferences {
    static final String SEND = "send", RECEIVE = "receive";
    static final Uri URI = Uri.parse("content://com.zephyr.notificationrelay.apps/island_settings");
    static boolean read(Context context, String key) {
        return context.getSharedPreferences("island_settings", Context.MODE_PRIVATE).getBoolean(key, true);
    }
    static void write(Context context, String key, boolean value) {
        context.getSharedPreferences("island_settings", Context.MODE_PRIVATE).edit().putBoolean(key, value).apply();
        context.getContentResolver().notifyChange(URI, null);
    }
    static Bundle snapshot(Context context) {
        Bundle result = new Bundle();
        result.putBoolean(SEND, read(context, SEND));
        result.putBoolean(RECEIVE, read(context, RECEIVE));
        return result;
    }
    public static void observe(Context context, Handler worker, boolean sending, java.util.function.Consumer<Boolean> changed) {
        String key = sending ? SEND : RECEIVE;
        class Watch extends ContentObserver implements Runnable {
            boolean registered;
            Boolean previous;
            Watch() { super(worker); }
            @Override public void onChange(boolean selfChange) { run(); }
            @Override public void run() {
                worker.removeCallbacks(this);
                try {
                    if (!registered) {
                        context.getContentResolver().registerContentObserver(URI, false, this);
                        registered = true;
                    }
                    Bundle values = context.getContentResolver().call(URI, "readIslandSettings", null, null);
                    if (values == null || !values.containsKey(key)) throw new IllegalStateException();
                    boolean enabled = values.getBoolean(key);
                    if (previous == null || previous != enabled) {
                        changed.accept(enabled);
                        previous = enabled;
                        android.util.Log.i("RelayIslandSettings", key + "=" + enabled);
                    }
                } catch (RuntimeException unavailable) { worker.postDelayed(this, 5000); }
            }
        }
        worker.post(new Watch());
    }
}
