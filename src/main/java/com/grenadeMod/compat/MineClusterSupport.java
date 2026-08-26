package com.grenadeMod.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.mcreator.crustychunks.init.CrustyChunksModParticleTypes;
import net.mcreator.crustychunks.procedures.ProjectilelibsProcedure;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

public final class MineClusterSupport {
    public static final int NATIVE_CLUSTER_DISPENSE_TICK = 30;
    public static final int NATIVE_CLUSTER_BOMBLET_COUNT = 8;
    public static final float NATIVE_CLUSTER_INACCURACY = 12.0F;
    private static final ResourceLocation LAND_MINE_ID = new ResourceLocation("crusty_chunks", "land_mine");
    private static final ResourceLocation MINE_PLACE_SOUND_ID = new ResourceLocation("minecraft", "block.muddy_mangrove_roots.break");
    private static final ResourceLocation ROCKET_FLIGHT_SOUND_ID = new ResourceLocation("crusty_chunks", "rocketflight");
    private static final ResourceLocation ROCKET_FAR_SOUND_ID = new ResourceLocation("crusty_chunks", "rocketfar");

    private MineClusterSupport() {}

    public static boolean placeMineAtImpact(ServerLevel level, BlockHitResult hit, Entity entity) {
        if (level == null || hit == null) return false;
        BlockPos direct = hit.getBlockPos().relative(hit.getDirection());
        if (tryPlaceFromAnchor(level, direct)) return true;
        BlockPos aroundHit = BlockPos.containing(hit.getLocation());
        if (tryPlaceFromAnchor(level, aroundHit) || tryPlaceAroundAnchor(level, hit.getBlockPos(), 4)) return true;

        Vec3 worldImpact = tryResolveVsWorld(level, hit.getLocation());
        if (tryPlaceAroundAnchor(level, BlockPos.containing(worldImpact), 4)) return true;
        return tryPlaceNearEntity(level, entity);
    }

    public static boolean tryPlaceNearEntity(ServerLevel level, Entity entity) {
        BlockPos base = BlockPos.containing(entity.getX(), entity.getY(), entity.getZ());
        if (tryPlaceAroundAnchor(level, base, 3)) return true;

        Vec3 vsWorld = tryResolveVsWorld(level, entity.position());
        BlockPos vsBase = BlockPos.containing(vsWorld);
        if (!vsBase.equals(base)) {
            if (tryPlaceAroundAnchor(level, vsBase, 3)) return true;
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

    /** Mirrors Warium's cluster procedures, substituting mine bomblets only at the final dispense step. */
    public static void spawnMineClusterBomblets(ServerLevel level, Vec3 pos, Vec3 motion, float fallbackSpeed, float inaccuracy) {
        if (level == null || pos == null) return;

        Vec3 dir = motion == null ? Vec3.ZERO : motion;
        double speed = dir.length();
        if (speed < 1.0E-4D) {
            dir = new Vec3(0.0D, -1.0D, 0.0D);
            speed = Math.max(0.15D, fallbackSpeed);
        }

        for (int i = 0; i < NATIVE_CLUSTER_BOMBLET_COUNT; i++) {
            MineClusterBombletEntity p = MineClusterBombletEntity.create(level);
            p.setPos(pos.x, pos.y, pos.z);
            p.shoot(dir.x, dir.y, dir.z, (float) speed, inaccuracy);
            level.addFreshEntity(p);
        }
    }

    public static void emitNativeClusterRocketFlightEffects(ServerLevel level, Entity rocket, double time) {
        Vec3 pos = rocket.position();
        for (int i = 0; i < 4; i++) {
            level.sendParticles(CrustyChunksModParticleTypes.CAMP_SMOKE.get(),
                    pos.x + Mth.nextDouble(level.getRandom(), -0.1D, 0.1D),
                    pos.y + Mth.nextDouble(level.getRandom(), -0.1D, 0.1D),
                    pos.z + Mth.nextDouble(level.getRandom(), -0.1D, 0.1D),
                    1, 0.0D, 0.0D, 0.0D, 0.0D);
        }
        level.sendParticles(CrustyChunksModParticleTypes.ROCKET_FLAME.get(), pos.x, pos.y, pos.z,
                1, rocket.getDeltaMovement().x, rocket.getDeltaMovement().y, rocket.getDeltaMovement().z, 0.0D);
        level.sendParticles(ParticleTypes.SMOKE, pos.x, pos.y, pos.z, 1, 0.1D, 0.1D, 0.1D, 0.01D);

        if (time / 5.0D == Math.round(time / 5.0D)) {
            float pitch = (float) (1.4D - time / NATIVE_CLUSTER_DISPENSE_TICK);
            playRocketSound(level, BlockPos.containing(pos), ROCKET_FLIGHT_SOUND_ID, 15.0F, pitch);
            if (time / 10.0D == Math.round(time / 10.0D)) {
                playRocketSound(level, BlockPos.containing(pos), ROCKET_FAR_SOUND_ID, 40.0F, pitch);
            }
        }
    }

    public static Vec3 applyNativeClusterRocketThrust(Vec3 motion) {
        return motion.scale(1.0D + 0.02D * ProjectilelibsProcedure.execute());
    }

    private static void playRocketSound(ServerLevel level, BlockPos pos, ResourceLocation soundId, float volume, float pitch) {
        var sound = ForgeRegistries.SOUND_EVENTS.getValue(soundId);
        if (sound != null) level.playSound(null, pos, sound, SoundSource.NEUTRAL, volume, pitch);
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

    private static boolean tryPlaceAroundAnchor(ServerLevel level, BlockPos anchor, int radius) {
        if (anchor == null) return false;
        int[] yOffsets = {0, 1, -1, 2, -2, -3};
        for (int r = 0; r <= radius; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (r > 0 && Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    for (int dy : yOffsets) {
                        if (tryPlaceLandMine(level, anchor.offset(dx, dy, dz))) return true;
                    }
                }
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
