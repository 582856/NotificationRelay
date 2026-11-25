package com.zephyr.islandsync;

import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.util.Log;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONObject;

/** Keeps island packets on the original trusted-peer transport, with one remote retry. */
public final class IslandTransport {
    private IslandTransport() { }

    public static void install(XposedInterface module, Context context, Handler handler, String tag) throws Exception {
        ClassLoader loader = context.getClassLoader();
        Class<?> publisher = loader.loadClass("com.xiaomi.continuity.messagecenter.PublisherManager");
        Class<?> options = loader.loadClass("com.xiaomi.continuity.messagecenter.MessageOptionsV3");
        Class<?> data = loader.loadClass("com.xiaomi.continuity.messagecenter.MessageDataV2");
        Class<?> result = loader.loadClass("com.xiaomi.continuity.messagecenter.PublisherManager$IPublishResult");
        Method publish = publisher.getMethod("publish", String.class, options, data, result);
        Method extend = data.getMethod("getExtendData");
        Method failed = result.getMethod("onSendFailed", data, Bundle.class, int.class);
        ThreadLocal<Boolean> retrying = new ThreadLocal<>();
        module.hook(publish).intercept(chain -> {
            if (Boolean.TRUE.equals(retrying.get()) || !"notifi_trans".equals(chain.getArg(0))) return chain.proceed();
            byte[] bytes = (byte[]) extend.invoke(chain.getArg(2));
            Route route = route(bytes);
            if (route == Route.OTHER) return chain.proceed();
            Object localOptions = copyOptions(options, chain.getArg(1), 65664);
            if (route == Route.LAN_ONLY)
                return chain.proceed(new Object[] { chain.getArg(0), localOptions, chain.getArg(2), chain.getArg(3) });
            Object owner = chain.getThisObject();
            Object payload = chain.getArg(2);
            Object original = chain.getArg(3);
            Object remoteOptions = copyOptions(options, chain.getArg(1), 262144);
            // Late LAN callbacks must not complete a request that has already moved to the remote route.
            AtomicInteger stage = new AtomicInteger();
            class Attempt {
                Object callback(boolean remote) {
                    return Proxy.newProxyInstance(loader, new Class<?>[] { result }, (proxy, method, args) -> {
                        if (method.getDeclaringClass() == Object.class) return switch (method.getName()) {
                            case "hashCode" -> System.identityHashCode(proxy);
                            case "equals" -> proxy == args[0];
                            default -> "IslandPublishResult";
                        };
                        int expected = remote ? 1 : 0;
                        if ("onSendFailed".equals(method.getName()) && !remote) {
                            if (stage.compareAndSet(0, 1)) handler.post(this::remote);
                            return null;
                        }
                        if (!stage.compareAndSet(expected, 2)) return null;
                        Log.i(tag, "island transport " + (remote ? "remote" : "local")
                                + ("onSendSuccess".equals(method.getName()) ? " delivered" : " failed"));
                        return invoke(method, original, args);
                    });
                }

                void remote() {
                    try {
                        Log.i(tag, "island transport remote retry");
                        Object code;
                        retrying.set(true);
                        try { code = publish.invoke(owner, "notifi_trans", remoteOptions, payload, callback(true)); }
                        finally { retrying.remove(); }
                        if (!Integer.valueOf(0).equals(code)) finishFailure(((Number) code).intValue());
                        else handler.postDelayed(() -> finishFailure(1202000), 5000);
                    } catch (Throwable error) {
                        Log.w(tag, "island transport remote error=" + error.getClass().getSimpleName());
                        finishFailure(1202000);
                    }
                }

                void finishFailure(int code) {
                    if (!stage.compareAndSet(1, 2)) return;
                    Log.i(tag, "island transport remote failed code=" + code);
                    try { failed.invoke(original, payload, new Bundle(), code); }
                    catch (Throwable error) { Log.w(tag, "island transport callback error=" + error.getClass().getSimpleName()); }
                }
            }
            Attempt attempt = new Attempt();
            Object code = chain.proceed(new Object[] { "notifi_trans", localOptions, payload, attempt.callback(false) });
            if (!Integer.valueOf(0).equals(code) && stage.compareAndSet(0, 1)) handler.post(attempt::remote);
            handler.postDelayed(() -> {
                if (stage.compareAndSet(0, 1)) attempt.remote();
            }, 3000);
            return 0;
        });
        Log.i(tag, "island transport local-first installed");
    }

    enum Route { OTHER, LAN_ONLY, LAN_THEN_REMOTE }

    static Route route(byte[] bytes) {
        if (bytes == null || bytes.length == 0 || bytes.length > IslandPacket.MAX_PACKET * 2) return Route.OTHER;
        try {
            JSONObject envelope = new JSONObject(new String(bytes, StandardCharsets.UTF_8));
            if ("zephyr_island".equals(envelope.optString("className")))
                return switch(envelope.optString("methodName")) { case "control_v1" -> Route.LAN_ONLY; case "watch_v1", "control_delivery_v1" -> Route.LAN_THEN_REMOTE; default -> Route.OTHER; };
            JSONObject fields = envelope.optJSONObject("data");
            JSONObject message = fields == null ? null : fields.optJSONObject("message");
            if (!"noti_post".equals(envelope.optString("className")) || message == null) return Route.OTHER;
            String category = message.optString("category");
            if (IslandPacket.LAN_CATEGORY.equals(category)) return Route.LAN_ONLY;
            if (!IslandPacket.CATEGORY.equals(category)) return Route.OTHER;
            try {
                JSONObject packet = IslandPacket.parse(IslandPacket.transportDecode(message.getString("focusParam")));
                return IslandPacket.CATEGORY.equals(IslandPacket.category(packet.getString("app")))
                        ? Route.LAN_THEN_REMOTE : Route.LAN_ONLY;
            } catch (Exception invalidPacket) { return Route.LAN_ONLY; }
        } catch (org.json.JSONException ignored) { return Route.OTHER; }
    }

    private static Object copyOptions(Class<?> type, Object source, int route) throws Exception {
        Object target = type.getConstructor().newInstance();
        for (String property : new String[] { "TrustedTypes", "DataDispatch", "DeviceListFilter", "DstDeviceList" }) {
            Class<?> argument = property.endsWith("List") || property.endsWith("Filter") ? List.class : int.class;
            type.getMethod("set" + property, argument).invoke(target, type.getMethod("get" + property).invoke(source));
        }
        type.getMethod("setSendType", int.class).invoke(target, route);
        return target;
    }

    private static Object invoke(Method method, Object target, Object[] args) throws Throwable {
        try { return method.invoke(target, args); }
        catch (InvocationTargetException error) { throw error.getCause(); }
    }
}
