package com.zephyr.islandsync;

import android.app.Notification;
import android.content.Context;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/** Portable standard-template data; images, local intents, RemoteViews and URIs never cross devices. */
public final class IslandPacket {
    public static final String CATEGORY = "zephyr.island.v1";
    public static final String LAN_CATEGORY = "zephyr.island.lan.v1";
    public static final String IMPORTED = "zephyr.island.imported";
    public static final String EVENT = "com.zephyr.notificationrelay.ISLAND_EVENT";
    public static final String QUERY = "com.zephyr.notificationrelay.ISLAND_QUERY";
    public static final int MAX_PACKET = 131072;
    public static final int MAX_IMAGES = 12;
    public static final long LEASE_MS = 60000;
    private static final Set<String> CLOUD_APPS = Set.of("com.sankuai.meituan", "com.sankuai.meituan.takeoutnew",
            "me.ele", "com.taobao.taobao", "com.jingdong.app.mall", "com.jdd.jdd"); // Clock remains enabled in this experimental build for controlled tests.

    private IslandPacket() {}

    public static String category(String source) {
        return CLOUD_APPS.contains(source) ? CATEGORY : LAN_CATEGORY;
    }

    public static boolean candidate(StatusBarNotification sbn) {
        Notification n = sbn.getNotification();
        return !("com.milink.service".equals(sbn.getPackageName()) && "hyperOs_msg".equals(n.extras.getString("hyperOs.category")))
                && sbn.getUserId() == 0 && !n.extras.getBoolean(IMPORTED)
                && n.visibility != Notification.VISIBILITY_SECRET && (n.flags & Notification.FLAG_GROUP_SUMMARY) == 0
                && !n.extras.getString("miui.focus.param", "").isEmpty();
    }

    public static String sourceApp(StatusBarNotification sbn) {
        Notification n = sbn.getNotification();
        if ("com.milink.service".equals(sbn.getPackageName()) && "hyperOs_msg".equals(n.extras.getString("hyperOs.category")))
            return n.extras.getString("hyperOs.packageName", sbn.getPackageName());
        return sbn.getPackageName();
    }

    public static String key(String value) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        StringBuilder result = new StringBuilder();
        for (byte b : digest) result.append(String.format(Locale.ROOT, "%02x", b & 255));
        return result.toString();
    }

    public static JSONObject capture(Context context, StatusBarNotification sbn) throws Exception {
        Notification n = sbn.getNotification();
        if (!candidate(sbn)) return null;
        String param = n.extras.getString("miui.focus.param", "");
        if (param.isEmpty() || param.length() > 32768) return null;
        JSONObject focus = new JSONObject(param);
        int protocol = focus.optInt("protocol", 1);
        if (protocol < 1 || protocol > 3) return null;
        JSONObject result = new JSONObject().put("key", key(sbn.getKey())).put("app", sourceApp(sbn));
        if (focus.optBoolean("cancel")) return result.put("op", "remove");
        result.put("op", "upsert").put("focus", sanitize(focus, 0));
        result.put("title", text(n.extras.getCharSequence(Notification.EXTRA_TITLE)));
        result.put("text", text(n.extras.getCharSequence(Notification.EXTRA_TEXT)));
        result.put("when", n.when);
        JSONArray imageKeys = new JSONArray();
        Bundle pics = n.extras.getBundle("miui.focus.pics");
        if (pics != null) {
            if (pics.size() > MAX_IMAGES) return null;
            for (String name : pics.keySet()) {
                if (name.length() > 128) return null;
                imageKeys.put(name);
            }
        }
        result.put("imageKeys", imageKeys);
        return result.toString().getBytes(StandardCharsets.UTF_8).length <= MAX_PACKET - 1024 ? result : null;
    }

    public static JSONObject parse(String data) throws Exception {
        if (data == null || data.length() > MAX_PACKET
                || data.getBytes(StandardCharsets.UTF_8).length > MAX_PACKET) throw new IllegalArgumentException("packet size");
        JSONObject packet = new JSONObject(data);
        if (!packet.optString("key").matches("[a-f0-9]{64}")) throw new IllegalArgumentException("key");
        String op = packet.optString("op");
        if (!"upsert".equals(op) && !"remove".equals(op)) throw new IllegalArgumentException("operation");
        if (!"android".equals(packet.optString("app")) && !packet.optString("app").matches("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+"))
            throw new IllegalArgumentException("application");
        if (packet.has("images") || packet.has("icon")) throw new IllegalArgumentException("image payload");
        return packet;
    }

    public static String transportEncode(String data) throws Exception {
        parse(data);
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        try (java.util.zip.GZIPOutputStream gzip = new java.util.zip.GZIPOutputStream(output)) {
            gzip.write(data.getBytes(StandardCharsets.UTF_8));
        }
        return "gzip1:" + android.util.Base64.encodeToString(output.toByteArray(), android.util.Base64.NO_WRAP);
    }

    public static String transportDecode(String data) throws Exception {
        if (data == null || data.length() > MAX_PACKET * 2) throw new IllegalArgumentException("transport size");
        if (!data.startsWith("gzip1:")) return data;
        byte[] compressed = android.util.Base64.decode(data.substring(6), android.util.Base64.NO_WRAP);
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        try (java.util.zip.GZIPInputStream gzip = new java.util.zip.GZIPInputStream(new java.io.ByteArrayInputStream(compressed))) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = gzip.read(buffer)) != -1) {
                if (output.size() + count > MAX_PACKET) throw new IllegalArgumentException("transport size");
                output.write(buffer, 0, count);
            }
        }
        return output.toString(StandardCharsets.UTF_8);
    }

    public static Notification notification(Context context, JSONObject packet, String channel) throws Exception {
        JSONObject focus = packet.getJSONObject("focus");
        int protocol = focus.optInt("protocol", 1);
        if (protocol < 1 || protocol > 3) throw new IllegalArgumentException("protocol");
        Bundle extras = new Bundle();
        extras.putBoolean(IMPORTED, true);
        extras.putString("miui.focus.param", sanitize(focus, 0).toString());
        Bundle pics = new Bundle();
        Icon localIcon = Icon.createWithResource("android", android.R.drawable.stat_notify_more);
        try {
            String app = packet.getString("app");
            android.content.pm.ApplicationInfo info = context.getPackageManager().getApplicationInfo(app, 0);
            if (info.icon != 0) localIcon = Icon.createWithResource(app, info.icon);
            extras.putCharSequence("android.substName", context.getPackageManager().getApplicationLabel(info));
        } catch (android.content.pm.PackageManager.NameNotFoundException ignored) { }
        JSONArray imageKeys = packet.optJSONArray("imageKeys");
        if (imageKeys != null) {
            if (imageKeys.length() > MAX_IMAGES) throw new IllegalArgumentException("images");
            for (int i = 0; i < imageKeys.length(); i++) {
                String name = imageKeys.getString(i);
                if (name.length() > 128) throw new IllegalArgumentException("image name");
                pics.putParcelable(name, localIcon);
            }
        }
        extras.putBundle("miui.focus.pics", pics);
        Notification.Builder builder = new Notification.Builder(context, channel)
                .setSmallIcon(localIcon)
                .setContentTitle(text(packet.optString("title")))
                .setContentText(text(packet.optString("text")))
                .setWhen(packet.optLong("when"))
                .setOnlyAlertOnce(true).setTimeoutAfter(LEASE_MS)
                .setVisibility(Notification.VISIBILITY_PRIVATE).addExtras(extras);
        return builder.build();
    }

    private static String text(CharSequence value) {
        String text = value == null ? "" : value.toString();
        return text.length() > 2048 ? text.substring(0, 2048) : text;
    }

    private static Object sanitize(Object value, int depth) throws Exception {
        if (depth > 16) throw new IllegalArgumentException("nesting");
        if (value instanceof JSONObject source) {
            JSONObject result = new JSONObject();
            Iterator<String> keys = source.keys();
            while (keys.hasNext()) {
                String name = keys.next();
                String lower = name.toLowerCase(Locale.ROOT);
                if (lower.contains("intent") || lower.contains("action") || lower.contains("callback")
                        || lower.contains("uri") || lower.contains("url")) continue;
                result.put(name, sanitize(source.get(name), depth + 1));
            }
            return result;
        }
        if (value instanceof JSONArray source) {
            JSONArray result = new JSONArray();
            for (int i = 0; i < source.length(); i++) result.put(sanitize(source.get(i), depth + 1));
            return result;
        }
        if (value instanceof String string) {
            if (string.length() > 32768) throw new IllegalArgumentException("string size");
            if (string.matches("(?is)^(?:content|file|android.resource|https?|intent|tel|sms):.*")) return JSONObject.NULL;
        }
        return value;
    }

}
