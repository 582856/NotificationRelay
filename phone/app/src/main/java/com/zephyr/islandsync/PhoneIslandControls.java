package com.zephyr.islandsync;

import android.app.Notification;
import android.app.PendingIntent;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.ArrayList;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONObject;

/** The executable objects stay on their originating phone. */
final class PhoneIslandControls {
    final String token = UUID.randomUUID().toString(), rawKey;
    final long posted;
    final boolean dismiss;
    final ArrayList<Notification.Action> actions = new ArrayList<>();
    final JSONArray labels = new JSONArray();
    int used;
    PhoneIslandControls(StatusBarNotification n) throws Exception {
        rawKey = n.getKey(); posted = n.getPostTime(); dismiss = n.isClearable();
        Notification item = n.getNotification();
        Bundle bundle = item.extras.getBundle("miui.focus.actions");
        JSONObject params = new JSONObject(item.extras.getString("miui.focus.param", "{}")).optJSONObject("param_v2");
        JSONArray listed = params == null ? null : params.optJSONArray("actions");
        if (bundle != null && listed != null) for (int i=0;i<Math.min(16,listed.length());i++) {
            JSONObject j=listed.optJSONObject(i); if(j==null || !j.has("action")) continue;
            add(n, bundle.getParcelable(j.optString("action"), Notification.Action.class), j.optString("actionTitle"));
        }
        if (item.actions != null) for (Notification.Action a : item.actions) add(n,a,"");
    }
    private void add(StatusBarNotification n, Notification.Action a, String label) {
        if (a==null || actions.size()>=3 || a.actionIntent==null || a.isAuthenticationRequired() || a.getRemoteInputs()!=null || a.getDataOnlyRemoteInputs()!=null) return;
        PendingIntent pi=a.actionIntent;
        if (!pi.isImmutable() || !(pi.isBroadcast() || pi.isService() || pi.isForegroundService()) || !n.getUser().equals(pi.getCreatorUserHandle()) || !n.getPackageName().equals(pi.getCreatorPackage())) return;
        for(Notification.Action prev : actions) if(prev.actionIntent.equals(pi)) return;
        if(label.isBlank() && a.title!=null) label=a.title.toString();
        if(label.isBlank()) return;
        actions.add(a); labels.put(label.substring(0,Math.min(64,label.length())));
    }
    void attach(JSONObject j) throws Exception {
        if(dismiss || !actions.isEmpty()) j.put("control",token).put("dismissible",dismiss).put("buttons",labels);
    }
    void apply(NotificationListenerService service, int slot) throws Exception {
        if(service==null) return;
        StatusBarNotification[] found=service.getActiveNotifications(new String[]{rawKey});
        if(found==null || found.length!=1 || found[0].getPostTime()!=posted || !IslandPacket.candidate(found[0])) return;
        if(slot==-1 && dismiss && found[0].isClearable()) { service.cancelNotification(rawKey); return; }
        if(slot<0 || slot>=actions.size() || (used & (1<<slot))!=0) return;
        PhoneIslandControls live=new PhoneIslandControls(found[0]);
        if(slot>=live.actions.size() || !live.actions.get(slot).actionIntent.equals(actions.get(slot).actionIntent)) return;
        used |= 1<<slot;
        live.actions.get(slot).actionIntent.send();
    }
}
