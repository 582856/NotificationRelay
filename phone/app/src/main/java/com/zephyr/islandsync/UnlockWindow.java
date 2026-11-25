package com.zephyr.islandsync;

/** Zero means no lock has been observed in this process, -1 means awaiting unlock. */
final class UnlockWindow {
    static final long GRACE_MS = 60_000;
    private long deadline;
    private boolean confirmed;

    static boolean mayPublish(boolean screenOff, boolean mayRetain, boolean previouslySent) {
        return screenOff || (mayRetain && previouslySent);
    }

    long observe(boolean locked, boolean userPresent, long now) {
        if (locked) {
            deadline = -1;
            confirmed = false;
        } else if (deadline == -1 || (userPresent && !confirmed)) {
            // A subscription refresh can be the first observer of an unlock; start a full minute then.
            deadline = now + GRACE_MS;
            confirmed = userPresent;
        }
        return deadline;
    }
}
