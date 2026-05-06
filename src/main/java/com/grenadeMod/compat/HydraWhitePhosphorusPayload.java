package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;
import net.mcreator.crustychunks.init.CrustyChunksModEntities;
import net.mcreator.crustychunks.procedures.SmallSmokeExplosionProcedure;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class HydraWhitePhosphorusPayload {
    public static final String WP_BURN_TICKS_TAG = "WT_HydraWpBurnTicks";
    private static final int DIRECT_WP_BURN_TICKS = 120;
    private static final int DIRECT_WP_FIRE_SECONDS = 6;
    private static final double BLAST_RADIUS = 2.75D;
    private static final float EXTRA_WP_FIRE_TICK_DAMAGE = 2.0F;

    private HydraWhitePhosphorusPayload() {}

    public static void explode(ServerLevel level, Vec3 pos, Entity owner) {
        SmallSmokeExplosionProcedure.execute(level, pos.x, pos.y, pos.z);
        burnNearbyTargets(level, pos, owner);
        HydraWhitePhosphorusCloudEntity.spawnFromRocket(level, pos, owner);
    }

    private static void burnNearbyTargets(ServerLevel level, Vec3 pos, Entity owner) {
        AABB area = new AABB(pos.x - BLAST_RADIUS, pos.y - BLAST_RADIUS, pos.z - BLAST_RADIUS,
                pos.x + BLAST_RADIUS, pos.y + BLAST_RADIUS, pos.z + BLAST_RADIUS);
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, area)) {
            if (living.isRemoved() || living == owner) {
                continue;
            }
            if (owner != null && living == owner.getVehicle()) {
                continue;
            }
            markWhitePhosphorusBurn(living, DIRECT_WP_BURN_TICKS);
            living.setSecondsOnFire(DIRECT_WP_FIRE_SECONDS);
        }
    }

    public static void markWhitePhosphorusBurn(LivingEntity living, int ticks) {
        if (living == null || ticks <= 0) {
            return;
        }
        int current = living.getPersistentData().getInt(WP_BURN_TICKS_TAG);
        living.getPersistentData().putInt(WP_BURN_TICKS_TAG, Math.max(current, ticks));
    }

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity living = event.getEntity();
        if (living.level().isClientSide) {
            return;
        }

        CompoundTag data = living.getPersistentData();
        int ticks = data.getInt(WP_BURN_TICKS_TAG);
        if (ticks > 0) {
            data.putInt(WP_BURN_TICKS_TAG, ticks - 1);
        }
    }

    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }

        LivingEntity living = event.getEntity();
        Entity direct = event.getSource().getDirectEntity();
        if (direct instanceof HydraWhitePhosphorusRocketProjectileEntity) {
            markWhitePhosphorusBurn(living, DIRECT_WP_BURN_TICKS);
            living.setSecondsOnFire(DIRECT_WP_FIRE_SECONDS);
            return;
        }

        if (direct != null && direct.getType() == CrustyChunksModEntities.PHOSPHORUS_PARTICLE.get()) {
            markWhitePhosphorusBurn(living, DIRECT_WP_BURN_TICKS);
            living.setSecondsOnFire(DIRECT_WP_FIRE_SECONDS);
            return;
        }

        if ((event.getSource().is(DamageTypes.ON_FIRE) || event.getSource().is(DamageTypes.IN_FIRE))
                && living.getPersistentData().getInt(WP_BURN_TICKS_TAG) > 0) {
            event.setAmount(event.getAmount() + EXTRA_WP_FIRE_TICK_DAMAGE);
        }
    }
}
