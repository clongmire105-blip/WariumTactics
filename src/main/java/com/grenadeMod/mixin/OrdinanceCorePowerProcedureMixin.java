package com.grenadeMod.mixin;

import com.grenadeMod.ModBlocks;
import com.grenadeMod.compat.MineClusterWarheadContent;
import com.grenadeMod.compat.MineClusterRocketEntity;
import com.grenadeMod.compat.MineClusterBombEntity;
import com.grenadeMod.compat.StrikeOrdinanceMissileEntity;
import com.grenadeMod.compat.StrikeWarheadContent;
import com.grenadeMod.compat.tvmissile.TvOrdinanceContent;
import com.grenadeMod.compat.tvmissile.TvOrdinanceMissileEntity;
import com.grenadeMod.compat.tvmissile.TvOrdinanceBombEntity;
import com.grenadeMod.compat.ValkyrienSkiesHelper;
import com.grenadeMod.compat.laserdesignator.LaserDesignation;
import com.grenadeMod.compat.laserdesignator.LaserDesignationWeaponSupport;
import com.grenadeMod.compat.rscamera.RsCameraAimLinkSavedData;
import com.grenadeMod.compat.rscamera.RsCameraBlockEntity;
import com.grenadeMod.compat.rscamera.RsCameraViewState;
import net.mcreator.crustychunks.entity.RocketEntity;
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
import net.minecraftforge.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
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
    private static final String NBT_TRIGGER = "Trigger";


    private static final ResourceLocation AIMER_ID = new ResourceLocation("crusty_chunks", "aimer");
    private static final ResourceLocation ORDINANCE_THRUSTER_ID = new ResourceLocation("crusty_chunks", "ordinance_thruster");
    private static final ResourceLocation ORDINANCE_FINS_ID = new ResourceLocation("crusty_chunks", "ordinance_fins");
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
        if (!(world instanceof ServerLevel level)) return;

        BlockPos corePos = BlockPos.containing(x, y, z);
        Direction launchDir = getOrdinanceLaunchDirection(state);
        BlockPos headPos = corePos.relative(launchDir);
        BlockState headState = level.getBlockState(headPos);

        // A vertical block assembly can retain an arbitrary horizontal-facing value.
        // If the state-derived side is empty, locate the complete TV assembly by its
        // physical nose/core/rear layout instead of rejecting a valid vertical launcher.
        if (!isSupportedWarhead(headState)) {
            Direction detectedTvDirection = findTvAssemblyDirection(level, corePos, state, launchDir);
            if (detectedTvDirection != null) {
                launchDir = detectedTvDirection;
                headPos = corePos.relative(launchDir);
                headState = level.getBlockState(headPos);
            }
        }

        boolean isHeavyStrike = headState.getBlock() == StrikeWarheadContent.ORDINANCE_HEAVY_STRIKE_WARHEAD_BLOCK.get();
        boolean isTvOrdinance = headState.getBlock() == TvOrdinanceContent.TV_ORDINANCE_NOSE_WARHEAD_BLOCK.get();
        boolean isMineCluster = headState.getBlock() == MineClusterWarheadContent.ORDINANCE_MINE_CLUSTER_WARHEAD_BLOCK.get();
        if (!isHeavyStrike && !isTvOrdinance && !isMineCluster) return;
        if (!matchesOrdinanceOrientation(state, headState)) return;

        BlockPos rearPos = corePos.relative(launchDir.getOpposite());
        ResourceLocation rearId = ForgeRegistries.BLOCKS.getKey(level.getBlockState(rearPos).getBlock());

        if (isMineCluster) {
            boolean rocketAssembly = ORDINANCE_THRUSTER_ID.equals(rearId);
            boolean bombAssembly = ORDINANCE_FINS_ID.equals(rearId);
            if ((!rocketAssembly && !bombAssembly) || !hasTvLaunchIntent(level, corePos)) return;

            Vec3 spawn = toWorldLaunchPosition(level, corePos, computeWariumLikeSpawn(level, corePos, launchDir));
            if (rocketAssembly) {
                Vec3 localDirection = getNativeClusterRocketDirection(level, corePos, launchDir);
                Vec3 direction = toWorldLaunchDirection(level, corePos, localDirection);
                MineClusterRocketEntity.launch(level, spawn, direction);
            } else {
                Vec3 localDirection = new Vec3(launchDir.getStepX(), launchDir.getStepY() - 1.0D, launchDir.getStepZ());
                Vec3 direction = toWorldLaunchDirection(level, corePos, localDirection);
                MineClusterBombEntity.launch(level, spawn, direction);
            }
            clearTvLaunchIntent(level, corePos);
            consumeNativeClusterAssembly(level, corePos, headPos, rearPos);
            if (rocketAssembly) playHeavyLaunch(level, corePos);
            else playNativeBombDrop(level, corePos);
            ci.cancel();
            return;
        }

        if (isTvOrdinance) {
            boolean tvMissileAssembly = ORDINANCE_THRUSTER_ID.equals(rearId);
            boolean tvBombAssembly = ORDINANCE_FINS_ID.equals(rearId);
            if (!tvMissileAssembly && !tvBombAssembly) return;

            // Do not treat passive block updates/linking updates as a launch command.
            // Warium/Valkyrien Warium can call OrdinanceCorePowerProcedure when the core is merely
            // linked to a vehicle control node or when the finished assembly receives a neighbor update.
            // For the TV nose we only launch on a real fire/drop intent: either the Warium control trigger
            // persistent-data value is positive, or the assembled core is receiving redstone power.
            if (!hasTvLaunchIntent(level, corePos)) {
                return;
            }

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

            Vec3 localSpawn = computeWariumLikeSpawn(level, corePos, launchDir);

            Vec3 localDirVec = new Vec3(launchDir.getStepX(), launchDir.getStepY(), launchDir.getStepZ()).normalize();
            Vec3 dirVec = toWorldLaunchDirection(level, corePos, localDirVec);
            Vec3 spawn = toWorldLaunchPosition(level, corePos, localSpawn);

            ServerPlayer remoteCameraController = findViewingTvCameraController(level, corePos);
            ServerPlayer controller = remoteCameraController != null
                    ? remoteCameraController
                    : findTvLaunchingController(level, spawn, corePos);
            boolean forceServerPoseCamera = isVsMountedController(controller);
            if (tvBombAssembly) {
                TvOrdinanceBombEntity.launch(level, spawn, dirVec, controller, forceServerPoseCamera);
            } else {
                TvOrdinanceMissileEntity.launch(level, spawn, dirVec, controller, forceServerPoseCamera);
            }
            clearTvLaunchIntent(level, corePos);
            consumeOrdinanceAssembly(level, corePos, headPos, rearPos, state);
            ci.cancel();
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
        StrikeOrdinanceMissileEntity rocket = new StrikeOrdinanceMissileEntity(
                com.grenadeMod.ModEntities.STRIKE_ORDINANCE_MISSILE.get(), spawn.x, spawn.y, spawn.z, level);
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
        int selectedLaserSlot = controller == null ? 0 : LaserDesignationWeaponSupport.readSelectedTargetSlot(controller.getVehicle());
        LaserDesignation laserTarget = LaserDesignationWeaponSupport.selectLaunchTarget(level, corePos, selectedLaserSlot, controller);
        if (controller != null && laserTarget != null) {
            com.grenadeMod.compat.laserdesignator.LaserDesignationServerEvents.notifySlaveLaunch(controller, laserTarget);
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

        if (laserTarget != null && laserTarget.targetPosition() != null) {
            Vec3 laserPos = laserTarget.targetPosition();
            rocket.getPersistentData().putBoolean(LaserDesignationWeaponSupport.NBT_TOP_ATTACK, true);
            rocket.getPersistentData().putLong(LaserDesignationWeaponSupport.NBT_TARGET_SHIP, laserTarget.targetShipId());
            if (laserTarget.designatorPlayer() != null) {
                rocket.getPersistentData().putUUID(LaserDesignationWeaponSupport.NBT_DESIGNATOR, laserTarget.designatorPlayer());
            }
            rocket.getPersistentData().putInt(LaserDesignationWeaponSupport.NBT_FREQUENCY, laserTarget.frequencyHz());
            rocket.getPersistentData().putDouble(LaserDesignationWeaponSupport.NBT_TARGET_X, laserPos.x);
            rocket.getPersistentData().putDouble(LaserDesignationWeaponSupport.NBT_TARGET_Y, laserPos.y);
            rocket.getPersistentData().putDouble(LaserDesignationWeaponSupport.NBT_TARGET_Z, laserPos.z);
            rocket.getPersistentData().putLong(LaserDesignationWeaponSupport.NBT_LAUNCH_TICK, now);
        }

        rocket.shoot(dirVec.x, dirVec.y, dirVec.z, INITIAL_SHOOT_SPEED, 0.0f);
        rocket.setNoGravity(true);
        rocket.hasImpulse = true;
        level.addFreshEntity(rocket);
        consumeOrdinanceAssembly(level, corePos, headPos, rearPos, state);
        playHeavyLaunch(level, corePos);
        ci.cancel();
    }

    private static boolean hasTvLaunchIntent(ServerLevel level, BlockPos corePos) {
        if (level == null || corePos == null) return false;

        BlockEntity be = level.getBlockEntity(corePos);
        if (be != null) {
            CompoundTag tag = be.getPersistentData();
            if (tag.getDouble(NBT_TRIGGER) > 0.0D) {
                return true;
            }
        }

        // Keep redstone-fired ground test rigs working, but do not let control-node link metadata
        // alone fire the missile.
        return level.hasNeighborSignal(corePos);
    }

    private static void clearTvLaunchIntent(ServerLevel level, BlockPos corePos) {
        if (level == null || corePos == null) return;
        BlockEntity be = level.getBlockEntity(corePos);
        if (be == null) return;
        CompoundTag tag = be.getPersistentData();
        if (tag.contains(NBT_TRIGGER)) {
            tag.putDouble(NBT_TRIGGER, 0.0D);
            be.setChanged();
        }
    }

    private static ServerPlayer findTvLaunchingController(ServerLevel level, Vec3 spawn, BlockPos corePos) {
        if (level == null || spawn == null) return null;

        Vec3 localCore = corePos == null ? spawn : Vec3.atCenterOf(corePos);

        ServerPlayer bestAimer = null;
        double bestAimerDist = Double.MAX_VALUE;
        ServerPlayer bestSeated = null;
        double bestSeatedDist = Double.MAX_VALUE;
        ServerPlayer bestAny = null;
        double bestAnyDist = Double.MAX_VALUE;

        for (ServerPlayer player : level.players()) {
            // A player seated on a VS ship can have shipyard-space entity coordinates
            // while the spawned ordnance is already transformed into world space.
            // Compare both frames so the linked controller on the launch ship is found.
            double worldD2 = player.distanceToSqr(spawn.x, spawn.y, spawn.z);
            double localD2 = player.distanceToSqr(localCore.x, localCore.y, localCore.z);
            double d2 = Math.min(worldD2, localD2);
            if (d2 > 128.0D * 128.0D) continue;

            if (isHoldingAimer(player) && d2 < bestAimerDist) {
                bestAimerDist = d2;
                bestAimer = player;
            }

            Entity vehicle = player.getVehicle();
            if (vehicle != null && vehicle.getType() != null) {
                ResourceLocation vehicleId = ForgeRegistries.ENTITY_TYPES.getKey(vehicle.getType());
                if (vehicleId != null && ("valkyrien_warium".equals(vehicleId.getNamespace()) || vehicle.getClass().getName().contains("SeatEntity"))) {
                    if (d2 < bestSeatedDist) {
                        bestSeatedDist = d2;
                        bestSeated = player;
                    }
                }
            }

            if (d2 < bestAnyDist) {
                bestAnyDist = d2;
                bestAny = player;
            }
        }

        if (bestAimer != null) return bestAimer;
        if (bestSeated != null) return bestSeated;
        return bestAny;
    }

    private static boolean isVsMountedController(ServerPlayer controller) {
        if (controller == null || !ModList.get().isLoaded("valkyrienskies")) return false;
        try {
            if (ValkyrienSkiesHelper.getShipMountedToData(controller, 1.0F) != null) {
                return true;
            }
            Entity vehicle = controller.getVehicle();
            if (vehicle != null && ValkyrienSkiesHelper.getShipMountedToData(vehicle, 1.0F) != null) {
                return true;
            }
        } catch (Throwable ignored) {
        }

        Entity vehicle = controller.getVehicle();
        if (vehicle == null || vehicle.getType() == null) return false;
        ResourceLocation vehicleId = ForgeRegistries.ENTITY_TYPES.getKey(vehicle.getType());
        return (vehicleId != null && "valkyrien_warium".equals(vehicleId.getNamespace()))
                || vehicle.getClass().getName().contains("SeatEntity");
    }

    private static ServerPlayer findViewingTvCameraController(ServerLevel level, BlockPos weaponPos) {
        if (level == null || weaponPos == null) return null;
        try {
            BlockPos cameraPos = RsCameraAimLinkSavedData.get(level).getCameraForWeapon(weaponPos);
            if (cameraPos == null) return null;
            if (!(level.getBlockEntity(cameraPos) instanceof RsCameraBlockEntity camera)) return null;
            if (!camera.hasRemoteWeaponsComputerUpgrade()) return null;

            for (Map.Entry<UUID, RsCameraViewState.Entry> entry : RsCameraViewState.getViewingEntries()) {
                RsCameraViewState.Entry view = entry.getValue();
                if (view == null || !view.cameraDim().equals(level.dimension()) || !view.cameraPos().equals(cameraPos)) continue;
                ServerPlayer player = level.getServer().getPlayerList().getPlayer(entry.getKey());
                if (player != null) return player;
            }
        } catch (Throwable ignored) {
        }
        return null;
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

    private static void playNativeBombDrop(ServerLevel level, BlockPos pos) {
        var dryFire = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("crusty_chunks", "dryfire"));
        if (dryFire != null) {
            level.playSound(null, pos, dryFire, SoundSource.NEUTRAL, 2.0F,
                    Mth.nextFloat(level.getRandom(), 0.17F, 0.19F));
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

    private static Vec3 toWorldLaunchPosition(ServerLevel level, BlockPos corePos, Vec3 localSpawn) {
        if (level == null || corePos == null || localSpawn == null) return localSpawn;
        if (!ModList.get().isLoaded("valkyrienskies")) return localSpawn;
        try {
            return ValkyrienSkiesHelper.toWorldCoordinatesExact(level, corePos, localSpawn);
        } catch (Throwable ignored) {
            return localSpawn;
        }
    }

    private static Vec3 getNativeClusterRocketDirection(ServerLevel level, BlockPos corePos, Direction launchDir) {
        double dx = launchDir.getStepX();
        double dy = 0.0D;
        double dz = launchDir.getStepZ();

        BlockEntity blockEntity = level.getBlockEntity(corePos);
        if (blockEntity != null) {
            CompoundTag tag = blockEntity.getPersistentData();
            double storedX = tag.getDouble("X");
            double storedZ = tag.getDouble("Z");
            if (Math.abs(launchDir.getStepX() - storedX) > 1.0D
                    || Math.abs(launchDir.getStepZ() - storedZ) > 1.0D) {
                dx = storedX + launchDir.getStepX();
                dy = tag.getDouble("Pitch");
                dz = storedZ + launchDir.getStepZ();
            }
        }

        if (launchDir == Direction.UP) dy = 1.5D;
        if (launchDir == Direction.DOWN) dy = -1.5D;
        return new Vec3(dx, dy, dz);
    }

    private static Vec3 toWorldLaunchDirection(ServerLevel level, BlockPos corePos, Vec3 localDirection) {
        if (level == null || corePos == null || localDirection == null) return localDirection;
        if (!ModList.get().isLoaded("valkyrienskies")) return localDirection;
        try {
            Vec3 transformed = ValkyrienSkiesHelper.toWorldDirectionExact(level, corePos, localDirection);
            if (transformed != null && transformed.lengthSqr() > 1.0E-6D) {
                return transformed.normalize();
            }
        } catch (Throwable ignored) {
        }
        return localDirection;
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

    private static boolean isSupportedWarhead(BlockState state) {
        if (state == null) return false;
        return state.getBlock() == StrikeWarheadContent.ORDINANCE_HEAVY_STRIKE_WARHEAD_BLOCK.get()
                || state.getBlock() == TvOrdinanceContent.TV_ORDINANCE_NOSE_WARHEAD_BLOCK.get()
                || state.getBlock() == MineClusterWarheadContent.ORDINANCE_MINE_CLUSTER_WARHEAD_BLOCK.get();
    }

    private static Direction findTvAssemblyDirection(ServerLevel level, BlockPos corePos, BlockState coreState,
                                                       Direction preferredDirection) {
        Direction[] directions = Direction.values();
        for (int pass = -1; pass < directions.length; pass++) {
            Direction direction = pass < 0 ? preferredDirection : directions[pass];
            if (direction == null || (pass >= 0 && direction == preferredDirection)) continue;

            BlockState candidateHead = level.getBlockState(corePos.relative(direction));
            if (candidateHead.getBlock() != TvOrdinanceContent.TV_ORDINANCE_NOSE_WARHEAD_BLOCK.get()) continue;
            if (!matchesOrdinanceOrientation(coreState, candidateHead)) continue;

            ResourceLocation rearId = ForgeRegistries.BLOCKS.getKey(
                    level.getBlockState(corePos.relative(direction.getOpposite())).getBlock());
            if (ORDINANCE_THRUSTER_ID.equals(rearId) || ORDINANCE_FINS_ID.equals(rearId)) {
                return direction;
            }
        }
        return null;
    }

    private static boolean matchesOrdinanceOrientation(BlockState core, BlockState head) {
        if (core == null || head == null) return true;
        if (!core.hasProperty(BlockStateProperties.ATTACH_FACE) || !core.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return true;
        if (!head.hasProperty(BlockStateProperties.ATTACH_FACE) || !head.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return true;
        var coreFace = core.getValue(BlockStateProperties.ATTACH_FACE);
        if (coreFace != head.getValue(BlockStateProperties.ATTACH_FACE)) return false;

        // Horizontal facing only defines the launch axis for wall-mounted ordinance.
        // FLOOR/CEILING assemblies launch vertically, so comparing this otherwise
        // irrelevant value makes valid vertical builds dependent on placement order.
        return coreFace != net.minecraft.world.level.block.state.properties.AttachFace.WALL
                || core.getValue(BlockStateProperties.HORIZONTAL_FACING) == head.getValue(BlockStateProperties.HORIZONTAL_FACING);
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

    private static void consumeNativeClusterAssembly(ServerLevel level, BlockPos corePos, BlockPos headPos, BlockPos rearPos) {
        level.setBlock(headPos, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(rearPos, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(corePos, Blocks.AIR.defaultBlockState(), 3);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockState copyProperty(BlockState state, net.minecraft.world.level.block.state.properties.Property prop, Comparable value) {
        return state.setValue(prop, value);
    }

}
