package com.grenadeMod.compat;

/** Client-side state for the dedicated C4 arming HUD line. */
public final class C4ArmingState {
    private static boolean arming;
    private static int dots;

    private C4ArmingState() {
    }

    public static boolean isArming() {
        return arming;
    }

    public static int getDots() {
        return dots;
    }

    public static void update(boolean active, int dotCount) {
        arming = active;
        dots = active ? Math.max(1, Math.min(3, dotCount)) : 0;
    }

    public static void clear() {
        update(false, 0);
    }
}
