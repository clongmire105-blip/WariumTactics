package com.grenadeMod.mixin;

import com.grenadeMod.compat.illumination.IlluminationOrdnanceCompat;
import net.mcreator.crustychunks.procedures.ArtilleryFireScriptProcedure;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ArtilleryFireScriptProcedure.class, remap = false)
public abstract class ArtilleryStarShellFireMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wariumtactics$fireStarShell(LevelAccessor world, double x, double y, double z, BlockState blockstate, CallbackInfo ci) {
        if (world instanceof Level level && IlluminationOrdnanceCompat.handleArtilleryFire(level, x, y, z, blockstate)) {
            ci.cancel();
        }
    }
}
