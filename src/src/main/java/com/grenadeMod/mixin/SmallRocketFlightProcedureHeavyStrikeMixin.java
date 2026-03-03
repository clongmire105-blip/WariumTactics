package com.grenadeMod.mixin;

import net.mcreator.crustychunks.procedures.ForceChunksProcedure;
import net.mcreator.crustychunks.procedures.SmallRocketFlightProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Extends rocket thrust duration for WT_HeavyStrike rockets.
 *
 * Vanilla CrustyChunks SmallRocketFlightProcedure hardcodes MaxTime=60 and uses that constant
 * directly in the thrust window. We cancel and run a heavy-strike variant with MaxTime=400 (20s).
 */
@Mixin(value = SmallRocketFlightProcedure.class, remap = false)
public abstract class SmallRocketFlightProcedureHeavyStrikeMixin {

    private static final String NBT_FLAG = "WT_HeavyStrike";

    // 20 seconds at 20 tps
    private static final double HEAVY_STRIKE_MAX_TIME = 400.0d;

    // Thrust multiplier per tick while burning (CrustyChunks default is 1.01)
    private static final double THRUST_MULT = 1.01d;

    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wariumtactics$heavyStrikeFlight(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (entity == null) return;
        if (!entity.getPersistentData().getBoolean(NBT_FLAG)) return;

        // Keep chunks loaded like the original procedure.
        ForceChunksProcedure.execute(world, x, y, z);

        CompoundTag tag = entity.getPersistentData();
        tag.putDouble("MaxTime", HEAVY_STRIKE_MAX_TIME);

        double t = tag.getDouble("Time") + 1.0d;
        tag.putDouble("Time", t);

        if (t <= HEAVY_STRIKE_MAX_TIME) {
            Vec3 v = entity.getDeltaMovement();
            entity.setDeltaMovement(v.scale(THRUST_MULT));
        }

        // We deliberately do not copy particle/sound spam here; RocketEntity already handles
        // visuals client-side. This keeps servers lighter.

        // Prevent the stock procedure from overwriting MaxTime=60 and cutting thrust.
        ci.cancel();
    }
}
