package com.grenadeMod.compat.hud;

/** Per-control-node switches for the pilot HUD. */
public final class HudFeatureConfig {
    public static final int COMPASS = 1 << 0;
    public static final int COORDINATES = 1 << 1;
    public static final int ATTITUDE = 1 << 2;
    public static final int SPEED = 1 << 3;
    public static final int TRANSPONDER = 1 << 4;
    public static final int FUEL = 1 << 5;
    public static final int WEAPONS = 1 << 6;
    public static final int RADAR = 1 << 7;
    public static final int MISSILE_WARNING = 1 << 8;
    public static final int RETICLE = 1 << 9;
    public static final int TURRET_INDICATOR = 1 << 10;

    public static final int ALL = COMPASS | COORDINATES | ATTITUDE | SPEED | TRANSPONDER
            | FUEL | WEAPONS | RADAR | MISSILE_WARNING | RETICLE | TURRET_INDICATOR;

    private HudFeatureConfig() {
    }

    public static int sanitize(int mask) {
        return mask & ALL;
    }
}
