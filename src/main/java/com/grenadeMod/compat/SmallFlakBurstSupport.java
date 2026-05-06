package com.grenadeMod.compat;

import net.mcreator.crustychunks.entity.HVParticleProjectileEntity;
import net.mcreator.crustychunks.init.CrustyChunksModEntities;
import net.mcreator.crustychunks.procedures.DamagesProcedure;
import net.mcreator.crustychunks.procedures.HeavyCrackProcedureProcedure;
import net.mcreator.crustychunks.procedures.MicroExplosionProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class SmallFlakBurstSupport {
    private static final String TAG_CUSTOM_SMALL_FLAK = "WT_CustomSmallFlak";
    private static final String TAG_HANDLED = "WT_CustomSmallFlakHandled";

    private static final int FRAGMENT_COUNT = 7;
    private static final float FRAGMENT_DAMAGE = 5.0F;
    private static final float FRAGMENT_SPEED = 5.0F;
    private static final float FRAGMENT_INACCURACY = 22.0F;

    private static final TagKey<Block> BREAKABLE_METAL = BlockTags.create(new ResourceLocation("crusty_chunks", "breakable_metal"));
    private static final TagKey<Block> ALUMINUM_ARMOR = BlockTags.create(new ResourceLocation("crusty_chunks", "aluminum_armor_blocks"));

    private SmallFlakBurstSupport() {}

    public static void mark(Entity entity) {
        entity.getPersistentData().putBoolean(TAG_CUSTOM_SMALL_FLAK, true);
    }

    public static boolean isMarked(Entity entity) {
        return entity != null && entity.getPersistentData().getBoolean(TAG_CUSTOM_SMALL_FLAK);
    }

    private static boolean isHandled(Entity entity) {
        return entity != null && entity.getPersistentData().getBoolean(TAG_HANDLED);
    }

    private static void markHandled(Entity entity) {
        entity.getPersistentData().putBoolean(TAG_HANDLED, true);
    }

    public static boolean handleImpact(LevelAccessor world, double x, double y, double z, Entity source) {
        if (!isMarked(source) || isHandled(source)) {
            return false;
        }

        return handlePreciseImpact(world, new Vec3(x, y, z), source, null);
    }

    public static boolean handlePreciseImpact(LevelAccessor world, Vec3 impactPos, Entity source, HitResult hitResult) {
        if (!isMarked(source) || isHandled(source)) {
            return false;
        }

        markHandled(source);

        BlockPos struckPos = null;
        if (hitResult instanceof BlockHitResult blockHit) {
            struckPos = blockHit.getBlockPos();
        } else if (impactPos != null) {
            struckPos = BlockPos.containing(impactPos);
        }

        Vec3 motion = source.getDeltaMovement();
        Vec3 forward = motion.lengthSqr() > 1.0E-6D ? motion.normalize() : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 burstPos = impactPos != null ? impactPos.subtract(forward.scale(0.08D)) : source.position();
        Entity owner = source instanceof Projectile projectile ? projectile.getOwner() : null;

        damageImpactBlock(world, burstPos, struckPos);

        if (world instanceof ServerLevel serverLevel) {
            for (int i = 0; i < FRAGMENT_COUNT; i++) {
                spawnFragment(serverLevel, burstPos, motion, owner);
            }

            MicroExplosionProcedure.execute(serverLevel, burstPos.x, burstPos.y, burstPos.z);

            if (!source.isRemoved()) {
                source.discard();
            }
        } else if (!source.isRemoved()) {
            source.discard();
        }

        return true;
    }

    private static void damageImpactBlock(LevelAccessor world, Vec3 impactPos, BlockPos struckPos) {
        if (impactPos != null) {
            DamagesProcedure.execute(world, impactPos.x, impactPos.y, impactPos.z);
            HeavyCrackProcedureProcedure.execute(world, impactPos.x, impactPos.y, impactPos.z);
        }

        if (struckPos == null) {
            return;
        }

        DamagesProcedure.execute(world, struckPos.getX(), struckPos.getY(), struckPos.getZ());
        HeavyCrackProcedureProcedure.execute(world, struckPos.getX(), struckPos.getY(), struckPos.getZ());

        if (world.getBlockState(struckPos).is(BREAKABLE_METAL) || world.getBlockState(struckPos).is(ALUMINUM_ARMOR)) {
            world.destroyBlock(struckPos, false);
        }
    }

    private static void spawnFragment(ServerLevel level, Vec3 burstPos, Vec3 motion, Entity owner) {
        Vec3 shootVector = motion;
        if (shootVector.lengthSqr() < 1.0E-6D) {
            shootVector = new Vec3(0.0D, 1.0D, 0.0D);
        }

        HVParticleProjectileEntity fragment =
                new HVParticleProjectileEntity(CrustyChunksModEntities.HV_PARTICLE_PROJECTILE.get(), level);
        fragment.setPos(burstPos.x, burstPos.y, burstPos.z);
        if (owner != null) {
            fragment.setOwner(owner);
        }
        fragment.setBaseDamage(FRAGMENT_DAMAGE);
        fragment.setKnockback(1);
        fragment.setCritArrow(true);
        fragment.setNoGravity(true);
        fragment.shoot(shootVector.x, shootVector.y, shootVector.z, FRAGMENT_SPEED, FRAGMENT_INACCURACY);
        level.addFreshEntity(fragment);
    }
}
