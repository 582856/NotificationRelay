package com.zephyr.islandsync;

import android.app.Notification;
import android.os.Bundle;
import android.os.Process;
import android.service.notification.StatusBarNotification;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/** Synthetic packets only; does not register a listener, post notifications or use a network. */
public final class IslandRouteProbe {
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    static IslandTransport.Route route(String category, String payload) throws Exception {
        JSONObject body = new JSONObject().put("category", category).put("focusParam", payload);
        JSONObject envelope = new JSONObject().put("className", "noti_post").put("methodName", "trans")
                .put("data", new JSONObject().put("message", body));
        return IslandTransport.route(envelope.toString().getBytes(StandardCharsets.UTF_8));
    }
    public static void main(String[] args) throws Exception {
        int cases = 0;
        for (String app : new String[]{"com.android.calendar", "com.android.deskclock", "org.example.health", "android",
                "com.sankuai.meituan", "com.sankuai.meituan.takeoutnew", "me.ele", "com.taobao.taobao", "com.jingdong.app.mall", "com.jdd.jdd"}) {
            boolean local = cases++ < 4;
            Notification n = new Notification(); n.extras = new Bundle(); n.extras.putString("miui.focus.param", "{}");
            StatusBarNotification source = new StatusBarNotification(app, app, 1, null, Process.myUid(), 0, 0, n, Process.myUserHandle(), 0);
            check(IslandPacket.candidate(source)); n.visibility = Notification.VISIBILITY_SECRET; check(!IslandPacket.candidate(source));
            n.visibility = Notification.VISIBILITY_PRIVATE; n.extras.putBoolean(IslandPacket.IMPORTED, true); check(!IslandPacket.candidate(source));
            n.extras.clear(); check(!IslandPacket.candidate(source));
            for (String op : new String[]{"upsert", "remove"}) {
                JSONObject packet = new JSONObject().put("key", "0".repeat(64)).put("op", op).put("app", app);
                String wire = IslandPacket.transportEncode(packet.toString());
                check(route(IslandPacket.category(app), wire) == (local ? IslandTransport.Route.LAN_ONLY : IslandTransport.Route.LAN_THEN_REMOTE));
                if (local) check(route(IslandPacket.CATEGORY, wire) == IslandTransport.Route.LAN_ONLY);
            }
        }
        check(route(IslandPacket.CATEGORY, "invalid") == IslandTransport.Route.LAN_ONLY);
        check(route("ordinary", "") == IslandTransport.Route.OTHER);
        System.out.println("PASS synthetic capture and content routing: " + cases + " sources, upsert/remove");
    }
}
