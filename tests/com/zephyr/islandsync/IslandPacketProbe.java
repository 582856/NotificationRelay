package com.zephyr.islandsync;

import android.app.Notification;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import android.os.Looper;
import android.os.Process;
import android.os.UserHandle;
import android.service.notification.StatusBarNotification;
import org.json.JSONObject;

/** Uses generated data only; it never posts a notification or inspects active notifications. */
public final class IslandPacketProbe {
    public static void main(String[] args) throws Exception {
        Looper.prepareMainLooper();
        Class<?> activityThread = Class.forName("android.app.ActivityThread");
        Object thread = activityThread.getMethod("systemMain").invoke(null);
        Context context = (Context) activityThread.getMethod("getSystemContext").invoke(thread);
        Bitmap image = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888);
        image.eraseColor(Color.BLUE);
        JSONObject focus = new JSONObject("{\"protocol\":1,\"business\":\"screen_mirroring\",\"updatable\":true,"
                + "\"intent\":\"intent:forbidden\",\"param_island\":{\"islandProperty\":1,"
                + "\"bigIslandArea\":{\"imageTextInfoRight\":{\"type\":2,\"textInfo\":{\"title\":\"Synthetic probe\"}}}}}");
        Bundle extras = new Bundle();
        extras.putString("miui.focus.param", focus.toString());
        Bundle pics = new Bundle();
        pics.putParcelable("probe_icon", Icon.createWithBitmap(image));
        extras.putBundle("miui.focus.pics", pics);
        Notification source = new Notification.Builder(context, "probe").setSmallIcon(Icon.createWithBitmap(image))
                .setContentTitle("Synthetic probe").setContentText("Generated test data").addExtras(extras).build();
        StatusBarNotification sbn = new StatusBarNotification("com.android.deskclock", "com.android.deskclock", 1, "probe",
                Process.myUid(), Process.myPid(), 0, source, Process.myUserHandle(), System.currentTimeMillis());
        JSONObject packet = IslandPacket.capture(context, sbn);
        check(packet != null && "upsert".equals(packet.getString("op")), "capture standard template");
        source.extras.putString("miui.focus.rv", "synthetic generated-view marker");
        check(IslandPacket.capture(context, sbn) != null, "generated view extras do not hide standard parameters");
        check(!packet.getJSONObject("focus").has("intent"), "local intent excluded");
        check(!packet.has("images") && !packet.has("icon"), "image data is never transmitted");
        check(packet.toString().equals(IslandPacket.transportDecode(IslandPacket.transportEncode(packet.toString()))),
                "bounded compressed transport roundtrip");
        check(packet.toString().equals(IslandPacket.transportDecode(packet.toString())), "plain transport compatibility");
        check("probe_icon".equals(packet.getJSONArray("imageKeys").getString(0)), "only template image key transmitted");
        Notification restored = IslandPacket.notification(context, IslandPacket.parse(packet.toString()), "probe");
        check(restored.extras.getBoolean(IslandPacket.IMPORTED), "loop prevention");
        check("Synthetic probe".contentEquals(restored.extras.getCharSequence(Notification.EXTRA_TITLE)), "title roundtrip");
        Icon localIcon = restored.extras.getBundle("miui.focus.pics").getParcelable("probe_icon", Icon.class);
        check(localIcon != null && localIcon.getType() == Icon.TYPE_RESOURCE, "image resolved from local package resources");
        Bitmap detailed = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
        int[] pixels = new int[256 * 256];
        java.util.Random random = new java.util.Random(17);
        for (int i = 0; i < pixels.length; i++) pixels[i] = random.nextInt();
        detailed.setPixels(pixels, 0, 256, 0, 0, 256, 256);
        pics.putParcelable("probe_icon", Icon.createWithBitmap(detailed));
        source.extras.putBundle("miui.focus.pics", pics);
        JSONObject detailedPacket = IslandPacket.capture(context, sbn);
        check(detailedPacket != null, "detailed source artwork cannot drop the island");
        check(!detailedPacket.has("images") && !detailedPacket.has("icon"), "detailed artwork omitted from wire");
        IslandPacket.notification(context, IslandPacket.parse(detailedPacket.toString()), "probe");
        check(!IslandPacket.candidate(new StatusBarNotification("com.android.deskclock", "com.android.deskclock", 2, "import",
                Process.myUid(), Process.myPid(), 0, restored, Process.myUserHandle(), System.currentTimeMillis())), "import not retransmitted");
        source.visibility = Notification.VISIBILITY_SECRET;
        check(IslandPacket.capture(context, sbn) == null, "secret notification excluded");
        source.visibility = Notification.VISIBILITY_PRIVATE;
        source.extras.putString("miui.focus.param", "{\"protocol\":1,\"cancel\":true}");
        check("remove".equals(IslandPacket.capture(context, sbn).getString("op")), "source cancellation");
        boolean rejected = false;
        try { IslandPacket.parse("x".repeat(IslandPacket.MAX_PACKET + 1)); }
        catch (IllegalArgumentException expected) { rejected = true; }
        check(rejected, "oversized input rejected");
        if (args.length > 0 && "transport".equals(args[0])) transport(packet.toString());
        System.out.println("RESULT=success");
        System.exit(0);
    }
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static void transport(String payload) throws Exception {
        Class<?> builderType = Class.forName("com.xiaomi.dist.notification.common.data.NotificationMessage$Builder");
        Object builder = builderType.getConstructor().newInstance();
        for (String[] field : new String[][] { { "setTitle", "Synthetic probe" }, { "setContent", "Generated" },
                { "setSenderDeviceId", "synthetic-tablet" }, { "setTargetDeviceId", "synthetic-phone" },
                { "setPackageName", "com.milink.service" }, { "setDeviceName", "Synthetic" },
                { "setNotificationKey", "probe" }, { "setCategory", IslandPacket.CATEGORY }, { "setFocusParam", payload } })
            builderType.getMethod(field[0], String.class).invoke(builder, field[1]);
        builderType.getMethod("setNotificationId", int.class).invoke(builder, 1);
        builderType.getMethod("setTimestamp", long.class).invoke(builder, 123L);
        Object message = builderType.getMethod("build").invoke(builder);
        Class<?> entityType = Class.forName("com.xiaomi.dist.notification.trans.server.MessageEntity");
        Object entity = entityType.getConstructor(String.class, String.class).newInstance("noti_post", "trans");
        entityType.getMethod("put", String.class, Object.class).invoke(entity, "message", message);
        Class<?> gsonType = Class.forName("com.google.gson.Gson");
        Class<?> gsonBuilderType = Class.forName("com.google.gson.GsonBuilder");
        Object gsonBuilder = gsonBuilderType.getConstructor().newInstance();
        gsonBuilderType.getMethod("excludeFieldsWithoutExposeAnnotation").invoke(gsonBuilder);
        Object gson = gsonBuilderType.getMethod("create").invoke(gsonBuilder);
        String json = (String) gsonType.getMethod("toJson", Object.class).invoke(gson, entity);
        check("noti_post".equals(new JSONObject(json).optString("className")), "wire includes dispatch class");
        check("trans".equals(new JSONObject(json).optString("methodName")), "wire includes dispatch method");
        Object parsed = gsonType.getMethod("fromJson", String.class, Class.class).invoke(gson, json, entityType);
        check("noti_post".equals(entityType.getMethod("getClassName").invoke(parsed)), "actual transport restores dispatch class");
        java.util.Map<?, ?> map = (java.util.Map<?, ?>) entityType.getMethod("get", String.class).invoke(parsed, "message");
        check(map != null && IslandPacket.CATEGORY.equals(map.get("category")), "actual transport exposes category");
        check(payload.equals(map.get("focusParam")), "actual transport exposes focus parameters");
        Object restoredBuilder = builderType.getConstructor().newInstance();
        builderType.getMethod("setNotificationMessage", java.util.Map.class).invoke(restoredBuilder, map);
        Object restored = builderType.getMethod("build").invoke(restoredBuilder);
        check(payload.equals(restored.getClass().getMethod("getFocusParam").invoke(restored)), "original MiLink wire roundtrip");
    }
}
