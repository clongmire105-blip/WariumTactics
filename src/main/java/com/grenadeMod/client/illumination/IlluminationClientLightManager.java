package com.grenadeMod.client.illumination;

/**
 * Retained as a compatibility stub for older illumination patches.
 *
 * Wide illumination now uses tracked server-side invisible level-15 light blocks placed by
 * com.grenadeMod.compat.illumination.IlluminationServerLightManager, so the old client-only
 * virtual dynamic light grid is intentionally disabled.
 */
public final class IlluminationClientLightManager {
    private IlluminationClientLightManager() {}
}
