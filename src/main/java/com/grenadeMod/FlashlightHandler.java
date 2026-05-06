package com.grenadeMod;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID)
public class FlashlightHandler {
    private static final Map<UUID, List<BlockPos>> activeLights = new HashMap<>();
    private static final Map<UUID, Integer> playerTickTracker = new HashMap<>();

    public static void updateFlashlight(Player player) {
        if (player.level().isClientSide) return;
        playerTickTracker.put(player.getUUID(), 2); // Keep active for 2 ticks
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide) return;

        Player player = event.player;
        UUID uuid = player.getUUID();
        
        int ticksLeft = playerTickTracker.getOrDefault(uuid, 0);
        
        if (ticksLeft > 0) {
            playerTickTracker.put(uuid, ticksLeft - 1);
            placeLight(player);
        } else {
            removeLights(player);
        }
    }

    private static void placeLight(Player player) {
        Level level = player.level();
        Vec3 eyePos = player.getEyePosition();
        Vec3 lookVec = player.getLookAngle();
        
        List<BlockPos> newLightPositions = new ArrayList<>();

        // 1. Light at the focus point (raycast)
        // Reduced distance by 50% (16 -> 8)
        Vec3 reachVec = eyePos.add(lookVec.scale(8));
        BlockHitResult hitResult = level.clip(new ClipContext(eyePos, reachVec, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player));
        
        BlockPos targetPos;
        if (hitResult.getType() == HitResult.Type.MISS) {
            targetPos = BlockPos.containing(reachVec);
        } else {
            targetPos = hitResult.getBlockPos().relative(hitResult.getDirection());
        }
        
        if (level.getBlockState(targetPos).isAir() || level.getBlockState(targetPos).is(ModBlocks.FLASHLIGHT_LIGHT.get())) {
            newLightPositions.add(targetPos);
        }

        // 2. Middle point, reduced by 50% (8 -> 4)
        BlockPos midPos = BlockPos.containing(eyePos.add(lookVec.scale(4)));
        if (level.getBlockState(midPos).isAir() || level.getBlockState(midPos).is(ModBlocks.FLASHLIGHT_LIGHT.get())) {
            if (!newLightPositions.contains(midPos)) {
                newLightPositions.add(midPos);
            }
        }

        // 3. Near-ish point, reduced by 50% (3.5 -> 1.75)
        BlockPos nearPos = BlockPos.containing(eyePos.add(lookVec.scale(1.75)));
        if (level.getBlockState(nearPos).isAir() || level.getBlockState(nearPos).is(ModBlocks.FLASHLIGHT_LIGHT.get())) {
            if (!newLightPositions.contains(nearPos)) {
                newLightPositions.add(nearPos);
            }
        }

        List<BlockPos> oldPositions = activeLights.getOrDefault(player.getUUID(), new ArrayList<>());
        
        // Remove old lights that are not in the new positions
        for (BlockPos oldPos : oldPositions) {
            if (!newLightPositions.contains(oldPos)) {
                if (level.getBlockState(oldPos).is(ModBlocks.FLASHLIGHT_LIGHT.get())) {
                    level.removeBlock(oldPos, false);
                }
            }
        }

        // Place new lights
        for (BlockPos newPos : newLightPositions) {
            if (level.getBlockState(newPos).isAir()) {
                level.setBlock(newPos, ModBlocks.FLASHLIGHT_LIGHT.get().defaultBlockState(), 3);
            }
        }
        
        activeLights.put(player.getUUID(), newLightPositions);
    }

    private static void removeLights(Player player) {
        List<BlockPos> positions = activeLights.remove(player.getUUID());
        if (positions != null) {
            Level level = player.level();
            for (BlockPos pos : positions) {
                if (level.getBlockState(pos).is(ModBlocks.FLASHLIGHT_LIGHT.get())) {
                    level.removeBlock(pos, false);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() != null) {
            cleanup(event.getEntity());
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() != null) {
            cleanup(event.getEntity());
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (event.getOriginal() != null) {
            cleanup(event.getOriginal());
        }
    }

    private static void cleanup(Player player) {
        removeLights(player);
        UUID uuid = player.getUUID();
        playerTickTracker.remove(uuid);
        activeLights.remove(uuid);
    }

}
