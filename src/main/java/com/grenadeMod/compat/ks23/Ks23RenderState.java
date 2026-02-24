package com.grenadeMod.compat.ks23;

/**
 * Render-context flag used to make certain animations (like ADS/sight) first-person only.
 *
 * This is ThreadLocal so it is safe across render passes, and it is NOT client-only code
 * (so dedicated servers won't crash if the class is referenced).
 */
public final class Ks23RenderState {
    private Ks23RenderState() {}

    private static final ThreadLocal<Boolean> FIRST_PERSON = ThreadLocal.withInitial(() -> Boolean.FALSE);

    public static void enter(boolean firstPerson) {
        FIRST_PERSON.set(firstPerson);
    }

    public static void exit() {
        FIRST_PERSON.set(Boolean.FALSE);
    }

    public static boolean isFirstPerson() {
        return Boolean.TRUE.equals(FIRST_PERSON.get());
    }
}
