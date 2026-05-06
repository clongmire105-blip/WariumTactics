package com.grenadeMod.mixin;

import com.grenadeMod.compat.HydraRocketPodBlockEntity;
import com.grenadeMod.compat.rscamera.RsCameraPersistentDataOwners;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Marks Hydra pod aimer data as fresh whenever Warium writes Pitch/X/Z to the pod's persistent data.
 *
 * This lets Hydra:
 * - follow weapon aimer pitch/yaw while actively aimed
 * - fall back to raw block facing when no aimer is actively updating it
 */
@Mixin(CompoundTag.class)
public abstract class HydraRocketAimTimestampMixin {
    private static final String TAG_HYDRA_AIM_UPDATED_AT = "HydraAimUpdatedAt";

    @Inject(method = "putDouble", at = @At("TAIL"))
    private void wariumtactics$markHydraAimWrite(String key, double value, CallbackInfo ci) {
        if (!("Pitch".equals(key) || "X".equals(key) || "Z".equals(key))) {
            return;
        }

        CompoundTag self = (CompoundTag) (Object) this;
        BlockEntity be = RsCameraPersistentDataOwners.getOwner(self);
        if (!(be instanceof HydraRocketPodBlockEntity hydra)) {
            return;
        }

        Level level = hydra.getLevel();
        if (level == null || level.isClientSide()) {
            return;
        }

        self.putLong(TAG_HYDRA_AIM_UPDATED_AT, level.getGameTime());
    }
}
