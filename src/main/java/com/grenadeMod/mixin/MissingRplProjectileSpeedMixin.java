package com.grenadeMod.mixin;

import com.grenadeMod.compat.rpl.RplProcedureSpeedCompat;
import net.mcreator.crustychunks.procedures.FireSpearFlightProcedure;
import net.mcreator.crustychunks.procedures.IRMissileFlightTickProcedure;
import net.mcreator.crustychunks.procedures.LargeRadarMissileFlightProcedure;
import net.mcreator.crustychunks.procedures.LargeTorpedoFlightProcedure;
import net.mcreator.crustychunks.procedures.RadarSpearFlightProcedure;
import net.mcreator.crustychunks.procedures.SeekerSpearFlightProcedure;
import net.mcreator.crustychunks.procedures.SmallRocketFlightProcedure;
import net.mcreator.crustychunks.procedures.StrikeSpearFlightProcedure;
import net.mcreator.crustychunks.procedures.TorpedoFlightTickProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashMap;
import java.util.Map;

/**
 * Warium already gives some projectile flight procedures an RPL-loaded speed bump by calling
 * ProjectilelibsProcedure.execute(). These procedures do not, so this mixin mirrors the idea by
 * amplifying the per-tick velocity delta they add when RPL is installed.
 */
@Mixin(value = {
        SmallRocketFlightProcedure.class,
        FireSpearFlightProcedure.class,
        RadarSpearFlightProcedure.class,
        SeekerSpearFlightProcedure.class,
        StrikeSpearFlightProcedure.class,
        IRMissileFlightTickProcedure.class,
        LargeRadarMissileFlightProcedure.class,
        TorpedoFlightTickProcedure.class,
        LargeTorpedoFlightProcedure.class
}, remap = false)
public abstract class MissingRplProjectileSpeedMixin {
    @Unique
    private static final Map<Integer, Vec3> WARIUMTACTICS$beforeMotion = new HashMap<>();

    @Inject(method = "execute", at = @At("HEAD"), remap = false)
    private static void wariumtactics$capturePreMotion(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (entity == null || !RplProcedureSpeedCompat.shouldApply()) return;
        WARIUMTACTICS$beforeMotion.put(entity.getId(), entity.getDeltaMovement());
    }

    @Inject(method = "execute", at = @At("RETURN"), remap = false)
    private static void wariumtactics$applyRplBoost(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (entity == null || !RplProcedureSpeedCompat.shouldApply()) return;

        Vec3 before = WARIUMTACTICS$beforeMotion.remove(entity.getId());
        if (before == null) return;

        RplProcedureSpeedCompat.boostProcedureDelta(entity, before);
    }
}
