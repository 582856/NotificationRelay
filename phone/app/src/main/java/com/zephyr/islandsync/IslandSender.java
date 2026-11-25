package com.zephyr.islandsync;

import android.app.BroadcastOptions;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;
import com.zephyr.islandsync.IslandPacket;
import com.zephyr.islandsync.IslandTransport;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;
import org.json.JSONObject;

public final class IslandSender {
    private static final String MILINK = "com.milink.service";
    private static final String SYSTEM_UI = "com.android.systemui";
    private record Watch(String session, long seen, boolean acceptsLan, Map<String,String> grants) {}

    public static void install(XposedInterface module, Context context, boolean systemUi, boolean phone) throws Exception {
        HandlerThread worker = new HandlerThread("RelayIslandSender");
        worker.start();
        Handler handler = new Handler(worker.getLooper());
        if (systemUi) capture(module, context, handler, phone);
        else transport(module, context, handler, phone);
    }

    private static void capture(XposedInterface module, Context context, Handler handler, boolean phone) throws Exception {
        Class<?> listener = context.getClassLoader().loadClass("com.android.systemui.statusbar.notification.MiuiNotificationListener");
        Class<?> ranking = NotificationListenerService.RankingMap.class;
        Method posted = method(listener, "onNotificationPosted", StatusBarNotification.class, ranking);
        Method removed = method(listener, "onNotificationRemoved", StatusBarNotification.class, ranking, int.class);
        Method connected = method(listener, "onListenerConnected");
        Map<String, String> active = new LinkedHashMap<>();
        Map<String, String> advertised = new LinkedHashMap<>();
        UnlockGrace grace = new UnlockGrace(context);
        Map<String, PhoneIslandControls> controls = new LinkedHashMap<>();
        class Publish {
            void packet(String data) { packet(data, "template ended"); }
            void packet(String data, String cause) {
                try {
                    JSONObject packet = IslandPacket.parse(data);
                    String key = packet.getString("key");
                    if ("remove".equals(packet.getString("op"))) {
                        if (advertised.remove(key) == null) return;
                        Log.i("RelayIslandSender", "standard island withdrawal: " + cause);
                    } else {
                        if (phone && !UnlockWindow.mayPublish(IslandScreen.sourceMaySend(context, true),
                                grace.mayRetain(), advertised.containsKey(key))) return;
                        advertised.put(key, packet.getString("app"));
                    }
                    event(context, data);
                } catch (Exception e) { failure(e); }
            }
            void reconcile() {
                if (!phone || grace.mayRetain()) {
                    for (String data : active.values()) packet(data);
                } else {
                    for (Map.Entry<String,String> item : new LinkedHashMap<>(advertised).entrySet()) {
                        try { packet(new JSONObject().put("op", "remove").put("key", item.getKey()).put("app", item.getValue()).toString(), "unlock deadline"); }
                        catch (Exception e) { failure(e); }
                    }
                }
            }
        }
        Publish publish = new Publish();
        if (phone) grace.listen(handler, publish::reconcile);
        Map<String, Runnable> pending = new LinkedHashMap<>();
        NotificationListenerService[] service = new NotificationListenerService[1];
        java.util.function.Consumer<StatusBarNotification> post = sbn -> {
            if (sbn == null) return;
            // Never retain framework-owned notifications after returning to SystemUI.
            StatusBarNotification copy = IslandPacket.candidate(sbn) ? sbn.clone() : null;
            AssistantTrace.shape(sbn, copy != null);
            String rawKey = sbn.getKey();
            String sourceApp = IslandPacket.sourceApp(sbn);
            handler.post(() -> {
                try {
                    JSONObject packet = copy == null ? null : IslandPacket.capture(context, copy);
                    if (copy != null) AssistantTrace.event(sourceApp, packet == null ? "template skipped" : "template captured");
                    String key = IslandPacket.key(rawKey);
                    if (packet == null && !active.containsKey(key)) return;
                    if (packet == null) packet = new JSONObject().put("op", "remove").put("key", key).put("app", sourceApp);
                    if ("remove".equals(packet.optString("op"))) controls.remove(key);
                    else if (phone && (active.containsKey(key) || active.size()<24)) {
                        controls.remove(key);
                        try {
                            PhoneIslandControls binding = new PhoneIslandControls(copy);
                            binding.attach(packet); controls.put(key,binding);
                        } catch (RuntimeException ignored) { } catch (org.json.JSONException ignored) { }
                    }
                    String data = packet.toString();
                    if ("remove".equals(packet.getString("op"))) active.remove(key);
                    else {
                        if (!active.containsKey(key) && active.size() >= 24) return;
                        active.put(key, data);
                        Log.i("RelayIslandSender", "standard island source captured");
                    }
                    Runnable old = pending.remove(key);
                    if (old != null) handler.removeCallbacks(old);
                    Runnable send = () -> { pending.remove(key); publish.packet(data); };
                    pending.put(key, send);
                    handler.postDelayed(send, 250);
                } catch (Throwable error) { failure(error); }
            });
        };
        module.hook(posted).intercept(chain -> {
            Object result = chain.proceed();
            try {
                service[0] = (NotificationListenerService) chain.getThisObject();
                post.accept((StatusBarNotification) chain.getArg(0));
            } catch (Throwable error) { failure(error); }
            return result;
        });
        module.hook(removed).intercept(chain -> {
            Object result = chain.proceed();
            StatusBarNotification sbn = (StatusBarNotification) chain.getArg(0);
            handler.post(() -> {
                try {
                    String key = IslandPacket.key(sbn.getKey());
                    controls.remove(key);
                    Runnable old = pending.remove(key);
                    if (old != null) handler.removeCallbacks(old);
                    if (active.remove(key) != null || advertised.containsKey(key)) publish.packet(new JSONObject().put("op", "remove")
                            .put("key", key).put("app", IslandPacket.sourceApp(sbn)).toString(), "source removed");
                } catch (Throwable error) { failure(error); }
            });
            return result;
        });
        module.hook(connected).intercept(chain -> {
            Object result = chain.proceed();
            try {
                service[0] = (NotificationListenerService) chain.getThisObject();
                StatusBarNotification[] notifications = service[0].getActiveNotifications();
                if (notifications != null) for (StatusBarNotification sbn : notifications) post.accept(sbn);
            } catch (Throwable error) { failure(error); }
            return result;
        });
        int milinkUid = context.getPackageManager().getPackageUid(MILINK, 0);
        context.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context unused, Intent intent) {
                if (getSentFromUid() != milinkUid) return;
                publish.reconcile();
            }
        }, new IntentFilter(IslandPacket.QUERY), null, handler, Context.RECEIVER_EXPORTED);
        if (phone) context.registerReceiver(new BroadcastReceiver(){
            public void onReceive(Context c, Intent i) {
                if(getSentFromUid()!=milinkUid || !grace.mayRetain()) return;
                String key=i.getStringExtra("key"); PhoneIslandControls b=controls.get(key);
                if(b==null || !advertised.containsKey(key) || !b.token.equals(i.getStringExtra("token"))) return;
                try { b.apply(service[0],i.getIntExtra("slot",-2)); } catch(Exception e){failure(e);}
            }
        },new IntentFilter(IslandPacket.EVENT+".CONTROL"),null,handler,Context.RECEIVER_EXPORTED);
        Log.i("RelayIslandSender", "standard island capture hooks installed");
    }

    private static void event(Context context, String data) {
        context.sendBroadcast(new Intent(IslandPacket.EVENT).setPackage(MILINK).putExtra("packet", data), null,
                BroadcastOptions.makeBasic().setShareIdentityEnabled(true).toBundle());
    }

    private static void transport(XposedInterface module, Context context, Handler handler, boolean phone) throws Exception {
        IslandTransport.install(module, context, handler, "RelayIslandSender");
        ClassLoader loader = context.getClassLoader();
        Class<?> server = loader.loadClass("com.xiaomi.dist.notification.trans.NotifTransSvcMessage");
        Class<?> entity = loader.loadClass("com.xiaomi.dist.notification.trans.server.MessageEntity");
        Class<?> builderClass = loader.loadClass("com.xiaomi.dist.notification.common.data.NotificationMessage$Builder");
        Class<?> message = loader.loadClass("com.xiaomi.dist.notification.common.data.NotificationMessage");
        Class<?> managerClass = loader.loadClass("com.xiaomi.dist.notification.listener.trans.NotifTransManager");
        Class<?> network = loader.loadClass("com.xiaomi.continuity.networking.NetworkingManager");
        // Application.attach has not published the application context yet; resolve the manager only for live traffic.
        Method networking = method(network, "getInstance", Context.class);
        Method localDevice = method(network, "getLocalDeviceInfo");
        Class<?> trusted = loader.loadClass("com.xiaomi.continuity.networking.TrustedDeviceInfo");
        Method deviceId = method(trusted, "getDeviceId");
        Method deviceType = method(trusted, "getDeviceType");
        Method trustedDevice = method(network, "getTrustedDeviceInfo", String.class);
        Method className = method(entity, "getClassName");
        Method methodName = method(entity, "getMethodName");
        Method get = method(entity, "get", String.class);
        Method send = method(managerClass, "transNotification", String.class, message);
        Map<String, Watch> watchers = new LinkedHashMap<>();
        Object[] manager = new Object[1];
        long[] sequence = { 0 };
        class Sender {
            void send(String peer, Watch watch, String data) {
                try {
                    JSONObject packet = IslandPacket.parse(data);
                    // SystemUI owns the lock timer and emits the corresponding withdrawal.
                    String key = packet.getString("key");
                    boolean upsert = "upsert".equals(packet.getString("op"));
                    // A newly subscribing tablet must not inherit another tablet's lock-screen eligibility.
                    if (phone && upsert && !UnlockWindow.mayPublish(IslandScreen.sourceMaySend(context, true),
                            true, watch.grants().containsKey(key))) return;
                    String category = IslandPacket.category(packet.getString("app"));
                    if (IslandPacket.LAN_CATEGORY.equals(category) && !watch.acceptsLan()) return;
                    packet.put("session", watch.session()).put("sequence", ++sequence[0]);
                    Object local = localDevice.invoke(networking.invoke(null, context));
                    if (local == null) return;
                    Object builder = builderClass.getConstructor().newInstance();
                    for (String[] field : new String[][] {
                            { "setTitle", phone ? "手机超级岛" : "平板超级岛" }, { "setContent", "动态内容" },
                            { "setSenderDeviceId", (String) deviceId.invoke(local) }, { "setTargetDeviceId", peer },
                            { "setPackageName", MILINK }, { "setDeviceName", phone ? "手机" : "平板" },
                            { "setNotificationKey", "zephyr-island:" + packet.getString("key") },
                            { "setCategory", category }, { "setFocusParam", IslandPacket.transportEncode(packet.toString()) } })
                        method(builderClass, field[0], String.class).invoke(builder, field[1]);
                    method(builderClass, "setNotificationId", int.class).invoke(builder, packet.getString("key").hashCode());
                    method(builderClass, "setTimestamp", long.class).invoke(builder, System.currentTimeMillis());
                    if (manager[0] == null) manager[0] = managerClass.getConstructor(Context.class).newInstance(context);
                    if (!upsert) watch.grants().remove(key);
                    send.invoke(manager[0], peer, method(builderClass, "build").invoke(builder));
                    // An empty grant records a sent island without enabling any remote controls.
                    if (upsert) {
                        if (!watch.grants().containsKey(key) && watch.grants().size() >= 24)
                            watch.grants().remove(watch.grants().keySet().iterator().next());
                        watch.grants().put(key, packet.has("control") ? category+":"+packet.getString("control") : "");
                    }
                    AssistantTrace.event(packet.getString("app"), "remove".equals(packet.getString("op")) ? "remove queued" : "upsert queued");
                    Log.i("RelayIslandSender", "standard island packet queued");
                } catch (Throwable error) { failure(error); }
            }
        }
        Sender sender = new Sender();
        module.hook(method(server, "handleOnClientSubscribe", String.class, String.class, entity)).intercept(chain -> {
            Object incoming = chain.getArg(2);
            if (!"zephyr_island".equals(className.invoke(incoming))) return chain.proceed();
            try {
                if (!"notifi_trans".equals(chain.getArg(1))) return null;
                boolean deliveryCommand="control_delivery_v1".equals(methodName.invoke(incoming));
                if(phone && (deliveryCommand || "control_v1".equals(methodName.invoke(incoming)))) {
                    String peer=(String)chain.getArg(0);
                    Object session=get.invoke(incoming,"session"), key=get.invoke(incoming,"key"), token=get.invoke(incoming,"token"), slot=get.invoke(incoming,"slot");
                    Object trustedPeer=trustedDevice.invoke(networking.invoke(null, context),peer);
                    if(trustedPeer==null || !Integer.valueOf(2).equals(deviceType.invoke(trustedPeer)) || !(key instanceof String k) || !(token instanceof String cap) || !(slot instanceof String index) || !index.matches("-1|[012]")) return null;
                    handler.post(()->{
                        Watch w=watchers.get(peer);
                        if(w==null || SystemClock.elapsedRealtime()-w.seen()>=IslandPacket.LEASE_MS || !w.session().equals(session) || !((deliveryCommand ? IslandPacket.CATEGORY : IslandPacket.LAN_CATEGORY)+":"+cap).equals(w.grants().get(k))) return;
                        context.sendBroadcast(new Intent(IslandPacket.EVENT+".CONTROL").setPackage(SYSTEM_UI).putExtra("key",k).putExtra("token",cap).putExtra("slot",Integer.parseInt(index)),null,BroadcastOptions.makeBasic().setShareIdentityEnabled(true).toBundle());
                    });
                    return null;
                }
                if (!"watch_v1".equals(methodName.invoke(incoming))) return null;
                Object session = get.invoke(incoming, "session");
                boolean acceptsLan = "v1".equals(get.invoke(incoming, "lanSources"));
                String peer = (String) chain.getArg(0);
                Object target = trustedDevice.invoke(networking.invoke(null, context), peer);
                if (!(session instanceof String token) || !token.matches("[a-f0-9-]{36}")
                        || target == null || !Integer.valueOf(phone ? 2 : 1).equals(deviceType.invoke(target))) return null;
                handler.post(() -> {
                    watchers.entrySet().removeIf(e -> SystemClock.elapsedRealtime() - e.getValue().seen() >= IslandPacket.LEASE_MS);
                    if (!watchers.containsKey(peer) && watchers.size() >= 8) return;
                    Watch watch = new Watch(token, SystemClock.elapsedRealtime(), acceptsLan,watchers.containsKey(peer) ? watchers.get(peer).grants() : new LinkedHashMap<>());
                    watchers.put(peer, watch);
                    // The SystemUI cache is authoritative; retaining a second snapshot can replay removed sources after restart.
                    context.sendBroadcast(new Intent(IslandPacket.QUERY).setPackage(SYSTEM_UI), null,
                            BroadcastOptions.makeBasic().setShareIdentityEnabled(true).toBundle());
                    Log.i("RelayIslandSender", "standard island receiver registered");
                });
            } catch (Throwable error) { failure(error); }
            return null;
        });
        int systemUiUid = context.getPackageManager().getPackageUid(SYSTEM_UI, 0);
        context.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context unused, Intent intent) {
                if (getSentFromUid() != systemUiUid) return;
                try {
                    String data = intent.getStringExtra("packet");
                    IslandPacket.parse(data);
                    watchers.entrySet().removeIf(e -> SystemClock.elapsedRealtime() - e.getValue().seen() >= IslandPacket.LEASE_MS);
                    for (Map.Entry<String, Watch> watch : watchers.entrySet()) sender.send(watch.getKey(), watch.getValue(), data);
                } catch (Throwable error) { failure(error); }
            }
        }, new IntentFilter(IslandPacket.EVENT), null, handler, Context.RECEIVER_EXPORTED);
        Log.i("RelayIslandSender", "standard island ordinary transport installed");
    }

    private static Method method(Class<?> type, String name, Class<?>... args) throws Exception {
        Method result = type.getDeclaredMethod(name, args);
        result.setAccessible(true);
        return result;
    }

    private static void failure(Throwable error) {
        Log.w("RelayIslandSender", "standard island failed: " + error.getClass().getSimpleName());
        StackTraceElement[] frames = error.getStackTrace();
        for (int i = 0; i < Math.min(4, frames.length); i++)
            Log.w("RelayIslandSender", "standard island frame: " + frames[i].getClassName() + "."
                    + frames[i].getMethodName() + ":" + frames[i].getLineNumber());
    }
}
