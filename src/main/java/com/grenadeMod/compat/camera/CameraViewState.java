package com.grenadeMod.compat.camera;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.nbt.CompoundTag;

/**
 * Minimal server-authoritative state for "player is currently viewing a camera".
 * Stored on the player's persistent NBT so it survives respawns / chunk reloads.
 */
public final class CameraViewState {
    private CameraViewState() {}

    private static final String TAG_ROOT = "WT_Camera";
    private static final String TAG_VIEWING = "Viewing";
    private static final String TAG_RETURN_X = "ReturnX";
    private static final String TAG_RETURN_Y = "ReturnY";
    private static final String TAG_RETURN_Z = "ReturnZ";
    private static final String TAG_RETURN_YAW = "ReturnYaw";
    private static final String TAG_RETURN_PITCH = "ReturnPitch";
    private static final String TAG_RETURN_DIM = "ReturnDim";
    private static final String TAG_ACTIVE_CAM_ID = "ActiveCamId";

    // If true, we will teleport the player back to the stored return position on exit.
    // This MUST be false when the player remains mounted (e.g. on Valkyrien Warium's control seat),
    // otherwise teleporting will forcibly dismount them.
    private static final String TAG_RESTORE_ON_EXIT = "RestoreOnExit";

    private static CompoundTag root(Player player) {
        CompoundTag p = player.getPersistentData();
        if (!p.contains(TAG_ROOT)) p.put(TAG_ROOT, new CompoundTag());
        return p.getCompound(TAG_ROOT);
    }

    public static boolean isViewing(Player player) {
        return root(player).getBoolean(TAG_VIEWING);
    }

    public static void setViewing(Player player, boolean viewing) {
        root(player).putBoolean(TAG_VIEWING, viewing);
    }

    public static int getActiveCameraId(Player player) {
        return root(player).contains(TAG_ACTIVE_CAM_ID) ? root(player).getInt(TAG_ACTIVE_CAM_ID) : -1;
    }

    public static void setActiveCameraId(Player player, int id) {
        root(player).putInt(TAG_ACTIVE_CAM_ID, id);
    }

    public static void clearActiveCameraId(Player player) {
        root(player).remove(TAG_ACTIVE_CAM_ID);
    }

    public static boolean shouldRestoreOnExit(Player player) {
        return root(player).getBoolean(TAG_RESTORE_ON_EXIT);
    }

    public static void setRestoreOnExit(Player player, boolean restore) {
        root(player).putBoolean(TAG_RESTORE_ON_EXIT, restore);
    }

    public static void storeReturn(ServerPlayer sp) {
        CompoundTag r = root(sp);
        r.putDouble(TAG_RETURN_X, sp.getX());
        r.putDouble(TAG_RETURN_Y, sp.getY());
        r.putDouble(TAG_RETURN_Z, sp.getZ());
        r.putFloat(TAG_RETURN_YAW, sp.getYRot());
        r.putFloat(TAG_RETURN_PITCH, sp.getXRot());
        r.putString(TAG_RETURN_DIM, sp.level().dimension().location().toString());

        // If we store a return position, we intend to restore it on exit.
        r.putBoolean(TAG_RESTORE_ON_EXIT, true);
    }

    /**
     * Teleport the player back to the stored return position, if present and in the same dimension.
     * This hard-fixes any accidental drift/teleport during camera viewing.
     */
    public static void restoreReturn(ServerPlayer sp) {
        CompoundTag r = root(sp);
        if (!r.contains(TAG_RETURN_X) || !r.contains(TAG_RETURN_Y) || !r.contains(TAG_RETURN_Z)) return;

        String dim = r.getString(TAG_RETURN_DIM);
        if (dim != null && !dim.isEmpty()) {
            ResourceLocation rl = ResourceLocation.tryParse(dim);
            if (rl != null && !sp.level().dimension().location().equals(rl)) {
                // Different dimension; don't attempt to cross-dimension teleport here.
                return;
            }
        }

        double x = r.getDouble(TAG_RETURN_X);
        double y = r.getDouble(TAG_RETURN_Y);
        double z = r.getDouble(TAG_RETURN_Z);
        float yaw = r.getFloat(TAG_RETURN_YAW);
        float pitch = r.getFloat(TAG_RETURN_PITCH);

        ServerLevel sl = sp.serverLevel();
        sp.teleportTo(sl, x, y, z, yaw, pitch);
        sp.setDeltaMovement(0, 0, 0);
    }

    public static void clearReturn(ServerPlayer sp) {
        CompoundTag r = root(sp);
        r.remove(TAG_RETURN_X);
        r.remove(TAG_RETURN_Y);
        r.remove(TAG_RETURN_Z);
        r.remove(TAG_RETURN_YAW);
        r.remove(TAG_RETURN_PITCH);
        r.remove(TAG_RETURN_DIM);
        r.remove(TAG_RESTORE_ON_EXIT);
    }
}
