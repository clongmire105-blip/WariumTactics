package com.grenadeMod.mixin;

import com.grenadeMod.compat.SmallFlakBurstSupport;
import net.mcreator.crustychunks.procedures.SmallShellHitProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SmallShellHitProcedure.class, remap = false)
public class SmallShellHitProcedureMixin {

    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wariumtactics$handleCustomSmallFlak(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (SmallFlakBurstSupport.handleImpact(world, x, y, z, entity)) {
            ci.cancel();
        }
    }
}
