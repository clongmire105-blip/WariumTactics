package com.grenadeMod.compat;

import net.mcreator.crustychunks.entity.SmallBombProjectileEntity;
import net.mcreator.crustychunks.init.CrustyChunksModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

public final class MineClusterSupport {
    public static final String NBT_MINE_CLUSTER = "WT_MineCluster";
    private static final ResourceLocation LAND_MINE_ID = new ResourceLocation("crusty_chunks", "land_mine");
    private static final ResourceLocation MINE_PLACE_SOUND_ID = new ResourceLocation("minecraft", "block.muddy_mangrove_roots.break");

    private MineClusterSupport() {}

    public static boolean isMineCluster(Entity entity) {
        return entity != null && entity.getPersistentData().getBoolean(NBT_MINE_CLUSTER);
    }

    public static void markMineCluster(Entity entity) {
        if (entity != null) entity.getPersistentData().putBoolean(NBT_MINE_CLUSTER, true);
    }

    public static void copyMineClusterTag(Entity from, Entity to) {
        if (isMineCluster(from)) markMineCluster(to);
    }

    public static boolean handleTaggedSmallBombBlockHit(BlockHitResult hit, Entity entity) {
        if (!isMineCluster(entity) || !(entity.level() instanceof ServerLevel level) || hit == null) return false;

        BlockPos direct = hit.getBlockPos().relative(hit.getDirection());
        if (tryPlaceFromAnchor(level, direct)) {
            entity.discard();
            return true;
        }

        BlockPos aroundHit = BlockPos.containing(hit.getLocation());
        if (tryPlaceFromAnchor(level, aroundHit)) {
            entity.discard();
            return true;
        }

        if (tryPlaceNearEntity(level, entity)) {
            entity.discard();
            return true;
        }
        return false;
    }

    public static boolean tryPlaceNearEntity(ServerLevel level, Entity entity) {
        BlockPos base = BlockPos.containing(entity.getX(), entity.getY(), entity.getZ());
        if (tryPlaceFromAnchor(level, base) || tryPlaceFromAnchor(level, base.below()) || tryPlaceFromAnchor(level, base.above())) return true;

        Vec3 vsWorld = tryResolveVsWorld(level, entity.position());
        BlockPos vsBase = BlockPos.containing(vsWorld);
        if (!vsBase.equals(base)) {
            if (tryPlaceFromAnchor(level, vsBase) || tryPlaceFromAnchor(level, vsBase.below()) || tryPlaceFromAnchor(level, vsBase.above())) return true;
        }
        return false;
    }

    private static Vec3 tryResolveVsWorld(ServerLevel level, Vec3 pos) {
        if (level == null || pos == null || !ModList.get().isLoaded("valkyrienskies")) return pos;
        try {
            return ValkyrienSkiesHelper.toWorldCoordinates(level, pos);
        } catch (Throwable ignored) {
            return pos;
        }
    }

    public static void spawnMineClusterBomblets(ServerLevel level, BlockPos pos, Direction direction, double yOffset) {
        if (level == null || pos == null || direction == null) return;
        spawnMineClusterBomblets(level, new Vec3(pos.getX() + 0.5D, pos.getY() + yOffset, pos.getZ() + 0.5D),
                new Vec3(direction.getStepX(), direction.getStepY(), direction.getStepZ()), 0.3f, 30.0f);
    }

    public static void spawnMineClusterBomblets(ServerLevel level, Vec3 pos, Vec3 motion, float fallbackSpeed, float inaccuracy) {
        if (level == null || pos == null) return;

        Vec3 dir = motion == null ? Vec3.ZERO : motion;
        double speed = dir.length();
        if (speed < 1.0E-4D) {
            dir = new Vec3(0.0D, -1.0D, 0.0D);
            speed = Math.max(0.15D, fallbackSpeed);
        }

        for (int i = 0; i < 4; i++) {
            SmallBombProjectileEntity p = new SmallBombProjectileEntity(CrustyChunksModEntities.SMALL_BOMB_PROJECTILE.get(), level);
            p.setPos(pos.x, pos.y, pos.z);
            markMineCluster(p);
            p.shoot(dir.x, dir.y, dir.z, (float) speed, inaccuracy);
            level.addFreshEntity(p);
        }
    }

    private static boolean tryPlaceFromAnchor(ServerLevel level, BlockPos anchor) {
        if (tryPlaceLandMine(level, anchor) || tryPlaceLandMine(level, anchor.above()) || tryPlaceLandMine(level, anchor.below())) return true;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                BlockPos p = anchor.offset(dx, 0, dz);
                if (tryPlaceLandMine(level, p) || tryPlaceLandMine(level, p.above()) || tryPlaceLandMine(level, p.below()) || tryPlaceLandMine(level, p.below(2))) return true;
            }
        }
        return false;
    }

    private static boolean tryPlaceLandMine(ServerLevel level, BlockPos pos) {
        Block mineBlock = ForgeRegistries.BLOCKS.getValue(LAND_MINE_ID);
        if (mineBlock == null) return false;
        BlockState existing = level.getBlockState(pos);
        if (!existing.canBeReplaced()) return false;
        BlockPos supportPos = pos.below();
        BlockState support = level.getBlockState(supportPos);
        if (support.isAir() || !support.isFaceSturdy(level, supportPos, Direction.UP)) return false;
        BlockState mineState = mineBlock.defaultBlockState();
        if (mineState.hasProperty(BlockStateProperties.WATERLOGGED)) {
            mineState = mineState.setValue(BlockStateProperties.WATERLOGGED, level.getFluidState(pos).getType() == Fluids.WATER);
        }
        boolean placed = level.setBlock(pos, mineState, 3);
        if (placed) {
            var sound = ForgeRegistries.SOUND_EVENTS.getValue(MINE_PLACE_SOUND_ID);
            if (sound != null) {
                level.playSound(null, pos, sound, SoundSource.BLOCKS, 1.0f, Mth.nextFloat(level.getRandom(), 0.9f, 1.1f));
            }
        }
        return placed;
    }
}
