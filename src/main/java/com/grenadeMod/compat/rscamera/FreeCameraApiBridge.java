package com.grenadeMod.compat.rscamera;

import cn.anecansaitin.freecameraapi.CameraModifierManager;
import cn.anecansaitin.freecameraapi.ICameraModifier;
import com.grenadeMod.grenadeMod;

/**
 * Hard dependency integration with FreeCameraAPI.
 *
 * This mod is expected to be present at compile-time and at runtime (client).
 */
public final class FreeCameraApiBridge {

    private static final ICameraModifier MODIFIER = CameraModifierManager.createModifier(grenadeMod.MODID, true);

    private FreeCameraApiBridge() {}

    public static void begin() {
        // Ensure only our settings are active
        MODIFIER.disableAll()
                .enablePos()
                .enableRotation()
                // IMPORTANT: We use absolute world coordinates for RS cameras.
                // Without global mode, FreeCameraAPI treats pos as an offset from the vanilla camera,
                // which will fling the view far away ("skybox" symptom / no chunks).
                .enableGlobalMode()
                .enableFirstPersonArmFixed()
                // We want immediate snaps to the camera block (no smoothing).
                .disableLerp()
                .enable();
    }

    public static void end() {
        MODIFIER.disableAll()
                .disableGlobalMode()
                .disableLerp();
        MODIFIER.disable().reset();
    }

    /**
     * Update the camera transform.
     *
     * @param yawDeg   Minecraft yaw degrees (Y axis)
     * @param pitchDeg Minecraft pitch degrees (X axis)
     */
    public static void setTransform(double x, double y, double z, float yawDeg, float pitchDeg) {
        MODIFIER.setPos(x, y, z)
                // yaw around Y, then pitch around X, roll 0
                .setRotationYXZ(pitchDeg, yawDeg, 0.0f);
    }
}
