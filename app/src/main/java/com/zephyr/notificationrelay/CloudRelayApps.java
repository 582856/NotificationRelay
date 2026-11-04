package com.zephyr.notificationrelay;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

final class CloudRelayApps {
    static final String CARRIER = "com.tencent.mm";

    static List<String> subscriptions(List<String> apps, Collection<?> stockApps) {
        List<String> result = new ArrayList<>(apps);
        if (!result.contains(CARRIER) && apps.stream().anyMatch(app -> !stockApps.contains(app)))
            result.add(CARRIER);
        return result;
    }

    static boolean validSource(String envelope, String source, Collection<?> stockApps) {
        if (source == null || source.isBlank()) return false;
        return source.equals(envelope) || (CARRIER.equals(envelope) && !stockApps.contains(source));
    }
}
