package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class C4Tracker {
    public static final String C4_BOMB_DEATH_TAG = "WT_C4WasBomb";
    private static final String ATTACHED_CHARGES_TAG = "WT_AttachedC4";
    private static final String OWNER_TAG = "Owner";
    private static final String CHARGE_ID_TAG = "ChargeId";
    private static final String PLACED_TIME_TAG = "PlacedGameTime";
    private static final String VISUAL_ID_TAG = "VisualId";
    private static final int MAX_C4_PER_PLAYER = 4;
    private static final double DETONATION_RANGE_SQR = 50.0D * 50.0D;
    private static final ResourceLocation SURPRISE_ADVANCEMENT =
            new ResourceLocation(grenadeMod.MODID, "surprise");

    private static final Map<ResourceKey<Level>, Map<UUID, LinkedHashMap<BlockPos, Long>>> BLOCKS = new HashMap<>();
    private static final Map<ResourceKey<Level>, Map<UUID, LinkedHashMap<UUID, AttachedC4>>> ATTACHED = new HashMap<>();

    private C4Tracker() {
    }

    public static void register(ServerLevel level, BlockPos pos, UUID owner, long placedGameTime) {
        BLOCKS.computeIfAbsent(level.dimension(), ignored -> new HashMap<>())
                .computeIfAbsent(owner, ignored -> new LinkedHashMap<>())
                .put(pos.immutable(), placedGameTime);
        syncCount(level, owner);
    }

    public static void unregister(ServerLevel level, BlockPos pos, UUID owner) {
        Map<UUID, LinkedHashMap<BlockPos, Long>> byOwner = BLOCKS.get(level.dimension());
        if (byOwner == null) return;
        LinkedHashMap<BlockPos, Long> entries = byOwner.get(owner);
        if (entries == null) return;
        entries.remove(pos);
        prune(BLOCKS, level.dimension(), byOwner, owner, entries);
        syncCount(level, owner);
    }

    public static void attach(ServerLevel level, LivingEntity target, UUID owner, long placedGameTime) {
        UUID chargeId = UUID.randomUUID();
        CompoundTag charge = new CompoundTag();
        charge.putUUID(OWNER_TAG, owner);
        charge.putUUID(CHARGE_ID_TAG, chargeId);
        charge.putLong(PLACED_TIME_TAG, placedGameTime);
        UUID visualId = spawnAttachedVisual(level, target, chargeId);
        if (visualId != null) {
            charge.putUUID(VISUAL_ID_TAG, visualId);
        }
        ListTag charges = target.getPersistentData().getList(ATTACHED_CHARGES_TAG, Tag.TAG_COMPOUND);
        charges.add(charge);
        target.getPersistentData().put(ATTACHED_CHARGES_TAG, charges);
        registerAttached(level, target.getUUID(), owner, chargeId, placedGameTime);
    }

    public static void registerAttachedEntity(ServerLevel level, LivingEntity target) {
        ListTag charges = target.getPersistentData().getList(ATTACHED_CHARGES_TAG, Tag.TAG_COMPOUND);
        boolean changed = false;
        for (int i = 0; i < charges.size(); i++) {
            CompoundTag charge = charges.getCompound(i);
            if (charge.hasUUID(OWNER_TAG) && charge.hasUUID(CHARGE_ID_TAG)) {
                registerAttached(level, target.getUUID(), charge.getUUID(OWNER_TAG),
                        charge.getUUID(CHARGE_ID_TAG), charge.getLong(PLACED_TIME_TAG));
                if (!hasAttachedVisual(level, charge)) {
                    UUID visualId = spawnAttachedVisual(level, target, charge.getUUID(CHARGE_ID_TAG));
                    if (visualId != null) {
                        charge.putUUID(VISUAL_ID_TAG, visualId);
                        changed = true;
                    }
                }
            }
        }
        if (changed) {
            target.getPersistentData().put(ATTACHED_CHARGES_TAG, charges);
        }
    }

    private static void registerAttached(ServerLevel level, UUID targetId, UUID owner, UUID chargeId, long placedGameTime) {
        ATTACHED.computeIfAbsent(level.dimension(), ignored -> new HashMap<>())
                .computeIfAbsent(owner, ignored -> new LinkedHashMap<>())
                .put(chargeId, new AttachedC4(targetId, placedGameTime));
        syncCount(level, owner);
    }

    public static void enforceLimit(ServerLevel sourceLevel, UUID owner) {
        List<ChargeEntry> entries = collectEntries(sourceLevel.getServer(), owner);
        entries.sort(Comparator.comparingLong(ChargeEntry::placedGameTime));
        while (entries.size() > MAX_C4_PER_PLAYER) {
            removeWithoutDrop(sourceLevel.getServer(), entries.remove(0), owner);
        }
        syncCount(sourceLevel, owner);
    }

    /** Legacy signature retained for old thrown-C4 entities already saved in worlds. */
    public static void enforceLimit(ServerLevel sourceLevel, UUID owner, BlockPos ignoredNewestPos) {
        enforceLimit(sourceLevel, owner);
    }

    public static DetonationResult detonateWithinRange(ServerPlayer player) {
        ServerLevel sourceLevel = player.serverLevel();
        UUID owner = player.getUUID();
        List<ChargeEntry> entries = collectEntries(sourceLevel.getServer(), owner);
        List<ChargeEntry> inRange = new ArrayList<>();
        int outOfRange = 0;

        for (ChargeEntry entry : entries) {
            Vec3 position = resolvePosition(sourceLevel.getServer(), entry, owner);
            if (position == null) {
                continue;
            }
            if (entry.levelKey().equals(sourceLevel.dimension())
                    && position.distanceToSqr(player.position()) <= DETONATION_RANGE_SQR) {
                inRange.add(entry);
            } else {
                outOfRange++;
            }
        }

        List<PendingBlast> blasts = new ArrayList<>();
        for (ChargeEntry entry : inRange) {
            PendingBlast blast = prepareBlast(sourceLevel.getServer(), entry, owner);
            if (blast != null) {
                blasts.add(blast);
            }
        }
        for (PendingBlast blast : blasts) {
            detonate(blast);
        }

        syncCount(sourceLevel, owner);
        return new DetonationResult(blasts.size(), entries.size(), outOfRange);
    }

    /** Owner death cleanup intentionally destroys charges without drops. */
    public static int destroyAll(ServerLevel sourceLevel, UUID owner) {
        List<ChargeEntry> entries = collectEntries(sourceLevel.getServer(), owner);
        for (ChargeEntry entry : entries) {
            removeWithoutDrop(sourceLevel.getServer(), entry, owner);
        }
        syncCount(sourceLevel, owner);
        return entries.size();
    }

    public static void removeAttachedTo(ServerLevel level, LivingEntity target) {
        ListTag charges = target.getPersistentData().getList(ATTACHED_CHARGES_TAG, Tag.TAG_COMPOUND);
        Set<UUID> owners = new HashSet<>();
        for (int i = 0; i < charges.size(); i++) {
            CompoundTag charge = charges.getCompound(i);
            if (charge.hasUUID(OWNER_TAG)) {
                owners.add(charge.getUUID(OWNER_TAG));
            }
            if (charge.hasUUID(OWNER_TAG) && charge.hasUUID(CHARGE_ID_TAG)) {
                unregisterAttached(level, charge.getUUID(OWNER_TAG), charge.getUUID(CHARGE_ID_TAG));
            }
            discardAttachedVisual(level, charge);
        }
        target.getPersistentData().remove(ATTACHED_CHARGES_TAG);
        owners.forEach(owner -> syncCount(level, owner));
    }

    public static void syncCount(ServerLevel sourceLevel, UUID owner) {
        syncCount(sourceLevel, owner, true);
    }

    public static void syncCount(ServerLevel sourceLevel, UUID owner, boolean announce) {
        if (sourceLevel == null || owner == null) return;
        ServerPlayer player = sourceLevel.getServer().getPlayerList().getPlayer(owner);
        if (player != null) {
            ModNetworking.sendToPlayer(player,
                    new C4ActiveCountS2CPacket(collectEntries(sourceLevel.getServer(), owner).size(), announce));
        }
    }

    private static PendingBlast prepareBlast(MinecraftServer server, ChargeEntry entry, UUID owner) {
        ServerLevel level = server.getLevel(entry.levelKey());
        if (level == null) return null;
        if (entry instanceof BlockEntry block) {
            if (!isValidOwnedC4(level, block.pos(), owner)) return null;
            Vec3 position = Vec3.atCenterOf(block.pos());
            removeBlockWithoutDrop(level, block.pos(), owner);
            return new PendingBlast(level, position, null);
        }
        AttachedEntry attached = (AttachedEntry) entry;
        Entity entity = level.getEntity(attached.targetId());
        if (!(entity instanceof LivingEntity living) || !living.isAlive()) return null;
        Vec3 position = living.position().add(0.0D, living.getBbHeight() * 0.55D, 0.0D);
        removeAttachedCharge(level, living, owner, attached.chargeId());
        return new PendingBlast(level, position, living);
    }

    private static void detonate(PendingBlast blast) {
        List<ServerPlayer> possibleVictims = blast.level().players().stream()
                .filter(ServerPlayer::isAlive)
                .filter(player -> player.position().distanceToSqr(blast.position()) <= 1024.0D)
                .toList();
        if (blast.attachedTarget() instanceof ServerPlayer bomb) {
            bomb.getPersistentData().putBoolean(C4_BOMB_DEATH_TAG, true);
        }
        WariumExplosionCompat.c4(blast.level(), blast.position().x, blast.position().y, blast.position().z);
        for (ServerPlayer victim : possibleVictims) {
            if (victim.isDeadOrDying()) {
                awardSurprise(victim);
            }
        }
        if (blast.attachedTarget() instanceof ServerPlayer bomb && bomb.isAlive()) {
            bomb.getPersistentData().remove(C4_BOMB_DEATH_TAG);
        }
    }

    private static void awardSurprise(ServerPlayer player) {
        var advancement = player.server.getAdvancements().getAdvancement(SURPRISE_ADVANCEMENT);
        if (advancement != null) {
            player.getAdvancements().award(advancement, "surprise");
        }
    }

    private static Vec3 resolvePosition(MinecraftServer server, ChargeEntry entry, UUID owner) {
        ServerLevel level = server.getLevel(entry.levelKey());
        if (level == null) return null;
        if (entry instanceof BlockEntry block) {
            return isValidOwnedC4(level, block.pos(), owner) ? Vec3.atCenterOf(block.pos()) : null;
        }
        AttachedEntry attached = (AttachedEntry) entry;
        Entity entity = level.getEntity(attached.targetId());
        return entity instanceof LivingEntity living && living.isAlive() ? living.position() : null;
    }

    private static List<ChargeEntry> collectEntries(MinecraftServer server, UUID owner) {
        List<ChargeEntry> entries = new ArrayList<>();
        BLOCKS.forEach((dimension, byOwner) -> {
            if (server.getLevel(dimension) != null) {
                LinkedHashMap<BlockPos, Long> owned = byOwner.get(owner);
                if (owned != null) owned.forEach((pos, time) -> entries.add(new BlockEntry(dimension, pos, time)));
            }
        });
        ATTACHED.forEach((dimension, byOwner) -> {
            if (server.getLevel(dimension) != null) {
                LinkedHashMap<UUID, AttachedC4> owned = byOwner.get(owner);
                if (owned != null) owned.forEach((id, charge) ->
                        entries.add(new AttachedEntry(dimension, id, charge.targetId(), charge.placedGameTime())));
            }
        });
        return entries;
    }

    private static boolean isValidOwnedC4(ServerLevel level, BlockPos pos, UUID owner) {
        return level.hasChunkAt(pos)
                && level.getBlockState(pos).is(C4Content.c4Block())
                && level.getBlockEntity(pos) instanceof C4BlockEntity c4
                && owner.equals(c4.getOwner());
    }

    private static void removeWithoutDrop(MinecraftServer server, ChargeEntry entry, UUID owner) {
        ServerLevel level = server.getLevel(entry.levelKey());
        if (level == null) return;
        if (entry instanceof BlockEntry block) {
            removeBlockWithoutDrop(level, block.pos(), owner);
        } else {
            AttachedEntry attached = (AttachedEntry) entry;
            Entity entity = level.getEntity(attached.targetId());
            if (entity instanceof LivingEntity living) {
                removeAttachedCharge(level, living, owner, attached.chargeId());
            } else {
                unregisterAttached(level, owner, attached.chargeId());
            }
        }
    }

    private static void removeBlockWithoutDrop(ServerLevel level, BlockPos pos, UUID owner) {
        if (level.hasChunkAt(pos) && level.getBlockState(pos).is(C4Content.c4Block())) {
            level.removeBlock(pos, false);
        }
        unregister(level, pos, owner);
    }

    private static void removeAttachedCharge(ServerLevel level, LivingEntity target, UUID owner, UUID chargeId) {
        ListTag charges = target.getPersistentData().getList(ATTACHED_CHARGES_TAG, Tag.TAG_COMPOUND);
        for (int i = charges.size() - 1; i >= 0; i--) {
            CompoundTag charge = charges.getCompound(i);
            if (charge.hasUUID(CHARGE_ID_TAG) && chargeId.equals(charge.getUUID(CHARGE_ID_TAG))) {
                discardAttachedVisual(level, charge);
                charges.remove(i);
            }
        }
        if (charges.isEmpty()) target.getPersistentData().remove(ATTACHED_CHARGES_TAG);
        else target.getPersistentData().put(ATTACHED_CHARGES_TAG, charges);
        unregisterAttached(level, owner, chargeId);
    }

    private static void unregisterAttached(ServerLevel level, UUID owner, UUID chargeId) {
        Map<UUID, LinkedHashMap<UUID, AttachedC4>> byOwner = ATTACHED.get(level.dimension());
        if (byOwner == null) return;
        LinkedHashMap<UUID, AttachedC4> entries = byOwner.get(owner);
        if (entries == null) return;
        entries.remove(chargeId);
        prune(ATTACHED, level.dimension(), byOwner, owner, entries);
    }

    private static UUID spawnAttachedVisual(ServerLevel level, LivingEntity target, UUID chargeId) {
        AttachedC4VisualEntity visual = new AttachedC4VisualEntity(level, target, chargeId);
        return level.addFreshEntity(visual) ? visual.getUUID() : null;
    }

    private static boolean hasAttachedVisual(ServerLevel level, CompoundTag charge) {
        if (!charge.hasUUID(VISUAL_ID_TAG)) {
            return false;
        }
        Entity entity = level.getEntity(charge.getUUID(VISUAL_ID_TAG));
        return entity instanceof AttachedC4VisualEntity visual
                && visual.isAlive()
                && (!charge.hasUUID(CHARGE_ID_TAG) || visual.represents(charge.getUUID(CHARGE_ID_TAG)));
    }

    private static void discardAttachedVisual(ServerLevel level, CompoundTag charge) {
        if (!charge.hasUUID(VISUAL_ID_TAG)) {
            return;
        }
        Entity entity = level.getEntity(charge.getUUID(VISUAL_ID_TAG));
        if (entity instanceof AttachedC4VisualEntity) {
            entity.discard();
        }
    }

    private static <K, V> void prune(Map<ResourceKey<Level>, Map<UUID, LinkedHashMap<K, V>>> root,
                                     ResourceKey<Level> dimension, Map<UUID, LinkedHashMap<K, V>> byOwner,
                                     UUID owner, LinkedHashMap<K, V> entries) {
        if (entries.isEmpty()) byOwner.remove(owner);
        if (byOwner.isEmpty()) root.remove(dimension);
    }

    public record DetonationResult(int detonated, int activeBefore, int outOfRange) {
    }

    private sealed interface ChargeEntry permits BlockEntry, AttachedEntry {
        ResourceKey<Level> levelKey();
        long placedGameTime();
    }

    private record BlockEntry(ResourceKey<Level> levelKey, BlockPos pos, long placedGameTime) implements ChargeEntry {
    }

    private record AttachedEntry(ResourceKey<Level> levelKey, UUID chargeId, UUID targetId,
                                 long placedGameTime) implements ChargeEntry {
    }

    private record AttachedC4(UUID targetId, long placedGameTime) {
    }

    private record PendingBlast(ServerLevel level, Vec3 position, LivingEntity attachedTarget) {
    }
}
