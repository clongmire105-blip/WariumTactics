package com.grenadeMod.mixin;

import com.grenadeMod.compat.rscamera.RsCameraPersistentDataOwners;
import com.grenadeMod.compat.rscamera.RsCameraWeaponAimBridge;
import com.grenadeMod.compat.rscamera.RsCameraWeaponAimWriteGuard;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Prevent other systems from briefly overwriting Pitch/X/Z for camera-aim-linked weapons while
 * a camera is being viewed. This removes the intermittent "snap to 0,0" firing artifact.
 */
@Mixin(CompoundTag.class)
public abstract class RsCameraCompoundTagWriteGuardMixin {

    @Inject(method = "putDouble", at = @At("HEAD"), cancellable = true)
    private void rs$guardAimWrites(String key, double value, CallbackInfo ci) {
        // Allow our own writes.
        if (RsCameraWeaponAimWriteGuard.isAllow()) return;

        if (!("Pitch".equals(key) || "X".equals(key) || "Z".equals(key))) return;

        CompoundTag self = (CompoundTag)(Object)this;
        BlockEntity be = RsCameraPersistentDataOwners.getOwner(self);
        if (be == null) return;

        Level lvl = be.getLevel();
        if (!(lvl instanceof ServerLevel sl)) return;

        // Only guard weapons that are linked AND whose camera is actively being viewed.
        if (RsCameraWeaponAimBridge.isWeaponCameraLocked(sl, be.getBlockPos())) {
            ci.cancel();
        }
    }
}
