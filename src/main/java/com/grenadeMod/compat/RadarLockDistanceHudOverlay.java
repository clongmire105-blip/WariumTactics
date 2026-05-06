package com.grenadeMod.compat;

/**
 * Disabled legacy actionbar/hotbar radar readout.
 *
 * The old implementation drew selected target distance/speed directly above the hotbar.
 * That information is now shown inside the small radar HUD panel instead, so this class
 * intentionally has no Forge event subscriber and performs no rendering.
 */
public final class RadarLockDistanceHudOverlay {
    private RadarLockDistanceHudOverlay() {}
}
