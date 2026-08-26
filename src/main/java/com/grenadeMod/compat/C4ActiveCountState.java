package com.grenadeMod.compat;

/** Client-side mirror of the server-authoritative active C4 count. */
public final class C4ActiveCountState {
    private static int activeCount;

    private C4ActiveCountState() {
    }

    public static int getActiveCount() {
        return activeCount;
    }

    public static void update(int count) {
        activeCount = Math.max(0, Math.min(4, count));
    }
}
