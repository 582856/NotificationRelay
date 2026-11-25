package com.zephyr.islandsync;

import java.util.HashMap;
import java.util.Map;

/** Tombstones prevent an out-of-order update from resurrecting a removed island. */
public final class IslandSequence {
    private final Map<String, Long> versions = new HashMap<>();
    private long floor;

    public boolean accept(String key, long sequence) {
        if (key == null || !key.matches("[a-f0-9]{64}") || sequence <= floor
                || sequence <= versions.getOrDefault(key, 0L)) return false;
        versions.put(key, sequence);
        if (versions.size() > 128) {
            Map.Entry<String, Long> oldest = versions.entrySet().stream().min(Map.Entry.comparingByValue()).orElseThrow();
            floor = Math.max(floor, oldest.getValue());
            versions.remove(oldest.getKey());
        }
        return true;
    }
}
