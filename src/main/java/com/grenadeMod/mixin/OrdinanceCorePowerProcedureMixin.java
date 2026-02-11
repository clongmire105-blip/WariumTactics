package com.grenadeMod.mixin;

import com.grenadeMod.compat.StrikeWarheadContent;
import com.grenadeMod.ModBlocks;
import com.grenadeMod.compat.fuel.DropFuelTankBlockEntity;
import net.mcreator.crustychunks.entity.RocketEntity;
import net.mcreator.crustychunks.init.CrustyChunksModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.mcreator.crustychunks.procedures.OrdinanceCorePowerProcedure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.sounds.SoundEvent;



/**
 * Route #2 (laser-designator driven) heavy strike ordinance:
 *
 * - When an Ordinance Core is powered and the block immediately above it is our
 *   "ordinance_heavy_strike_warhead_block", we spawn a *Rocket* entity (same as
 *   crusty_chunks:rocket) and mark it as a guided heavy-strike variant.
 *
 * - Guidance is applied by a mixin into RocketEntity.tick (see RocketEntityGuidanceMixin).
 * - Detonation is overridden via the Warium API impact event (see HeavyStrikeWarheadImpactHandler).
 */
// Target is a third-party mod class (Warium). Disable remapping and reference the class directly.
@Mixin(value = OrdinanceCorePowerProcedure.class, remap = false)
public abstract class OrdinanceCorePowerProcedureMixin {

    private static final String NBT_FLAG = "WT_HeavyStrike";
    private static final String NBT_GUIDED = "WT_Guided";
    private static final String NBT_CONTROLLER = "WT_Controller";
    private static final String NBT_LAST_TICK = "WT_HS_LastLaunchTick";
    private static final long COOLDOWN_TICKS = 20L; // 1s hard stop to prevent spam if redstone chatters

    private static final ResourceLocation CONTROL_SHIFTER_ID = new ResourceLocation("valkyrien_warium", "control_shifter");

    // Warium's small rocket flight procedure multiplies velocity by 1.01 for 60 ticks.
    // Lowering the initial shoot speed by 20% yields ~20% lower final max speed while keeping the same acceleration curve.
    private static final float INITIAL_SHOOT_SPEED = 2.0f * 0.8f;

    // Ordinance launch sound used by Warium's OrdinanceCorePowerProcedure.
    private static final ResourceLocation HEAVY_LAUNCH_SOUND_ID = new ResourceLocation("crusty_chunks", "heavylaunch");

    private static boolean isHoldingControlShifter(ServerPlayer p) {
        ItemStack a = p.getMainHandItem();
        ItemStack b = p.getOffhandItem();
        ResourceLocation ka = ForgeRegistries.ITEMS.getKey(a.getItem());
        ResourceLocation kb = ForgeRegistries.ITEMS.getKey(b.getItem());
        return (ka != null && ka.equals(CONTROL_SHIFTER_ID)) || (kb != null && kb.equals(CONTROL_SHIFTER_ID));
    }

    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wariumtactics$heavyStrikeOverride(LevelAccessor world, double x, double y, double z, BlockState state, CallbackInfo ci) {
        if (!(world instanceof ServerLevel level)) return;

        BlockPos corePos = BlockPos.containing(x, y, z);

        // Determine launch direction from the Ordinance Core's (face, facing) properties.
        // Warium uses face=floor/wall/ceiling + facing=horizontal for ordinance blocks.
        Direction launchDir = getOrdinanceLaunchDirection(state);
        BlockPos headPos = corePos.relative(launchDir);
        BlockState headState = level.getBlockState(headPos);


        // Milestone #2: Drop Fuel Tank jettison.
        // If the "head" block in front of the core is our drop fuel tank, we treat the powered ordinance core
        // as a "release" command: detach the tank assembly and drop it as items (preserving fuel NBT).
        if (headState.getBlock() == ModBlocks.DROP_FUEL_TANK.get()) {
            jettisonDropFuelTank(level, corePos, headPos);
            // Cancel Warium's default ordinance logic so it doesn't try to process this as a normal warhead.
            ci.cancel();
            return;
        }

        // Only intercept when the "head" block in front of the core is our heavy strike warhead.
        if (headState.getBlock() != StrikeWarheadContent.ORDINANCE_HEAVY_STRIKE_WARHEAD_BLOCK.get()) {
            return;
        }

        // Optional: require the head to match the same face/facing orientation as the core.
        // This prevents accidental launches if the head is placed incorrectly.
        if (!matchesOrdinanceOrientation(state, headState)) {
            return;
        }

        // Simple cooldown on the Ordinance Core BE to avoid accidental multi-launch from neighbor updates.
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
        // Spawn just in front of the core, slightly offset to reduce immediate collision with nearby blocks.
        Vec3 spawn = Vec3.atCenterOf(corePos).add(dirVec.scale(1.25)).add(0.0, 0.10, 0.0);

        // Spawn a *Rocket* entity (crusty_chunks:rocket).
        RocketEntity rocket = new RocketEntity(CrustyChunksModEntities.ROCKET.get(), spawn.x, spawn.y, spawn.z, level);

        // Choose a controller: nearest player holding a control_shifter within 96 blocks.
        ServerPlayer controller = null;
        double best = Double.MAX_VALUE;
        for (ServerPlayer p : level.players()) {
            double d2 = p.distanceToSqr(spawn.x, spawn.y, spawn.z);
            if (d2 <= (96.0 * 96.0) && isHoldingControlShifter(p) && d2 < best) {
                best = d2;
                controller = p;
            }
        }
        // Fallback: nearest player (so it still launches even if no one is holding the shifter).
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

        // Mark as our heavy + guided variant.
        rocket.getPersistentData().putBoolean(NBT_FLAG, true);
        rocket.getPersistentData().putBoolean(NBT_GUIDED, true);

        // Initial kick.
        rocket.shoot(dirVec.x, dirVec.y, dirVec.z, INITIAL_SHOOT_SPEED, 0.0f);
        rocket.setNoGravity(true);
        rocket.hasImpulse = true;

        level.addFreshEntity(rocket);

        // Consume the ordinance assembly blocks (core + head + thruster + fins + controller).
        consumeOrdinanceAssembly(level, corePos, headPos);

        // Launch sound: match Warium ordinance launches (crusty_chunks:heavylaunch).
        var heavyLaunch = ForgeRegistries.SOUND_EVENTS.getValue(HEAVY_LAUNCH_SOUND_ID);
        if (heavyLaunch != null) {
            level.playSound(null, corePos, heavyLaunch, SoundSource.NEUTRAL, 15.0f, Mth.nextFloat(level.getRandom(), 0.9f, 1.2f));
        } else {
            // Fallback (shouldn't happen if Warium is installed).
            level.playSound(null, corePos, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.NEUTRAL, 15.0f, Mth.nextFloat(level.getRandom(), 0.9f, 1.2f));
        }

        // Cancel Warium's default ordinance logic so it doesn't fire an additional munition.
        ci.cancel();
    }

    /**
     * Maps Warium's ordinance placement properties to a 3D launch direction.
     * - face=floor    => UP
     * - face=ceiling  => DOWN
     * - face=wall     => horizontal facing
     */
    private static Direction getOrdinanceLaunchDirection(BlockState coreState) {
        if (coreState != null
                && coreState.hasProperty(BlockStateProperties.ATTACH_FACE)
                && coreState.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            var face = coreState.getValue(BlockStateProperties.ATTACH_FACE);
            var horiz = coreState.getValue(BlockStateProperties.HORIZONTAL_FACING);
            if (face == net.minecraft.world.level.block.state.properties.AttachFace.FLOOR) return Direction.UP;
            if (face == net.minecraft.world.level.block.state.properties.AttachFace.CEILING) return Direction.DOWN;
            return horiz;
        }
        // Fallback to UP if somehow missing props.
        return Direction.UP;
    }

    private static boolean matchesOrdinanceOrientation(BlockState core, BlockState head) {
        if (core == null || head == null) return true;
        if (!core.hasProperty(BlockStateProperties.ATTACH_FACE) || !core.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return true;
        if (!head.hasProperty(BlockStateProperties.ATTACH_FACE) || !head.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return true;
        return core.getValue(BlockStateProperties.ATTACH_FACE) == head.getValue(BlockStateProperties.ATTACH_FACE)
                && core.getValue(BlockStateProperties.HORIZONTAL_FACING) == head.getValue(BlockStateProperties.HORIZONTAL_FACING);
    }

    private static void consumeOrdinanceAssembly(ServerLevel level, BlockPos corePos, BlockPos headPos) {
        // Guaranteed removals.
        level.setBlock(headPos, Blocks.AIR.defaultBlockState(), 3);
        level.setBlock(corePos, Blocks.AIR.defaultBlockState(), 3);

        // Also remove nearby standard ordinance blocks that would otherwise remain because we cancel the original procedure.
        var core = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("crusty_chunks", "ordinance_core"));
        var fins = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("crusty_chunks", "ordinance_fins"));
        var thruster = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("crusty_chunks", "ordinance_thruster"));
        var controller = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("crusty_chunks", "ordinance_controller"));

        // Radius 2 cube centered on the core is enough to catch fins/thruster regardless of orientation.
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos p = corePos.offset(dx, dy, dz);
                    Block b = level.getBlockState(p).getBlock();
                    if ((core != null && b == core)
                            || (fins != null && b == fins)
                            || (thruster != null && b == thruster)
                            || (controller != null && b == controller)
                            || b == StrikeWarheadContent.ORDINANCE_HEAVY_STRIKE_WARHEAD_BLOCK.get()) {
                        level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
        }
    }
private static void jettisonDropFuelTank(ServerLevel level, BlockPos corePos, BlockPos tankPos) {
    // Drop the tank item preserving internal fuel NBT.
    ItemStack tankStack = null;
    BlockEntity be = level.getBlockEntity(tankPos);
    if (be instanceof com.grenadeMod.compat.fuel.DropFuelTankBlockEntity tankBe) {
        tankStack = tankBe.toItemStack();
    } else {
        // Fallback: drop the block item if BE missing.
        tankStack = new ItemStack(ModBlocks.DROP_FUEL_TANK_ITEM.get());
    }

    // Drop the tank at its position (center).
    Block.popResource(level, tankPos, tankStack);

    // Optionally return ordinance parts for reuse.
    // Remove the core block itself and drop its item.
    BlockState coreState = level.getBlockState(corePos);
    ResourceLocation coreId = ForgeRegistries.BLOCKS.getKey(coreState.getBlock());
    if (coreId != null && coreId.toString().equals("crusty_chunks:ordinance_core")) {
        Block.popResource(level, corePos, new ItemStack(coreState.getBlock()));
    }

    // Drop nearby fins (within 1 block) if present.
    for (int dx = -1; dx <= 1; dx++) {
        for (int dy = -1; dy <= 1; dy++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos p = corePos.offset(dx, dy, dz);
                BlockState bs = level.getBlockState(p);
                ResourceLocation bid = ForgeRegistries.BLOCKS.getKey(bs.getBlock());
                if (bid != null && bid.toString().equals("crusty_chunks:ordinance_fins")) {
                    Block.popResource(level, p, new ItemStack(bs.getBlock()));
                    level.removeBlock(p, false);
                }
            }
        }
    }

    // Remove the tank and core blocks from the world.
    level.removeBlock(tankPos, false);
    level.removeBlock(corePos, false);

    // Small feedback sound (use Warium lever click fallback).
    SoundEvent click = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("minecraft", "block.lever.click"));

    if (click != null) {
        level.playSound(null, corePos, click, SoundSource.BLOCKS, 0.7f, 1.0f);
    }
}
}