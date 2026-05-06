package com.grenadeMod.mixin;

import com.grenadeMod.compat.aws.AwsRuSoundController;
import net.mcreator.valkyrienwarium.block.entity.AdvancedWarningSystemBlockEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AdvancedWarningSystemBlockEntity.class, remap = false)
public abstract class AdvancedWarningSystemBlockEntityRuStateMixin {

    @Inject(method = "m_183515_", at = @At("TAIL"), remap = false)
    private void wariumtactics$saveRuMode(CompoundTag tag, CallbackInfo ci) {
        BlockEntity self = (BlockEntity) (Object) this;
        if (self.getPersistentData().contains(AwsRuSoundController.TAG_USE_RU_SOUNDS)) {
            tag.putBoolean(AwsRuSoundController.TAG_USE_RU_SOUNDS,
                    self.getPersistentData().getBoolean(AwsRuSoundController.TAG_USE_RU_SOUNDS));
        }
    }

    @Inject(method = "m_142466_", at = @At("TAIL"), remap = false)
    private void wariumtactics$loadRuMode(CompoundTag tag, CallbackInfo ci) {
        if (!tag.contains(AwsRuSoundController.TAG_USE_RU_SOUNDS)) return;
        BlockEntity self = (BlockEntity) (Object) this;
        self.getPersistentData().putBoolean(AwsRuSoundController.TAG_USE_RU_SOUNDS,
                tag.getBoolean(AwsRuSoundController.TAG_USE_RU_SOUNDS));
    }
}
