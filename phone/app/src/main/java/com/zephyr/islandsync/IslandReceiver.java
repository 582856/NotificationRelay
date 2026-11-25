package com.zephyr.islandsync;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;
import com.zephyr.islandsync.IslandPacket;
import com.zephyr.islandsync.IslandSequence;
import com.zephyr.islandsync.IslandTransport;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.json.JSONObject;

public final class IslandReceiver {
    private static final String CHANNEL = "zephyr_island_sync";
    private static final class Peer {
        String session;
        IslandSequence versions;
        final Map<String, String> visible = new LinkedHashMap<>();
        final String tag;
        Object server;
        Peer(String id) throws Exception { tag = "zephyr-island:" + IslandPacket.key(id) + ":"; }
    }

    public static void install(XposedInterface module, Context context, boolean phone) throws Exception {
        ClassLoader loader = context.getClassLoader();
        Class<?> device = loader.loadClass("com.xiaomi.continuity.networking.TrustedDeviceInfo");
        Class<?> server = loader.loadClass("com.xiaomi.dist.notification.trans.NotifTransSvcMessage");
        Class<?> entity = loader.loadClass("com.xiaomi.dist.notification.trans.server.MessageEntity");
        Method type = method(device, "getDeviceType");
        Method id = method(device, "getDeviceId");
        Class<?> networking = loader.loadClass("com.xiaomi.continuity.networking.NetworkingManager");
        Method networkInstance = method(networking, "getInstance", Context.class);
        Method trustedDevices = method(networking, "getTrustedDeviceList");
        Class<?> transportLoader = loader.loadClass("com.xiaomi.dist.notification.trans.NotifTransLoader");
        Method transportInstance = method(transportLoader, "getInstance");
        Method start = method(transportLoader, "start", Context.class);
        Method transServer = method(transportLoader, "getTransServer");
        Method put = method(entity, "put", String.class, Object.class);
        Method publish = method(server, "publish", String.class, entity);
        Method get = method(entity, "get", String.class);
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        if (notifications == null) throw new IllegalStateException("notifications unavailable");
        NotificationChannel channel = new NotificationChannel(CHANNEL, phone ? "平板超级岛同步" : "手机超级岛同步", NotificationManager.IMPORTANCE_DEFAULT);
        channel.setSound(null, null);
        channel.enableVibration(false);
        notifications.createNotificationChannel(channel);
        HandlerThread worker = new HandlerThread("RelayIslandReceiver");
        worker.start();
        Handler handler = new Handler(worker.getLooper());
        Map<String, Peer> peers = new LinkedHashMap<>();
        Runnable renew = new Runnable() {
            @Override public void run() {
                if (!IslandScreen.receiverMayDisplay(context, phone)) return;
                try {
                    Object transport = transportInstance.invoke(null);
                    if (transServer.invoke(transport) == null) start.invoke(transport, context);
                    Object targetServer = transServer.invoke(transport);
                    java.util.Set<String> nearby = new java.util.HashSet<>();
                    Object devices = trustedDevices.invoke(networkInstance.invoke(null, context));
                    if (devices instanceof java.util.List<?> list && targetServer != null) for (Object target : list) {
                        if (!Integer.valueOf(phone ? 2 : 1).equals(type.invoke(target))) continue;
                        String peerId = (String) id.invoke(target);
                        if (peerId == null) continue;
                        nearby.add(peerId);
                        Peer peer = peers.get(peerId);
                        if (peer == null) {
                            if (peers.size() >= 8) continue;
                            peer = new Peer(peerId);
                            peers.put(peerId, peer);
                            Log.i("RelayIslandReceiver", "standard island peer registered");
                        }
                        peer.server = targetServer;
                    }
                    peers.keySet().retainAll(nearby);
                } catch (Throwable error) { peers.clear(); failure(error); }
                for (Map.Entry<String, Peer> entry : peers.entrySet()) {
                    try {
                        // Renew the nonce so a restarted tablet can restart its sequence safely.
                        entry.getValue().session = UUID.randomUUID().toString();
                        entry.getValue().versions = new IslandSequence();
                        Object watch = entity.getConstructor(String.class, String.class).newInstance("zephyr_island", "watch_v1");
                        put.invoke(watch, "lanSources", "v1");
                        put.invoke(watch, "session", entry.getValue().session);
                        publish.invoke(entry.getValue().server, entry.getKey(), watch);
                        Log.i("RelayIslandReceiver", "standard island watch queued");
                    } catch (Throwable error) { failure(error); }
                }
                handler.postDelayed(this, 20000);
            }
        };
        // Discovery runs after Application startup and uses only original trusted nearby peers.
        if (!phone) IslandScreen.listen(context, handler, () -> {
            handler.removeCallbacks(renew);
            if (IslandScreen.receiverMayDisplay(context, false)) handler.post(renew);
            else {
                for (Peer peer : peers.values()) for (String key : peer.visible.keySet()) notifications.cancel(peer.tag + key, 1);
                peers.clear();
            }
        });
        handler.postDelayed(renew, 1000);
        module.hook(method(server, "handleOnNotificationPost", String.class, String.class, entity)).intercept(chain -> {
            Object body = get.invoke(chain.getArg(2), "message");
            if (!(body instanceof Map<?, ?> incoming) || !(IslandPacket.CATEGORY.equals(incoming.get("category"))
                    || IslandPacket.LAN_CATEGORY.equals(incoming.get("category")))) return chain.proceed();
            Log.i("RelayIslandReceiver", "standard island packet received");
            // Bind the embedded identity to the actual trusted transport peer and a phone-created session.
            try {
                String peerId = (String) chain.getArg(0);
                if (!"notifi_trans".equals(chain.getArg(1)) || !peerId.equals(incoming.get("senderDeviceId"))
                        || !"com.milink.service".equals(incoming.get("packageName"))) {
                    Log.i("RelayIslandReceiver", "standard island identity rejected");
                    return null;
                }
                String data = (String) incoming.get("focusParam");
                JSONObject packet = IslandPacket.parse(IslandPacket.transportDecode(data));
                if (!IslandPacket.category(packet.getString("app")).equals(incoming.get("category"))) return null;
                if (!("zephyr-island:" + packet.getString("key")).equals(incoming.get("notificationKey"))) return null;
                handler.post(() -> {
                    try {
                        Peer peer = peers.get(peerId);
                        if (peer == null || peer.session == null || !peer.session.equals(packet.optString("session"))) {
                            Log.i("RelayIslandReceiver", "standard island session rejected");
                            return;
                        }
                        String key = packet.getString("key");
                        long version = packet.getLong("sequence");
                        if (!peer.versions.accept(key, version)) return;
                        String tag = peer.tag + key;
                        if ("remove".equals(packet.getString("op"))) {
                            notifications.cancel(tag, 1);
                            peer.visible.remove(key);
                        } else {
                            if (!IslandScreen.receiverMayDisplay(context, phone)) return;
                            if (!peer.visible.containsKey(key) && peer.visible.size() >= 24) return;
                            android.app.Notification notification = IslandPacket.notification(context, packet, CHANNEL);
                            notifications.notify(tag, 1, notification);
                            String revision = peer.session + ":" + version;
                            peer.visible.put(key, revision);
                            handler.postDelayed(() -> {
                                // System notification timeout is authoritative; keep only bounded local bookkeeping.
                                if (revision.equals(peer.visible.get(key))) peer.visible.remove(key);
                            }, IslandPacket.LEASE_MS);
                        }
                        Log.i("RelayIslandReceiver", "standard island packet applied op=" + packet.getString("op"));
                    } catch (Throwable error) { failure(error); }
                });
            } catch (Throwable error) { failure(error); }
            return null;
        });
        Log.i("RelayIslandReceiver", "standard island ordinary receiver installed");
    }

    private static Method method(Class<?> type, String name, Class<?>... args) throws Exception {
        Method result = type.getDeclaredMethod(name, args);
        result.setAccessible(true);
        return result;
    }

    private static void failure(Throwable error) {
        Throwable cause = error.getCause() == null ? error : error.getCause();
        Log.w("RelayIslandReceiver", "standard island failed: " + cause.getClass().getSimpleName());
        StackTraceElement[] frames = cause.getStackTrace();
        for (int i = 0; i < Math.min(4, frames.length); i++)
            Log.w("RelayIslandReceiver", "standard island frame: " + frames[i].getClassName() + "."
                    + frames[i].getMethodName() + ":" + frames[i].getLineNumber());
    }
}
