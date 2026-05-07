package com.grenadeMod.mixin;

import com.grenadeMod.ModBlocks;
import com.grenadeMod.compat.MineClusterLaunchContextHolder;
import com.grenadeMod.compat.MineClusterSupport;
import com.grenadeMod.compat.MineClusterWarheadContent;
import com.grenadeMod.compat.StrikeWarheadContent;
import com.grenadeMod.compat.rscamera.RsCameraAimLinkSavedData;
import com.grenadeMod.compat.rscamera.RsCameraBlockEntity;
import com.grenadeMod.compat.rscamera.RsCameraViewState;
import net.mcreator.crustychunks.entity.ClusterBombProjectileEntity;
import net.mcreator.crustychunks.entity.ClusterRocketEntity;
import net.mcreator.crustychunks.entity.RocketEntity;
import net.mcreator.crustychunks.init.CrustyChunksModBlocks;
import net.mcreator.crustychunks.init.CrustyChunksModEntities;
import net.mcreator.crustychunks.procedures.OffsetReturnProcedure;
import net.mcreator.crustychunks.procedures.OrdinanceCorePowerProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;
import java.util.UUID;

@Mixin(value = OrdinanceCorePowerProcedure.class, remap = false)
public abstract class OrdinanceCorePowerProcedureMixin {
    private static final String NBT_FLAG = "WT_HeavyStrike";
    private static final String NBT_GUIDED = "WT_Guided";
    private static final String NBT_CONTROLLER = "WT_Controller";
    private static final String NBT_LAST_TICK = "WT_HS_LastLaunchTick";
    private static final long COOLDOWN_TICKS = 20L;

    private static final ResourceLocation AIMER_ID = new ResourceLocation("crusty_chunks", "aimer");
    private static final ResourceLocation ORDINANCE_THRUSTER_ID = new ResourceLocation("crusty_chunks", "ordinance_thruster");
    private static final ResourceLocation ORDINANCE_CONTROLLER_ID = new ResourceLocation("crusty_chunks", "ordinance_controller");
    private static final ResourceLocation HEAVY_LAUNCH_SOUND_ID = new ResourceLocation("crusty_chunks", "heavylaunch");

    private static final float INITIAL_SHOOT_SPEED = 2.0f * 0.8f;

    private static boolean isHoldingAimer(ServerPlayer p) {
        ItemStack a = p.getMainHandItem();
        ItemStack b = p.getOffhandItem();
        ResourceLocation ka = ForgeRegistries.ITEMS.getKey(a.getItem());
        ResourceLocation kb = ForgeRegistries.ITEMS.getKey(b.getItem());
        return (ka != null && ka.equals(AIMER_ID)) || (kb != null && kb.equals(AIMER_ID));
    }

    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wariumtactics$heavyStrikeOverrideAndMineClusterContext(LevelAccessor world, double x, double y, double z, BlockState state, CallbackInfo ci) {
        MineClusterLaunchContextHolder.clear();
        if (!(world instanceof ServerLevel level)) return;

        BlockPos corePos = BlockPos.containing(x, y, z);
        Direction launchDir = getOrdinanceLaunchDirection(state);
        BlockPos headPos = corePos.relative(launchDir);
        BlockState headState = level.getBlockState(headPos);

        if (headState.getBlock() == ModBlocks.DROP_FUEL_TANK.get()) {
            jettisonDropFuelTank(level, corePos, headPos);
            ci.cancel();
            return;
        }

        boolean isHeavyStrike = headState.getBlock() == StrikeWarheadContent.ORDINANCE_HEAVY_STRIKE_WARHEAD_BLOCK.get();
        boolean isMineCluster = headState.getBlock() == MineClusterWarheadContent.ORDINANCE_MINE_CLUSTER_WARHEAD_BLOCK.get();
        if (!isHeavyStrike && !isMineCluster) return;
        if (!matchesOrdinanceOrientation(state, headState)) return;

        BlockPos rearPos = corePos.relative(launchDir.getOpposite());
        ResourceLocation rearId = ForgeRegistries.BLOCKS.getKey(level.getBlockState(rearPos).getBlock());

        if (isMineCluster) {
            boolean validRear = ORDINANCE_THRUSTER_ID.equals(rearId)
                    || rearId != null && rearId.equals(new ResourceLocation("crusty_chunks", "ordinance_fins"));
            if (validRear) {
                MineClusterLaunchContextHolder.activate(corePos);
            }
            return;
        }

        if (!isHeavyStrike || !ORDINANCE_THRUSTER_ID.equals(rearId)) return;

        BlockEntity be = level.getBlockEntity(corePos);
        long now = level.getGameTime();
        if (be != null) {
            long last = be.getPersistentData().getLong(NBT_LAST_TICK);
            if (now - last < COOLDOWN_TICKS) {
                ci.cancel();
                return;
            }
            be.getPersistentData().putLong(NBT_LAST_TICK, now);
            be.setChanged();
        }

        Vec3 dirVec = new Vec3(launchDir.getStepX(), launchDir.getStepY(), launchDir.getStepZ()).normalize();
        Vec3 spawn = computeWariumLikeSpawn(level, corePos, launchDir);
        RocketEntity rocket = new RocketEntity(CrustyChunksModEntities.ROCKET.get(), spawn.x, spawn.y, spawn.z, level);
        ServerPlayer controller = findViewingCameraController(level, corePos);
        double best = Double.MAX_VALUE;

        for (ServerPlayer p : level.players()) {
            double d2 = p.distanceToSqr(spawn.x, spawn.y, spawn.z);
            if (controller == null && d2 <= (96.0 * 96.0) && isHoldingAimer(p) && d2 < best) {
                best = d2;
                controller = p;
            }
        }
        if (controller == null) {
            for (ServerPlayer p : level.players()) {
                double d2 = p.distanceToSqr(spawn.x, spawn.y, spawn.z);
                if (d2 <= (96.0 * 96.0) && d2 < best) {
                    best = d2;
                    controller = p;
                }
            }
        }
        if (controller != null) {
            rocket.setOwner(controller);
            rocket.getPersistentData().putUUID(NBT_CONTROLLER, controller.getUUID());
        }

        rocket.getPersistentData().putBoolean(NBT_FLAG, true);
        rocket.getPersistentData().putBoolean(NBT_GUIDED, true);
        // The RS-camera rocket guidance path uses LX/LY/LZ to prove this rocket came from a camera-linked core.
        // Without these keys, RocketEntityGuidanceMixin falls back to the player's held aimer/look vector.
        rocket.getPersistentData().putDouble("LX", corePos.getX());
        rocket.getPersistentData().putDouble("LY", corePos.getY());
        rocket.getPersistentData().putDouble("LZ", corePos.getZ());
        rocket.shoot(dirVec.x, dirVec.y, dirVec.z, INITIAL_SHOOT_SPEED, 0.0f);
        rocket.setNoGravity(true);
        rocket.hasImpulse = true;
        level.addFreshEntity(rocket);
        consumeOrdinanceAssembly(level, corePos, headPos, rearPos, state);
        playHeavyLaunch(level, corePos);
        ci.cancel();
    }

    @Redirect(
            method = "execute",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;m_60734_()Lnet/minecraft/world/level/block/Block;"),
            remap = false
    )
    private static Block wariumtactics$treatMineClusterAsNativeClusterWarhead(BlockState queriedState, LevelAccessor world, double x, double y, double z, BlockState state) {
        Block actual = queriedState.getBlock();
        if (MineClusterLaunchContextHolder.isActive() && actual == MineClusterWarheadContent.ORDINANCE_MINE_CLUSTER_WARHEAD_BLOCK.get()) {
            return CrustyChunksModBlocks.ORDINANCE_CLUSTER_WARHEAD.get();
        }
        return actual;
    }

    @Redirect(
            method = "execute",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;m_7967_(Lnet/minecraft/world/entity/Entity;)Z"),
            remap = false
    )
    private static boolean wariumtactics$markNativeClusterProjectileAsMineCluster(ServerLevel level, Entity entity, LevelAccessor world, double x, double y, double z, BlockState state) {
        if (MineClusterLaunchContextHolder.isActive() && (entity instanceof ClusterRocketEntity || entity instanceof ClusterBombProjectileEntity)) {
            MineClusterSupport.markMineCluster(entity);
            boolean added = level.addFreshEntity(entity);
            MineClusterLaunchContextHolder.clear();
            return added;
        }
        return level.addFreshEntity(entity);
    }

    @Inject(method = "execute", at = @At("RETURN"), remap = false)
    private static void wariumtactics$clearMineClusterContext(LevelAccessor world, double x, double y, double z, BlockState state, CallbackInfo ci) {
        MineClusterLaunchContextHolder.clear();
    }

    private static ServerPlayer findViewingCameraController(ServerLevel level, BlockPos weaponPos) {
        if (level == null || weaponPos == null) return null;
        try {
            BlockPos cameraPos = RsCameraAimLinkSavedData.get(level).getCameraForWeapon(weaponPos);
            if (cameraPos == null) return null;

            if (!(level.getBlockEntity(cameraPos) instanceof RsCameraBlockEntity camBe)) return null;
            if (!camBe.hasRemoteWeaponsComputerUpgrade() || !camBe.hasLaserDesignatorUpgrade()) return null;

            for (Map.Entry<UUID, RsCameraViewState.Entry> entry : RsCameraViewState.getViewingEntries()) {
                RsCameraViewState.Entry view = entry.getValue();
                if (view == null) continue;
                if (!view.cameraDim().equals(level.dimension())) continue;
                if (!view.cameraPos().equals(cameraPos)) continue;
                return level.getServer().getPlayerList().getPlayer(entry.getKey());
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void playHeavyLaunch(ServerLevel level, BlockPos pos) {
        var heavyLaunch = ForgeRegistries.SOUND_EVENTS.getValue(HEAVY_LAUNCH_SOUND_ID);
        if (heavyLaunch != null) {
            level.playSound(null, pos, heavyLaunch, SoundSource.NEUTRAL, 15.0f, Mth.nextFloat(level.getRandom(), 0.9f, 1.2f));
        } else {
            level.playSound(null, pos, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.NEUTRAL, 15.0f, Mth.nextFloat(level.getRandom(), 0.9f, 1.2f));
        }
    }

    private static Vec3 computeWariumLikeSpawn(ServerLevel level, BlockPos corePos, Direction launchDir) {
        double sx = corePos.getX() + 0.5D;
        double sz = corePos.getZ() + 0.5D;
        double sy = launchDir == Direction.UP
                ? corePos.getY() + 3.0D
                : launchDir == Direction.DOWN
                ? corePos.getY() - 3.0D
                : corePos.getY() + OffsetReturnProcedure.execute(level, corePos.getX(), corePos.getY(), corePos.getZ());
        return new Vec3(sx, sy, sz);
    }

    private static Direction getOrdinanceLaunchDirection(BlockState coreState) {
        if (coreState != null && coreState.hasProperty(BlockStateProperties.ATTACH_FACE) && coreState.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            var face = coreState.getValue(BlockStateProperties.ATTACH_FACE);
            var horiz = coreState.getValue(BlockStateProperties.HORIZONTAL_FACING);
            if (face == net.minecraft.world.level.block.state.properties.AttachFace.FLOOR) return Direction.UP;
            if (face == net.minecraft.world.level.block.state.properties.AttachFace.CEILING) return Direction.DOWN;
            return horiz;
        }
        return Direction.UP;
    }

    private static boolean matchesOrdinanceOrientation(BlockState core, BlockState head) {
        if (core == null || head == null) return true;
        if (!core.hasProperty(BlockStateProperties.ATTACH_FACE) || !core.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return true;
        if (!head.hasProperty(BlockStateProperties.ATTACH_FACE) || !head.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return true;
        return core.getValue(BlockStateProperties.ATTACH_FACE) == head.getValue(BlockStateProperties.ATTACH_FACE)
                && core.getValue(BlockStateProperties.HORIZONTAL_FACING) == head.getValue(BlockStateProperties.HORIZONTAL_FACING);
    }

    private static void consumeOrdinanceAssembly(ServerLevel level, BlockPos corePos, BlockPos headPos, BlockPos thrusterPos, BlockState coreState) {
        CompoundTag oldBeTag = null;
        BlockEntity oldBe = level.getBlockEntity(corePos);
        if (oldBe != null) oldBeTag = oldBe.saveWithFullMetadata();

        level.setBlock(headPos, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(thrusterPos, Blocks.AIR.defaultBlockState(), 3);

        Block controllerBlock = ForgeRegistries.BLOCKS.getValue(ORDINANCE_CONTROLLER_ID);
        if (controllerBlock == null) {
            level.setBlock(corePos, Blocks.AIR.defaultBlockState(), 3);
            return;
        }

        BlockState newState = controllerBlock.defaultBlockState();
        for (var entry : coreState.getValues().entrySet()) {
            if (newState.hasProperty(entry.getKey())) {
                try {
                    newState = copyProperty(newState, entry.getKey(), entry.getValue());
                } catch (Throwable ignored) {}
            }
        }

        level.setBlock(corePos, newState, 3);

        if (oldBeTag != null) {
            BlockEntity newBe = level.getBlockEntity(corePos);
            if (newBe != null) {
                try {
                    newBe.load(oldBeTag);
                    newBe.setChanged();
                } catch (Throwable ignored) {}
            }
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockState copyProperty(BlockState state, net.minecraft.world.level.block.state.properties.Property prop, Comparable value) {
        return state.setValue(prop, value);
    }

    private static void jettisonDropFuelTank(ServerLevel level, BlockPos corePos, BlockPos tankPos) {
        ItemStack tankStack;
        BlockEntity be = level.getBlockEntity(tankPos);
        if (be instanceof com.grenadeMod.compat.fuel.DropFuelTankBlockEntity tankBe) {
            tankStack = tankBe.toItemStack();
        } else {
            tankStack = new ItemStack(ModBlocks.DROP_FUEL_TANK_ITEM.get());
        }
        Block.popResource(level, tankPos, tankStack);

        BlockState coreState = level.getBlockState(corePos);
        ResourceLocation coreId = ForgeRegistries.BLOCKS.getKey(coreState.getBlock());
        if (coreId != null && coreId.toString().equals("crusty_chunks:ordinance_core")) {
            Block.popResource(level, corePos, new ItemStack(coreState.getBlock()));
        }

        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
            BlockPos p = corePos.offset(dx, dy, dz);
            BlockState bs = level.getBlockState(p);
            ResourceLocation bid = ForgeRegistries.BLOCKS.getKey(bs.getBlock());
            if (bid != null && bid.toString().equals("crusty_chunks:ordinance_fins")) {
                Block.popResource(level, p, new ItemStack(bs.getBlock()));
                level.removeBlock(p, false);
            }
        }

        level.removeBlock(tankPos, false);
        level.removeBlock(corePos, false);
        var click = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("minecraft", "block.lever.click"));
        if (click != null) {
            level.playSound(null, corePos, click, SoundSource.BLOCKS, 0.7f, 1.0f);
        }
    }
}
