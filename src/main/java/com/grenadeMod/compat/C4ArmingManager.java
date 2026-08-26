package com.grenadeMod.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Server-authoritative four-second C4 placement sessions. */
public final class C4ArmingManager {
    public static final int ARMING_TICKS = 80;
    private static final double MAX_REACH_SQR = 36.0D;
    private static final double MOVEMENT_TOLERANCE_SQR = 1.0E-4D;
    private static final Map<UUID, ArmingSession> SESSIONS = new HashMap<>();
    private static final Map<UUID, Integer> LAST_SENT_DOTS = new HashMap<>();

    private C4ArmingManager() {
    }

    public static void startBlock(ServerPlayer player, BlockPos supportPos, Direction face) {
        cancel(player);
        SESSIONS.put(player.getUUID(), new BlockSession(
                player.serverLevel().dimension(), player.position(), player.serverLevel().getGameTime(),
                supportPos.immutable(), face));
        sendArmingState(player, 1);
    }

    public static boolean startEntity(ServerPlayer player, LivingEntity target) {
        if (!canAttachTo(target)) {
            return false;
        }
        cancel(player);
        SESSIONS.put(player.getUUID(), new EntitySession(
                player.serverLevel().dimension(), player.position(), player.serverLevel().getGameTime(),
                target.getUUID()));
        sendArmingState(player, 1);
        return true;
    }

    public static boolean tick(ServerPlayer player) {
        ArmingSession session = SESSIONS.get(player.getUUID());
        if (session == null || !session.isValid(player)) {
            cancel(player);
            return false;
        }

        int elapsed = (int) Math.max(0L, player.serverLevel().getGameTime() - session.startedAt());
        int dots = 1 + (elapsed / 7) % 3;
        if (LAST_SENT_DOTS.getOrDefault(player.getUUID(), 0) != dots) {
            sendArmingState(player, dots);
        }
        return true;
    }

    public static boolean finish(ServerPlayer player, ItemStack stack) {
        ArmingSession session = SESSIONS.remove(player.getUUID());
        clearArmingState(player);
        if (session == null || !session.isValid(player)
                || player.serverLevel().getGameTime() - session.startedAt() < ARMING_TICKS - 1L) {
            return false;
        }

        boolean armed = session.arm(player);
        if (armed) {
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            player.level().playSound(null, player.blockPosition(), SoundEvents.SLIME_BLOCK_PLACE,
                    SoundSource.BLOCKS, 0.75F, 0.75F);
        }
        return armed;
    }

    public static void cancel(ServerPlayer player) {
        boolean wasArming = SESSIONS.remove(player.getUUID()) != null;
        if (wasArming || LAST_SENT_DOTS.containsKey(player.getUUID())) {
            clearArmingState(player);
        }
    }

    private static void sendArmingState(ServerPlayer player, int dots) {
        int clampedDots = Math.max(1, Math.min(3, dots));
        LAST_SENT_DOTS.put(player.getUUID(), clampedDots);
        ModNetworking.sendToPlayer(player, new C4ArmingStateS2CPacket(true, clampedDots));
    }

    private static void clearArmingState(ServerPlayer player) {
        LAST_SENT_DOTS.remove(player.getUUID());
        ModNetworking.sendToPlayer(player, new C4ArmingStateS2CPacket(false, 0));
    }

    public static boolean canAttachTo(LivingEntity target) {
        if (target instanceof Player player) {
            return player.getItemBySlot(EquipmentSlot.CHEST).isEmpty();
        }
        return target instanceof Zombie || target instanceof AbstractSkeleton || target instanceof Villager;
    }

    private sealed interface ArmingSession permits BlockSession, EntitySession {
        ResourceKey<Level> dimension();

        Vec3 startPosition();

        long startedAt();

        default boolean baseValid(ServerPlayer player) {
            return player.isAlive()
                    && player.serverLevel().dimension().equals(dimension())
                    && player.position().distanceToSqr(startPosition()) <= MOVEMENT_TOLERANCE_SQR;
        }

        boolean isValid(ServerPlayer player);

        boolean arm(ServerPlayer player);
    }

    private record BlockSession(ResourceKey<Level> dimension, Vec3 startPosition, long startedAt,
                                BlockPos supportPos, Direction face) implements ArmingSession {
        @Override
        public boolean isValid(ServerPlayer player) {
            if (!baseValid(player)) {
                return false;
            }
            BlockPos placePos = supportPos.relative(face);
            return player.distanceToSqr(Vec3.atCenterOf(supportPos)) <= MAX_REACH_SQR
                    && !player.level().getBlockState(supportPos).isAir()
                    && player.level().isEmptyBlock(placePos);
        }

        @Override
        public boolean arm(ServerPlayer player) {
            ServerLevel level = player.serverLevel();
            BlockPos placePos = supportPos.relative(face);
            BlockState c4State = C4Content.c4Block().defaultBlockState().setValue(C4Block.FACING, face);
            if (!isValid(player) || !c4State.canSurvive(level, placePos) || !level.setBlock(placePos, c4State, 3)) {
                return false;
            }
            if (level.getBlockEntity(placePos) instanceof C4BlockEntity c4) {
                c4.initialize(player.getUUID(), level.getGameTime());
                C4Tracker.enforceLimit(level, player.getUUID());
            }
            return true;
        }
    }

    private record EntitySession(ResourceKey<Level> dimension, Vec3 startPosition, long startedAt,
                                 UUID targetId) implements ArmingSession {
        @Override
        public boolean isValid(ServerPlayer player) {
            Entity entity = player.serverLevel().getEntity(targetId);
            return baseValid(player)
                    && entity instanceof LivingEntity living
                    && living.isAlive()
                    && canAttachTo(living)
                    && player.distanceToSqr(living) <= MAX_REACH_SQR;
        }

        @Override
        public boolean arm(ServerPlayer player) {
            Entity entity = player.serverLevel().getEntity(targetId);
            if (!(entity instanceof LivingEntity living) || !isValid(player)) {
                return false;
            }
            C4Tracker.attach(player.serverLevel(), living, player.getUUID(), player.serverLevel().getGameTime());
            C4Tracker.enforceLimit(player.serverLevel(), player.getUUID());
            return true;
        }
    }
}
