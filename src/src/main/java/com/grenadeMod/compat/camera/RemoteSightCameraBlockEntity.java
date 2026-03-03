package com.grenadeMod.compat.camera;

import com.grenadeMod.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Holds linkage data for the remote-sight camera.
 *
 * We intentionally mirror the key names used by Valkyrien Warium's linker and trigger logic
 * so that their items/procedures can write/read our block entity persistent data.
 */
public class RemoteSightCameraBlockEntity extends BlockEntity {

    // Keys expected by Valkyrien Warium (linker/trigger system)
    public static final String KEY_CONTROL_X = "ControlX";
    public static final String KEY_CONTROL_Y = "ControlY";
    public static final String KEY_CONTROL_Z = "ControlZ";
    public static final String KEY_CHANNEL = "Channel";

    // Our own linkage key (weapon attachment). We'll flesh this out in later milestones.
    public static final String KEY_WEAPON_X = "WeaponX";
    public static final String KEY_WEAPON_Y = "WeaponY";
    public static final String KEY_WEAPON_Z = "WeaponZ";

    public RemoteSightCameraBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.REMOTE_SIGHT_CAMERA_BE.get(), pos, state);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        // We store everything in persistentData so other mods can access it, but also
        // mirror to normal NBT so it survives chunk unload/reload reliably.
        CompoundTag pd = this.getPersistentData();
        tag.putDouble(KEY_CONTROL_X, pd.getDouble(KEY_CONTROL_X));
        tag.putDouble(KEY_CONTROL_Y, pd.getDouble(KEY_CONTROL_Y));
        tag.putDouble(KEY_CONTROL_Z, pd.getDouble(KEY_CONTROL_Z));
        tag.putDouble(KEY_CHANNEL, pd.getDouble(KEY_CHANNEL));
        tag.putDouble(KEY_WEAPON_X, pd.getDouble(KEY_WEAPON_X));
        tag.putDouble(KEY_WEAPON_Y, pd.getDouble(KEY_WEAPON_Y));
        tag.putDouble(KEY_WEAPON_Z, pd.getDouble(KEY_WEAPON_Z));
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        CompoundTag pd = this.getPersistentData();
        if (tag.contains(KEY_CONTROL_X)) pd.putDouble(KEY_CONTROL_X, tag.getDouble(KEY_CONTROL_X));
        if (tag.contains(KEY_CONTROL_Y)) pd.putDouble(KEY_CONTROL_Y, tag.getDouble(KEY_CONTROL_Y));
        if (tag.contains(KEY_CONTROL_Z)) pd.putDouble(KEY_CONTROL_Z, tag.getDouble(KEY_CONTROL_Z));
        if (tag.contains(KEY_CHANNEL)) pd.putDouble(KEY_CHANNEL, tag.getDouble(KEY_CHANNEL));
        if (tag.contains(KEY_WEAPON_X)) pd.putDouble(KEY_WEAPON_X, tag.getDouble(KEY_WEAPON_X));
        if (tag.contains(KEY_WEAPON_Y)) pd.putDouble(KEY_WEAPON_Y, tag.getDouble(KEY_WEAPON_Y));
        if (tag.contains(KEY_WEAPON_Z)) pd.putDouble(KEY_WEAPON_Z, tag.getDouble(KEY_WEAPON_Z));
    }
}
