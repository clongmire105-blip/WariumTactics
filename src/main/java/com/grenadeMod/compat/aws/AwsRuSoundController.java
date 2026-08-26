package com.grenadeMod.compat.aws;

import com.grenadeMod.ModSounds;
import com.grenadeMod.grenadeMod;
import net.mcreator.valkyrienwarium.ships.ForceInducedShips;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.common.util.VectorConversionsMCKt;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class AwsRuSoundController {
    public static final String TAG_USE_RU_SOUNDS = "WT_AwsUseRuSounds";

    private static final ResourceLocation AWS_BLOCK_ID = new ResourceLocation("valkyrien_warium", "advanced_warning_system");
    private static final ResourceLocation TYPE_IR_MISSILE = new ResourceLocation("crusty_chunks", "ir_missile");
    private static final ResourceLocation TYPE_SEEKER_SPEAR = new ResourceLocation("crusty_chunks", "seeker_spear_missile_projectile");
    private static final ResourceLocation TYPE_RADAR_SPEAR = new ResourceLocation("crusty_chunks", "radar_spear_missile_projectile");
    private static final ResourceLocation TYPE_LARGE_RADAR = new ResourceLocation("crusty_chunks", "large_radar_missile_projectile");
    private static final ResourceLocation TOOL_CONTROL_SCREWDRIVER = new ResourceLocation("valkyrien_warium", "control_shifter");
    private static final ResourceLocation TOOL_MULTI_SCREWDRIVER = new ResourceLocation("valkyrien_warium", "multi_configure_tool");

    private static final double DETECTION_RANGE = 200.0D;
    private static final int MISSILE_CLOSE_PITCH_BOOST = 2;
    private static final long RADAR_LOCK_CLIP_TICKS = 33L; // trimmed by ~0.5s to avoid loop gap
    private static final long MISSILE_CLIP_TICKS = 46L;    // full clip replay while threat is detected
    private static final long RADAR_LOCK_GRACE_TICKS = 30L;
    private static final long MISSILE_GRACE_TICKS = 20L;
    private static final long MISSILE_SCAN_INTERVAL_TICKS = 4L;

    private static final Map<BlockKey, RuntimeState> RUNTIME = new ConcurrentHashMap<>();

    private AwsRuSoundController() {}

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        Level level = event.getLevel();
        if (level.isClientSide()) return;

        BlockPos pos = event.getPos();
        if (!isAws(level, pos)) return;
        if (!isAwsToggleTool(event.getItemStack().getItem())) return;

        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return;

        CompoundTag tag = be.getPersistentData();
        boolean useRu = !tag.getBoolean(TAG_USE_RU_SOUNDS);
        tag.putBoolean(TAG_USE_RU_SOUNDS, useRu);
        be.setChanged();
        level.sendBlockUpdated(pos, level.getBlockState(pos), level.getBlockState(pos), 3);

        Player player = event.getEntity();
        if (player != null) {
            player.displayClientMessage(makeModeMessage(useRu), true);
        }

        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (!(event.getLevel() instanceof Level level)) return;
        ResourceLocation dim = level.dimension().location();
        RUNTIME.keySet().removeIf(k -> Objects.equals(k.dimension, dim));
    }

    @SubscribeEvent
    public static void onServerLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.level instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        ResourceLocation dim = level.dimension().location();
        RUNTIME.entrySet().removeIf(e -> Objects.equals(e.getKey().dimension, dim) && e.getValue().isExpired(now));
    }

    public static boolean isRuMode(LevelAccessor level, BlockPos pos) {
        if (!(level instanceof Level realLevel)) return false;
        if (!isAws(realLevel, pos)) return false;
        BlockEntity be = realLevel.getBlockEntity(pos);
        return be != null && be.getPersistentData().getBoolean(TAG_USE_RU_SOUNDS);
    }

    public static void executeRu(LevelAccessor levelAccessor, double x, double y, double z) {
        if (!(levelAccessor instanceof ServerLevel level)) return;

        BlockPos pos = BlockPos.containing(x, y, z);
        if (!isRuMode(level, pos)) return;

        long now = level.getGameTime();
        BlockKey key = new BlockKey(level.dimension().location(), pos.asLong());
        RuntimeState state = RUNTIME.computeIfAbsent(key, ignored -> new RuntimeState());
        state.lastExecutionTick = now;

        boolean radarLockActive = consumeRadarPing(level, pos);
        if (radarLockActive) {
            boolean newEpisode = (now - state.lastRadarPingTick) > RADAR_LOCK_GRACE_TICKS;
            state.lastRadarPingTick = now;
            if (newEpisode) {
                playSound(level, pos, ModSounds.AWS_RU_RADAR_PING.get(), 3.0F, 1.0F);
                state.nextRadarLockLoopTick = now;
            }
            if (now >= state.nextRadarLockLoopTick) {
                playSound(level, pos, ModSounds.AWS_RU_RADAR_LOCK.get(), 3.0F, 1.0F);
                state.nextRadarLockLoopTick = now + RADAR_LOCK_CLIP_TICKS;
            }
        } else if ((now - state.lastRadarPingTick) > RADAR_LOCK_GRACE_TICKS) {
            state.resetRadar();
        }

        Vec3 warningWorldPos = getWorldWarningPos(level, pos, x, y, z);
        MissileThreat threat = state.cachedMissileThreat;
        if (now >= state.nextMissileScanTick) {
            threat = findNearestApproachingMissile(levelAccessor, warningWorldPos);
            state.cachedMissileThreat = threat;
            state.nextMissileScanTick = now + MISSILE_SCAN_INTERVAL_TICKS;
        }
        if (threat != null) {
            boolean newThreatEpisode = (now - state.lastMissileThreatTick) > MISSILE_GRACE_TICKS;
            state.lastMissileThreatTick = now;
            float pitch = threat.distance <= DETECTION_RANGE ? (1.0F + MISSILE_CLOSE_PITCH_BOOST) : 1.0F;
            if (newThreatEpisode || now >= state.nextMissilePlayTick) {
                playSound(level, pos, ModSounds.AWS_RU_MISSILE_LAUNCH.get(), 3.0F, pitch);
                state.nextMissilePlayTick = now + MISSILE_CLIP_TICKS;
            }
        } else if ((now - state.lastMissileThreatTick) > MISSILE_GRACE_TICKS) {
            state.resetMissile();
        }
    }


    private static MutableComponent makeModeMessage(boolean useRu) {
        if (useRu) {
            return Component.literal("Using RU sounds")
                    .setStyle(Style.EMPTY.withColor(TextColor.fromRgb(0xFF8080)));
        }
        return Component.literal("Using US sounds")
                .setStyle(Style.EMPTY.withColor(TextColor.fromRgb(0x5AA9FF)));
    }

    private static boolean isAws(Level level, BlockPos pos) {
        var block = level.getBlockState(pos).getBlock();
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(block);
        return AWS_BLOCK_ID.equals(id);
    }

    private static boolean isAwsToggleTool(net.minecraft.world.item.Item item) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(item);
        return TOOL_CONTROL_SCREWDRIVER.equals(id) || TOOL_MULTI_SCREWDRIVER.equals(id);
    }

    private static boolean consumeRadarPing(ServerLevel level, BlockPos pos) {
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, pos);
        if (ship == null) return false;

        ForceInducedShips fis = ForceInducedShips.getOrCreate(ship);
        Boolean ping = fis.getBoolData("RadarPing");
        boolean active = Boolean.TRUE.equals(ping);
        if (active) {
            fis.addBoolData("RadarPing", Boolean.FALSE);
        }
        return active;
    }

    private static Vec3 getWorldWarningPos(ServerLevel level, BlockPos pos, double x, double y, double z) {
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, pos);
        if (ship == null) {
            return new Vec3(x, y, z);
        }
        return VectorConversionsMCKt.toMinecraft(
                ship.getShipToWorld().transformPosition(VectorConversionsMCKt.toJOML(new Vec3(x, y, z)))
        );
    }

    @Nullable
    private static MissileThreat findNearestApproachingMissile(LevelAccessor levelAccessor, Vec3 warningWorldPos) {
        if (!(levelAccessor instanceof Level level)) return null;

        AABB searchBox = new AABB(warningWorldPos, warningWorldPos).inflate(DETECTION_RANGE);
        List<Entity> entities = level.getEntitiesOfClass(Entity.class, searchBox, AwsRuSoundController::isTrackedMissileEntity);

        double bestDistance = Double.MAX_VALUE;
        for (Entity entity : entities) {
            double distanceNow = warningWorldPos.distanceTo(entity.position());
            if (distanceNow >= bestDistance) continue;

            double distanceNext = warningWorldPos.distanceTo(entity.position().add(entity.getDeltaMovement()));
            if (distanceNext < distanceNow) {
                bestDistance = distanceNow;
            }
        }

        return bestDistance < Double.MAX_VALUE ? new MissileThreat(bestDistance) : null;
    }

    private static boolean isTrackedMissileEntity(Entity entity) {
        ResourceLocation typeId = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        return typeId != null && isTrackedMissile(typeId);
    }

    private static boolean isTrackedMissile(ResourceLocation typeId) {
        return TYPE_IR_MISSILE.equals(typeId)
                || TYPE_SEEKER_SPEAR.equals(typeId)
                || TYPE_RADAR_SPEAR.equals(typeId)
                || TYPE_LARGE_RADAR.equals(typeId);
    }

    private static void playSound(ServerLevel level, BlockPos pos, SoundEvent sound, float volume, float pitch) {
        if (sound == null) return;
        level.playSound(null, pos, sound, SoundSource.BLOCKS, volume, pitch);
    }

    private static final class MissileThreat {
        private final double distance;

        private MissileThreat(double distance) {
            this.distance = distance;
        }
    }

    private static final class RuntimeState {
        private long lastExecutionTick = Long.MIN_VALUE / 4L;
        private long lastRadarPingTick = Long.MIN_VALUE / 4L;
        private long nextRadarLockLoopTick = Long.MIN_VALUE / 4L;
        private long lastMissileThreatTick = Long.MIN_VALUE / 4L;
        private long nextMissilePlayTick = Long.MIN_VALUE / 4L;
        private long nextMissileScanTick = Long.MIN_VALUE / 4L;
        private MissileThreat cachedMissileThreat;

        private void resetRadar() {
            lastRadarPingTick = Long.MIN_VALUE / 4L;
            nextRadarLockLoopTick = Long.MIN_VALUE / 4L;
        }

        private void resetMissile() {
            lastMissileThreatTick = Long.MIN_VALUE / 4L;
            nextMissilePlayTick = Long.MIN_VALUE / 4L;
            cachedMissileThreat = null;
        }

        private boolean isExpired(long now) {
            return (now - lastExecutionTick) > 200L;
        }
    }

    private static final class BlockKey {
        private final ResourceLocation dimension;
        private final long posLong;

        private BlockKey(ResourceLocation dimension, long posLong) {
            this.dimension = dimension;
            this.posLong = posLong;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof BlockKey other)) return false;
            return posLong == other.posLong && Objects.equals(dimension, other.dimension);
        }

        @Override
        public int hashCode() {
            return Objects.hash(dimension, posLong);
        }
    }
}
