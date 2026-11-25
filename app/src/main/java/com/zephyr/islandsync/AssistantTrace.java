package com.zephyr.islandsync;

import android.app.Notification;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;
import android.util.Log;
import java.util.Set;

/** Short, opt-in diagnostic: only fixed stage labels, never notification values or identifiers. */
final class AssistantTrace {
    private static final String TAG = "RelayAiProbe";
    private static final Set<String> SOURCES = Set.of("com.miui.voiceassist", "com.miui.voiceassistProxy",
            "com.miui.voiceassistoverlay", "com.xiaomi.aiservice", "com.xiaomi.aiasst.service",
            "com.xiaomi.aiasst.vision", "com.miui.personalassistant");
    private static final long END = SystemClock.elapsedRealtime() + 15 * 60_000L;
    private static boolean enabled() { return SystemClock.elapsedRealtime() < END && Log.isLoggable(TAG, Log.DEBUG); }
    static void event(String source, String stage) {
        if (enabled() && source != null && SOURCES.contains(source)) Log.i(TAG, stage);
    }
    static void shape(StatusBarNotification sbn, boolean candidate) {
        if (!enabled() || sbn.getUserId() != 0) return;
        String source = sbn.getPackageName(), delegate = sbn.getOpPkg();
        if (!SOURCES.contains(source) && (delegate == null || !SOURCES.contains(delegate))) return;
        Notification n = sbn.getNotification();
        if (n.visibility == Notification.VISIBILITY_SECRET || n.extras == null || n.extras.getBoolean(IslandPacket.IMPORTED)) return;
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        Log.i(TAG, candidate ? "observed standard candidate" : n.extras.containsKey("miui.focus.rv") ? "observed view without standard candidate" : "observed without standard candidate");
    }
}
