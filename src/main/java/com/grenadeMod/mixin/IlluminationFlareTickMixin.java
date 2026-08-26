package com.grenadeMod.mixin;

import com.grenadeMod.compat.illumination.IlluminationOrdnanceCompat;
import net.mcreator.crustychunks.init.CrustyChunksModParticleTypes;
import net.mcreator.crustychunks.procedures.FlareTickProcedure;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps one nine-tick glare particle alive instead of stacking one every tick at an anchored flare. */
@Mixin(value = FlareTickProcedure.class, remap = false)
public abstract class IlluminationFlareTickMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wariumtactics$singleAnchoredGlare(LevelAccessor world, double x, double y, double z,
                                                          Entity entity, CallbackInfo ci) {
        if (entity == null || !entity.isNoGravity() || entity.getCustomName() == null
                || !IlluminationOrdnanceCompat.NATIVE_FLARE_MARKER.equals(entity.getCustomName().getString())) {
            return;
        }

        double time = entity.getPersistentData().getDouble("Time") + 1.0D;
        entity.getPersistentData().putDouble("Time", time);
        if (world instanceof Level level && level.isClientSide) {
            RandomSource random = RandomSource.create();
            if (entity.tickCount % 9 == 0) {
                world.addParticle(CrustyChunksModParticleTypes.FLARE.get(), x, y, z, 0.0D, 1.0D, 0.0D);
            }
            world.addParticle(CrustyChunksModParticleTypes.CAMP_SMOKE.get(), x, y, z,
                    Mth.nextDouble(random, -0.1D, 0.1D),
                    Mth.nextDouble(random, 0.7D, 0.9D),
                    Mth.nextDouble(random, -0.1D, 0.1D));
        }
        if (time >= 400.0D && (!(world instanceof Level level) || !level.isClientSide)) {
            entity.discard();
        }
        ci.cancel();
    }
}
