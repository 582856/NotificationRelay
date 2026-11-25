package com.zephyr.islandsync;

public final class UnlockWindowTest {
    static void expect(long actual, long expected) {
        if (actual != expected) throw new AssertionError(actual + " != " + expected);
    }
    public static void main(String[] args) {
        if (!UnlockWindow.mayPublish(true, false, false)) throw new AssertionError("screen off: first publish");
        if (UnlockWindow.mayPublish(false, true, false)) throw new AssertionError("lit lock or grace: new island/peer");
        if (!UnlockWindow.mayPublish(false, true, true)) throw new AssertionError("lit lock or grace: existing island");
        if (UnlockWindow.mayPublish(false, false, true)) throw new AssertionError("expired: existing island");
        UnlockWindow w = new UnlockWindow();
        expect(w.observe(false,false,0),0);
        expect(w.observe(true,false,100),-1);
        expect(w.observe(true,false,80000),-1);
        // SystemUI observes lock in a publish and unlock in a subscription; both broadcasts were missed.
        expect(w.observe(false,false,90000),150000);
        expect(w.observe(false,false,100000),150000);
        // A later confirmed unlock is authoritative even if the wake transition looked unlocked earlier.
        expect(w.observe(false,true,102000),162000);
        expect(w.observe(false,true,103000),162000);
        expect(w.observe(false,false,161999),162000);
        expect(w.observe(false,false,162000),162000);
        expect(w.observe(false,false,182000),162000);
        expect(w.observe(true,false,185000),-1);
        expect(w.observe(false,true,200000),260000);
        expect(w.observe(true,false,210000),-1);
        expect(w.observe(true,false,280000),-1);
        expect(w.observe(false,true,290000),350000);
        System.out.println("PASS: cold start, missed broadcasts, locked wake, refresh, confirmed unlock, expiry, relock");
    }
}
