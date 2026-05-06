package com.grenadeMod.mixin;

import com.grenadeMod.compat.aws.AwsRuSoundController;
import com.grenadeMod.compat.aws.MissileWarningHudService;
import net.mcreator.valkyrienwarium.procedures.LockWarningTickProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LockWarningTickProcedure.class, remap = false)
public abstract class LockWarningTickProcedureRuSoundsMixin {

    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wariumtactics$useRuSounds(LevelAccessor world, double x, double y, double z, CallbackInfo ci) {
        BlockPos pos = BlockPos.containing(x, y, z);
        MissileWarningHudService.recordWarningTick(world, pos);
        if (!AwsRuSoundController.isRuMode(world, pos)) return;

        AwsRuSoundController.executeRu(world, x, y, z);
        ci.cancel();
    }
}
