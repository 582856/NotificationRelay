package com.zephyr.notificationrelay;

import java.util.List;
import java.util.Set;

public final class CloudRelayAppsTest {
    public static void main(String[] args) {
        Set<String> stock = Set.of(CloudRelayApps.CARRIER, "stock.other");
        List<String> source = new java.util.ArrayList<>(List.of("extra.app"));
        List<String> wire = CloudRelayApps.subscriptions(source, stock);
        check(wire.equals(List.of("extra.app", CloudRelayApps.CARRIER)), "extended source needs a cloud carrier");
        check(source.equals(List.of("extra.app")), "cloud subscription must not enable carrier in source list");
        check(CloudRelayApps.subscriptions(List.of(), stock).isEmpty(), "last disabled app removes implicit carrier");
        check(CloudRelayApps.subscriptions(List.of("stock.other"), stock).equals(List.of("stock.other")), "stock apps keep their subscriptions");
        check(CloudRelayApps.subscriptions(List.of("extra.app", CloudRelayApps.CARRIER), stock).size() == 2, "explicit carrier must not be duplicated");
        check(CloudRelayApps.validSource(CloudRelayApps.CARRIER, "extra.app", stock), "carrier must restore extended source");
        check(CloudRelayApps.validSource("stock.other", "stock.other", stock), "matching stock source stays valid");
        check(!CloudRelayApps.validSource(CloudRelayApps.CARRIER, "stock.other", stock), "carrier must not relabel another stock app");
        check(!CloudRelayApps.validSource("unrelated", "extra.app", stock), "unrecognized source mismatch must be rejected");
        check(!CloudRelayApps.validSource(CloudRelayApps.CARRIER, null, stock), "null source must be rejected");
        check(!CloudRelayApps.validSource(CloudRelayApps.CARRIER, " ", stock), "empty source must be rejected");
        System.out.println("CloudRelayApps tests passed");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
