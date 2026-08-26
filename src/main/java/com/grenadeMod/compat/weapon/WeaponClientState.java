package com.grenadeMod.compat.weapon;

import com.grenadeMod.compat.laserdesignator.LaserTargetHudSnapshot;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;

public class WeaponClientState {
    public static int channel = 0;
    public static List<String> lines = new ArrayList<>();
    public static long lastUpdateTick = 0;
    public static long controlPosLong = 0L;
    public static int radarTargets = 0;
    public static boolean laserStrikeCapable = false;
    public static float turretAngleDegrees = Float.NaN;
    public static List<LaserTargetHudSnapshot> laserTargets = new ArrayList<>();

    public static void clear() {
        channel = 0;
        lines.clear();
        lastUpdateTick = 0L;
        controlPosLong = 0L;
        radarTargets = 0;
        laserStrikeCapable = false;
        turretAngleDegrees = Float.NaN;
        laserTargets.clear();
    }

    public static boolean matchesControl(BlockPos controlPos) {
        if (controlPos == null) return false;
        return controlPosLong != 0L && controlPosLong == controlPos.asLong();
    }
}
