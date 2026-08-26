package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/** Persistent steel damage rendered with Minecraft's native block-crack overlay. */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SteelDamageSavedData extends SavedData {
    // Retain the original id so existing worlds keep their accumulated damage.
    private static final String DATA_NAME = "wariumtactics_c4_steel_damage";
    private final Map<Long, Integer> stages = new HashMap<>();
    private final Set<Long> pendingSync = new HashSet<>();

    public static SteelDamageSavedData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                SteelDamageSavedData::load, SteelDamageSavedData::new, DATA_NAME);
    }

    /**
     * Schedules an overlay refresh after Warium has finished processing the
     * current hit. This must never mutate Warium's native armor damage value.
     */
    public static void observe(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null
                || !WariumExplosionCompat.isWariumSteel(level.getBlockState(pos))) {
            return;
        }
        get(level).pendingSync.add(pos.asLong());
    }

    public static void clear(ServerLevel level, BlockPos pos) {
        SteelDamageSavedData data = get(level);
        if (data.stages.remove(pos.asLong()) != null) {
            data.setDirty();
            level.destroyBlockProgress(breakerId(pos), pos, -1);
        }
        data.pendingSync.remove(pos.asLong());
    }

    public static void syncFromBlock(ServerLevel level, BlockPos pos) {
        if (level == null || pos == null) return;
        get(level).syncPosition(level, pos);
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;

        SteelDamageSavedData data = get(level);
        data.applyPendingSync(level);
        if (level.getGameTime() % 20L == 0L) {
            data.refresh(level);
        }
    }

    @SubscribeEvent
    public static void onBlockBroken(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            clear(level, event.getPos());
        }
    }

    @SubscribeEvent
    public static void onBlockPlaced(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel level) {
            clear(level, event.getPos());
        }
    }

    @SubscribeEvent
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (!(event.getProjectile().level() instanceof ServerLevel level)
                || !(event.getRayTraceResult() instanceof BlockHitResult hit)
                || !isWariumWeaponProjectile(event)) {
            return;
        }

        BlockPos pos = hit.getBlockPos();
        if (WariumExplosionCompat.isWariumSteel(level.getBlockState(pos))) {
            observe(level, pos);
        }
    }

    @SubscribeEvent
    public static void onExplosionDetonate(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel level) || event.getAffectedBlocks().isEmpty()) {
            return;
        }

        Set<Long> destroyed = new HashSet<>(event.getAffectedBlocks().size() * 2);
        for (BlockPos pos : event.getAffectedBlocks()) {
            destroyed.add(pos.asLong());
        }

        // The affected list contains blocks the blast will remove. Steel immediately
        // along that boundary is the steel that absorbed blast energy and survived.
        Set<Long> damagedThisBlast = new HashSet<>();
        for (BlockPos affected : event.getAffectedBlocks()) {
            for (Direction direction : Direction.values()) {
                BlockPos candidate = affected.relative(direction);
                long key = candidate.asLong();
                if (destroyed.contains(key) || !damagedThisBlast.add(key)) continue;
                if (WariumExplosionCompat.isWariumSteel(level.getBlockState(candidate))) {
                    observe(level, candidate);
                }
            }
        }
    }

    private static boolean isWariumWeaponProjectile(ProjectileImpactEvent event) {
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(event.getProjectile().getType());
        if (id == null) return false;
        return switch (id.getNamespace()) {
            case "crusty_chunks", "warium", "valkyrien_warium", "wariumtactics" -> true;
            default -> false;
        };
    }

    private void applyPendingSync(ServerLevel level) {
        if (pendingSync.isEmpty()) return;

        Set<Long> queued = new HashSet<>(pendingSync);
        pendingSync.clear();

        for (long key : queued) {
            BlockPos pos = BlockPos.of(key);
            if (!level.hasChunkAt(pos)) continue;

            BlockState state = level.getBlockState(pos);
            IntegerProperty property = damageProperty(state);
            if (property == null || !WariumExplosionCompat.isWariumSteel(state)) {
                clear(level, pos);
                continue;
            }
            syncPosition(level, pos);
        }
    }

    private void refresh(ServerLevel level) {
        boolean changed = false;
        Iterator<Map.Entry<Long, Integer>> iterator = stages.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<Long, Integer> entry = iterator.next();
            BlockPos pos = BlockPos.of(entry.getKey());
            if (!level.hasChunkAt(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            IntegerProperty property = damageProperty(state);
            if (!WariumExplosionCompat.isWariumSteel(state) || property == null) {
                level.destroyBlockProgress(breakerId(pos), pos, -1);
                iterator.remove();
                changed = true;
            } else {
                int stage = crackStage(state.getValue(property), property);
                if (stage < 0) {
                    level.destroyBlockProgress(breakerId(pos), pos, -1);
                    iterator.remove();
                    changed = true;
                } else {
                    if (entry.getValue() != stage) {
                        entry.setValue(stage);
                        changed = true;
                    }
                    level.destroyBlockProgress(breakerId(pos), pos, stage);
                }
            }
        }
        if (changed) setDirty();
    }

    private void syncPosition(ServerLevel level, BlockPos pos) {
        long key = pos.asLong();
        BlockState state = level.getBlockState(pos);
        IntegerProperty property = damageProperty(state);
        int stage = property == null ? -1 : crackStage(state.getValue(property), property);

        if (stage < 0) {
            if (stages.remove(key) != null) setDirty();
            level.destroyBlockProgress(breakerId(pos), pos, -1);
            return;
        }

        Integer previous = stages.put(key, stage);
        if (previous == null || previous != stage) setDirty();
        level.destroyBlockProgress(breakerId(pos), pos, stage);
    }

    private static IntegerProperty damageProperty(BlockState state) {
        if (state == null) return null;
        Property<?> property = state.getBlock().getStateDefinition().getProperty("damage");
        return property instanceof IntegerProperty integerProperty ? integerProperty : null;
    }

    private static int minDamage(IntegerProperty property) {
        return property.getPossibleValues().stream().mapToInt(Integer::intValue).min().orElse(0);
    }

    private static int maxDamage(IntegerProperty property) {
        return property.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElse(0);
    }

    private static int crackStage(int damage, IntegerProperty property) {
        int min = minDamage(property);
        int max = maxDamage(property);
        if (damage <= min || max <= min) return -1;
        double fraction = (double) (damage - min) / (double) (max - min);
        return Math.max(0, Math.min(9, (int) Math.ceil(fraction * 10.0D) - 1));
    }

    private static int breakerId(BlockPos pos) {
        long value = pos.asLong();
        return 0x5C400000 ^ (int) (value ^ value >>> 32);
    }

    public static SteelDamageSavedData load(CompoundTag tag) {
        SteelDamageSavedData data = new SteelDamageSavedData();
        ListTag entries = tag.getList("Entries", Tag.TAG_COMPOUND);
        for (int i = 0; i < entries.size(); i++) {
            CompoundTag entry = entries.getCompound(i);
            data.stages.put(entry.getLong("Pos"), Math.max(0, Math.min(9, entry.getInt("Stage"))));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag entries = new ListTag();
        stages.forEach((pos, stage) -> {
            CompoundTag entry = new CompoundTag();
            entry.putLong("Pos", pos);
            entry.putInt("Stage", stage);
            entries.add(entry);
        });
        tag.put("Entries", entries);
        return tag;
    }
}
