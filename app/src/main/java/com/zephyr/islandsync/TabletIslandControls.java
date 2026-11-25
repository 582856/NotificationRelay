package com.zephyr.islandsync;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import org.json.JSONArray;
import org.json.JSONObject;

final class TabletIslandControls {
    static Notification decorate(Context c, Notification n, JSONObject packet, String command, String tag, String key, String token) throws Exception {
        n.extras.putString("zephyr.key",key); n.extras.putString("zephyr.token",token);
        n.extras.putBoolean("zephyr.dismiss",packet.optBoolean("dismissible"));
        JSONArray labels=packet.optJSONArray("buttons");
        if(labels==null || labels.length()==0) return n;
        Notification.Builder builder=Notification.Builder.recoverBuilder(c,n);
        Bundle actions=new Bundle(); JSONArray rows=new JSONArray();
        JSONObject focus=new JSONObject(n.extras.getString("miui.focus.param"));
        for(int i=0;i<Math.min(3,labels.length());i++) {
            String label=labels.optString(i); if(label.isBlank() || label.length()>64) continue;
            String name="miui.focus.action_relay_"+i;
            Intent click=new Intent(command).setPackage(c.getPackageName()).setIdentifier(tag+":"+token+":"+i)
                    .putExtra("key",key).putExtra("tag",tag).putExtra("token",token).putExtra("slot",i);
            PendingIntent pi=PendingIntent.getBroadcast(c,0,click,PendingIntent.FLAG_IMMUTABLE);
            Notification.Action a=new Notification.Action.Builder((Icon)null,label,pi).build();
            builder.addAction(a); actions.putParcelable(name,a);
            rows.put(new JSONObject().put("type",2).put("actionTitle",label).put("action",name));
        }
        JSONObject params=focus.optJSONObject("param_v2"); if(params!=null) params.put("actions",rows);
        Bundle extras=new Bundle(); extras.putBundle("miui.focus.actions",actions);
        extras.putString("miui.focus.param",focus.toString());
        return builder.addExtras(extras).build();
    }
}
