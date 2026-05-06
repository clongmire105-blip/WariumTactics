package com.grenadeMod.compat.rscamera;

/**
 * Thread-local guard used to ensure our camera-aim system can write Pitch/X/Z to weapon persistent data
 * while blocking other systems from briefly zeroing those keys mid-tick.
 */
public final class RsCameraWeaponAimWriteGuard {

    private static final ThreadLocal<Boolean> ALLOW = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private RsCameraWeaponAimWriteGuard() {}

    /** @return previous allow state (for restoration via {@link #exit(boolean)}). */
    public static boolean enter() {
        boolean prev = Boolean.TRUE.equals(ALLOW.get());
        ALLOW.set(Boolean.TRUE);
        return prev;
    }

    public static void exit(boolean prev) {
        ALLOW.set(prev ? Boolean.TRUE : Boolean.FALSE);
    }

    public static boolean isAllow() {
        return Boolean.TRUE.equals(ALLOW.get());
    }
}
