package com.grenadeMod.mixin;

import com.grenadeMod.compat.rscamera.RsCameraPersistentDataOwners;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Records an identity association between a BlockEntity and its persistent CompoundTag.
 * This allows our CompoundTag write guard to infer the owning BlockEntity.
 */
@Mixin(BlockEntity.class)
public abstract class RsCameraPersistentDataOwnerMixin {

    // Forge-added method; not present in MojMap obfuscation mappings.
    @Inject(method = "getPersistentData()Lnet/minecraft/nbt/CompoundTag;", at = @At("RETURN"), remap = false)
    private void rs$recordOwner(CallbackInfoReturnable<CompoundTag> cir) {
        CompoundTag tag = cir.getReturnValue();
        if (tag != null) {
            RsCameraPersistentDataOwners.record((BlockEntity) (Object) this, tag);
        }
    }
}
