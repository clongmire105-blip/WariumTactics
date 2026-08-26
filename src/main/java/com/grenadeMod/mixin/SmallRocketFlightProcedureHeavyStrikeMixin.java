package com.grenadeMod.mixin;

import com.grenadeMod.compat.laserdesignator.LaserDesignationWeaponSupport;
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

        // Warium 1.2.8 chunkloads projectile entity types through the crusty_chunks:chunkloading tag.
        // The underlying Warium rocket entity is already in that tag, so no direct chunkload call is needed here.

        CompoundTag tag = entity.getPersistentData();
        tag.putDouble("MaxTime", HEAVY_STRIKE_MAX_TIME);

        double t = tag.getDouble("Time") + 1.0d;
        tag.putDouble("Time", t);

        if (t <= HEAVY_STRIKE_MAX_TIME) {
            Vec3 v = entity.getDeltaMovement();
            boolean laserTopAttack = tag.getBoolean(LaserDesignationWeaponSupport.NBT_TOP_ATTACK);
            if (!laserTopAttack || entity.tickCount >= 10) {
                entity.setDeltaMovement(v.scale(laserTopAttack ? 1.015D : THRUST_MULT));
            }
            if (laserTopAttack) {
                entity.setNoGravity(true);
            }
        }

        // We deliberately do not copy particle/sound spam here; RocketEntity already handles
        // visuals client-side. This keeps servers lighter.

        // Prevent the stock procedure from overwriting MaxTime=60 and cutting thrust.
        ci.cancel();
    }
}
