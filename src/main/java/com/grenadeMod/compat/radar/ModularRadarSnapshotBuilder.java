package com.grenadeMod.compat.radar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Vector3dc;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.common.util.VectorConversionsMCKt;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class ModularRadarSnapshotBuilder {
    private ModularRadarSnapshotBuilder() {}

    private static final ResourceLocation VW_MODULAR_CORE = new ResourceLocation("valkyrien_warium", "modular_radar_core");
    private static final ResourceLocation CC_MODULAR_CORE = new ResourceLocation("crusty_chunks", "modular_radar_core");
    private static final ResourceLocation VW_SMALL_RADAR = new ResourceLocation("valkyrien_warium", "small_radar");
    private static final ResourceLocation CC_SMALL_RADAR = new ResourceLocation("crusty_chunks", "small_radar");

    private static final int MAX_SCAN_SLOTS = 64;
    private static final double DEFAULT_RANGE_PER_SIZE = 2000.0D;
    public static final double SMALL_RADAR_RANGE = 2000.0D;

    private static final Map<String, CachedRadarPos> SMALL_RADAR_BY_CONTROL = new ConcurrentHashMap<>();

    /**
     * Runtime control-node kill switch for the NOSE RADAR HUD.
     *
     * On VS ships, the small radar block entity can be ticked in shipyard coordinates while the
     * player interaction/toggle path may occur through the mounted ship interaction path. Keeping
     * an explicit control-node keyed disabled state prevents the radar tick cache from immediately
     * resurrecting the HUD after the player has switched the radar display off.
     */
    private static final Map<String, Boolean> NOSE_RADAR_HUD_DISABLED_BY_CONTROL = new ConcurrentHashMap<>();
    private static final long SMALL_RADAR_CACHE_TTL_TICKS = 100L;

    /**
     * WariumTactics-only HUD toggle for the pilot NOSE RADAR panel.
     *
     * WariumVS's small radar procedure does not store Range/FOV on the small radar block itself;
     * it hardcodes 2000 m / 90 degrees in RadarscriptProcedure. That means our old fallback
     * treated a linked small radar as online even when the pilot-facing HUD screen had been
     * intentionally toggled off. This explicit key gives the HUD a stable on/off state that
     * works for radars mounted on VS shipyard grids as well as normal world blocks.
     */
    public static final String NBT_NOSE_RADAR_HUD_ENABLED = "wariumtactics_nose_radar_hud_enabled";

    public static boolean isModularRadarCore(BlockState state) {
        if (state == null) return false;
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        return VW_MODULAR_CORE.equals(id) || CC_MODULAR_CORE.equals(id);
    }

    public static boolean isSmallRadar(BlockState state) {
        if (state == null) return false;
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        return VW_SMALL_RADAR.equals(id) || CC_SMALL_RADAR.equals(id);
    }

    public static boolean isNoseRadarHudEnabled(CompoundTag tag) {
        // Default to ON for existing worlds so a normal linked small radar still shows the panel.
        // Any explicit false disables the NOSE RADAR HUD immediately.
        if (tag == null) return true;
        if (tag.contains(NBT_NOSE_RADAR_HUD_ENABLED)) return tag.getBoolean(NBT_NOSE_RADAR_HUD_ENABLED);

        // Compatibility with earlier/experimental names and common Warium-style toggles.
        if (tag.contains("NoseRadarHudEnabled")) return tag.getBoolean("NoseRadarHudEnabled");
        if (tag.contains("SmallRadarHudEnabled")) return tag.getBoolean("SmallRadarHudEnabled");
        if (tag.contains("RadarHudEnabled")) return tag.getBoolean("RadarHudEnabled");
        if (tag.contains("RadarEnabled")) return tag.getBoolean("RadarEnabled");
        if (tag.contains("Enabled")) return tag.getBoolean("Enabled");

        return true;
    }

    public static void setNoseRadarHudEnabled(BlockEntity radarBe, boolean enabled) {
        if (radarBe == null) return;
        radarBe.getPersistentData().putBoolean(NBT_NOSE_RADAR_HUD_ENABLED, enabled);
        radarBe.setChanged();
    }

    /**
     * Sets the NOSE RADAR HUD toggle and mirrors it into a control-node cache.
     * Returns the linked control node, if the radar has one.
     */
    public static BlockPos setNoseRadarHudEnabled(ServerLevel level, BlockPos radarPos, boolean enabled) {
        if (level == null || radarPos == null || !level.isLoaded(radarPos)) return null;
        BlockEntity radarBe = level.getBlockEntity(radarPos);
        if (radarBe == null) return null;

        CompoundTag radarTag = radarBe.getPersistentData();
        radarTag.putBoolean(NBT_NOSE_RADAR_HUD_ENABLED, enabled);
        // Compatibility keys for older test builds. Keep them in sync so no stale false/true key wins.
        radarTag.putBoolean("NoseRadarHudEnabled", enabled);
        radarTag.putBoolean("SmallRadarHudEnabled", enabled);
        radarTag.putBoolean("RadarHudEnabled", enabled);
        radarBe.setChanged();

        BlockPos controlPos = readControlPos(radarTag);
        if (controlPos != null) {
            setNoseRadarHudEnabledForControl(level, controlPos, enabled);
        }
        return controlPos;
    }

    public static void setNoseRadarHudEnabledForControl(ServerLevel level, BlockPos controlPos, boolean enabled) {
        if (level == null || controlPos == null) return;
        String key = cacheKey(level, controlPos);
        if (enabled) {
            NOSE_RADAR_HUD_DISABLED_BY_CONTROL.remove(key);
        } else {
            NOSE_RADAR_HUD_DISABLED_BY_CONTROL.put(key, Boolean.TRUE);
            SMALL_RADAR_BY_CONTROL.remove(key);
        }
    }

    private static boolean isNoseRadarHudDisabledForControl(ServerLevel level, BlockPos controlPos) {
        return level != null && controlPos != null && Boolean.TRUE.equals(NOSE_RADAR_HUD_DISABLED_BY_CONTROL.get(cacheKey(level, controlPos)));
    }

    public static ModularRadarSnapshot build(ServerLevel level, BlockPos radarPos) {
        return build(level, radarPos, 0);
    }

    public static ModularRadarSnapshot build(ServerLevel level, BlockPos radarPos, int selectedSlot) {
        if (level == null || radarPos == null || !level.isLoaded(radarPos)) {
            return ModularRadarSnapshot.empty(radarPos);
        }

        BlockState radarState = level.getBlockState(radarPos);
        if (!isModularRadarCore(radarState)) {
            return ModularRadarSnapshot.empty(radarPos);
        }

        BlockEntity radarBe = level.getBlockEntity(radarPos);
        if (radarBe == null) {
            return new ModularRadarSnapshot(radarPos, true, false, 0, 0.0D,
                    radarPos.getX() + 0.5D, radarPos.getY() + 0.5D, radarPos.getZ() + 0.5D,
                    0.0D, -1.0D, List.of());
        }

        CompoundTag radarTag = radarBe.getPersistentData();
        boolean functional = safeBool(radarTag, "Functional");
        int size = clamp((int) Math.round(safeDouble(radarTag, "Size")), 0, 6);
        double range = functional ? DEFAULT_RANGE_PER_SIZE * size : 0.0D;

        Vec3 radarWorld = worldPosForRadar(level, radarPos);
        Vec3 forward = worldForward(level, radarPos, radarState);
        Vec3 radarVelocity = shipVelocityAt(level, radarPos);

        BlockPos controlPos = readControlPos(radarTag);
        List<RadarTargetSnapshot> targets = List.of();
        if (functional && range > 0.0D && controlPos != null && level.isLoaded(controlPos)) {
            BlockEntity controlBe = level.getBlockEntity(controlPos);
            if (controlBe != null) {
                targets = readTargets(controlBe.getPersistentData(), radarWorld, radarVelocity, selectedSlot);
            }
        }

        return new ModularRadarSnapshot(
                radarPos,
                true,
                functional,
                size,
                range,
                radarWorld.x,
                radarWorld.y,
                radarWorld.z,
                forward.x,
                forward.z,
                targets
        );
    }

    public static void rememberSmallRadarIfLinked(ServerLevel level, BlockPos radarPos, BlockState radarState) {
        if (level == null || radarPos == null || radarState == null || !isSmallRadar(radarState)) return;
        if (!level.isLoaded(radarPos)) return;

        BlockEntity radarBe = level.getBlockEntity(radarPos);
        if (radarBe == null) return;

        CompoundTag radarTag = radarBe.getPersistentData();
        BlockPos controlPos = readControlPos(radarTag);
        if (controlPos == null) return;

        String key = cacheKey(level, controlPos);
        if (!isNoseRadarHudEnabled(radarTag) || isNoseRadarHudDisabledForControl(level, controlPos)) {
            SMALL_RADAR_BY_CONTROL.remove(key);
            return;
        }

        SMALL_RADAR_BY_CONTROL.put(key, new CachedRadarPos(radarPos.immutable(), level.getGameTime()));
    }

    public static ModularRadarSnapshot buildSmallRadarForControl(ServerLevel level, BlockPos controlPos, int selectedSlot) {
        return buildSmallRadarForControl(level, controlPos, selectedSlot, null);
    }

    public static ModularRadarSnapshot buildSmallRadarForControl(ServerLevel level, BlockPos controlPos, int selectedSlot, Entity viewer) {
        if (level == null || controlPos == null) {
            return ModularRadarSnapshot.empty(controlPos);
        }

        if (isNoseRadarHudDisabledForControl(level, controlPos)) {
            return ModularRadarSnapshot.empty(controlPos);
        }

        CachedRadarPos cached = SMALL_RADAR_BY_CONTROL.get(cacheKey(level, controlPos));
        if (cached == null || level.getGameTime() - cached.lastSeenTick > SMALL_RADAR_CACHE_TTL_TICKS) {
            return ModularRadarSnapshot.empty(controlPos);
        }

        ModularRadarSnapshot exact = buildSmallRadar(level, cached.radarPos, controlPos, selectedSlot);
        if (!exact.validRadar()) {
            SMALL_RADAR_BY_CONTROL.remove(cacheKey(level, controlPos), cached);
            return ModularRadarSnapshot.empty(controlPos);
        }

        return exact;
    }

    public static ModularRadarSnapshot buildSmallRadar(ServerLevel level, BlockPos radarPos, BlockPos expectedControlPos, int selectedSlot) {
        if (level == null || radarPos == null || !level.isLoaded(radarPos)) {
            return ModularRadarSnapshot.empty(radarPos);
        }

        BlockState radarState = level.getBlockState(radarPos);
        if (!isSmallRadar(radarState)) {
            return ModularRadarSnapshot.empty(radarPos);
        }

        BlockEntity radarBe = level.getBlockEntity(radarPos);
        if (radarBe == null) {
            return ModularRadarSnapshot.empty(radarPos);
        }

        CompoundTag radarTag = radarBe.getPersistentData();
        if (!isNoseRadarHudEnabled(radarTag)) {
            return new ModularRadarSnapshot(
                    radarPos,
                    true,
                    false,
                    1,
                    0.0D,
                    radarPos.getX() + 0.5D,
                    radarPos.getY() + 0.5D,
                    radarPos.getZ() + 0.5D,
                    0.0D,
                    -1.0D,
                    List.of()
            );
        }

        boolean functional = smallRadarFunctional(radarTag);
        double range = functional ? smallRadarRange(radarTag) : 0.0D;
        BlockPos controlPos = readControlPos(radarTag);
        if (controlPos == null) {
            return ModularRadarSnapshot.empty(radarPos);
        }
        if (expectedControlPos != null && !expectedControlPos.equals(controlPos)) {
            return ModularRadarSnapshot.empty(radarPos);
        }
        if (isNoseRadarHudDisabledForControl(level, controlPos)) {
            return ModularRadarSnapshot.empty(controlPos);
        }

        Vec3 radarWorld = worldPosForRadar(level, radarPos);
        Vec3 forward = worldForward(level, radarPos, radarState);
        Vec3 radarVelocity = shipVelocityAt(level, radarPos);

        List<RadarTargetSnapshot> targets = List.of();
        if (functional && range > 0.0D && level.isLoaded(controlPos)) {
            BlockEntity controlBe = level.getBlockEntity(controlPos);
            if (controlBe != null) {
                targets = readTargets(controlBe.getPersistentData(), radarWorld, radarVelocity, selectedSlot);
            }
        }

        return new ModularRadarSnapshot(
                radarPos,
                true,
                functional,
                1,
                range,
                radarWorld.x,
                radarWorld.y,
                radarWorld.z,
                forward.x,
                forward.z,
                targets
        );
    }

    private static List<RadarTargetSnapshot> readTargets(CompoundTag controlTag, Vec3 radarWorld, Vec3 radarVelocity, int selectedSlot) {
        if (controlTag == null) return List.of();

        int targetsReported = clamp((int) Math.round(safeDouble(controlTag, "Targets")), 0, MAX_SCAN_SLOTS);
        if (targetsReported <= 0) {
            return List.of();
        }

        int activeSlot = selectedSlot > 0 ? selectedSlot : clamp((int) Math.round(safeDouble(controlTag, "SelectedTarget")), 0, MAX_SCAN_SLOTS);

        List<RadarTargetSnapshot> targets = new ArrayList<>();
        for (int slot = 1; slot <= targetsReported && targets.size() < RadarTargetSnapshot.MAX_TARGETS; slot++) {
            double confirmation = readSlotDouble(controlTag, "TargetConfirmation", slot, 0.0D);
            if (confirmation <= 0.0D) continue;

            double x = readSlotDouble(controlTag, "TargetX", slot, Double.NaN);
            double y = readSlotDouble(controlTag, "TargetY", slot, Double.NaN);
            double z = readSlotDouble(controlTag, "TargetZ", slot, Double.NaN);
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) continue;

            Vec3 targetWorld = new Vec3(x + 0.5D, y + 0.5D, z + 0.5D);
            Vec3 rel = targetWorld.subtract(radarWorld);
            double distance = rel.length();
            if (distance <= 0.001D) continue;

            // WariumVS writes target ship velocity as TMX/TMY/TMZ and divides by 20.0 before storing.
            // Convert it back to m/s for a useful radar display.
            double tvx = readSlotDouble(controlTag, "TMX", slot, 0.0D) * 20.0D;
            double tvy = readSlotDouble(controlTag, "TMY", slot, 0.0D) * 20.0D;
            double tvz = readSlotDouble(controlTag, "TMZ", slot, 0.0D) * 20.0D;
            Vec3 relativeVelocity = new Vec3(tvx - radarVelocity.x, tvy - radarVelocity.y, tvz - radarVelocity.z);
            double relativeSpeed = relativeVelocity.length();
            double closingSpeed = -relativeVelocity.dot(rel.normalize());

            targets.add(new RadarTargetSnapshot(
                    slot,
                    targetWorld.x, targetWorld.y, targetWorld.z,
                    rel.x, rel.y, rel.z,
                    distance,
                    relativeSpeed,
                    closingSpeed,
                    confirmation,
                    slot == activeSlot
            ));
        }

        targets.sort(Comparator.comparingDouble(RadarTargetSnapshot::distance));
        return targets;
    }

    private static boolean smallRadarFunctional(CompoundTag tag) {
        return isNoseRadarHudEnabled(tag) && smallRadarFov(tag) > 0.0D && smallRadarRange(tag) > 0.0D;
    }

    private static double smallRadarFov(CompoundTag tag) {
        if (tag != null && tag.contains("FOV")) {
            return safeDouble(tag, "FOV");
        }
        return 90.0D;
    }

    private static double smallRadarRange(CompoundTag tag) {
        if (tag != null && tag.contains("Range")) {
            double range = safeDouble(tag, "Range");
            return Double.isFinite(range) && range > 0.0D ? range : 0.0D;
        }
        return SMALL_RADAR_RANGE;
    }

    private static BlockPos readControlPos(CompoundTag tag) {
        if (tag == null) return null;
        if (!tag.contains("ControlX") || !tag.contains("ControlY") || !tag.contains("ControlZ")) return null;
        int x = (int) Math.round(tag.getDouble("ControlX"));
        int y = (int) Math.round(tag.getDouble("ControlY"));
        int z = (int) Math.round(tag.getDouble("ControlZ"));
        return new BlockPos(x, y, z);
    }

    private static Vec3 worldPosForRadar(ServerLevel level, BlockPos pos) {
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, pos);
        Vec3 local = Vec3.atCenterOf(pos);
        if (ship == null) return local;
        return VectorConversionsMCKt.toMinecraft(ship.getShipToWorld().transformPosition(VectorConversionsMCKt.toJOML(local)));
    }

    private static Vec3 worldForward(ServerLevel level, BlockPos pos, BlockState state) {
        Direction facing = readFacing(state);
        Vec3 localForward = Vec3.atLowerCornerOf(facing.getNormal());
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, pos);
        Vec3 out = ship == null
                ? localForward
                : VectorConversionsMCKt.toMinecraft(ship.getShipToWorld().transformDirection(VectorConversionsMCKt.toJOML(localForward)));

        Vec3 flat = new Vec3(out.x, 0.0D, out.z);
        if (flat.lengthSqr() < 1.0E-6D) return new Vec3(0.0D, 0.0D, -1.0D);
        return flat.normalize();
    }

    private static Direction readFacing(BlockState state) {
        for (var property : state.getProperties()) {
            if ("facing".equals(property.getName()) && property instanceof net.minecraft.world.level.block.state.properties.DirectionProperty dirProp) {
                try {
                    return state.getValue(dirProp);
                } catch (Throwable ignored) {}
            }
        }
        return Direction.NORTH;
    }

    private static Vec3 shipVelocityAt(ServerLevel level, BlockPos pos) {
        LoadedServerShip ship = VSGameUtilsKt.getLoadedShipManagingPos(level, pos);
        if (ship == null) return Vec3.ZERO;
        Vector3dc v = ship.getVelocity();
        if (v == null) return Vec3.ZERO;
        return new Vec3(v.x(), v.y(), v.z());
    }

    private static double readSlotDouble(CompoundTag tag, String prefix, int slot, double fallback) {
        String plain = prefix + slot;
        if (tag.contains(plain)) return safeDouble(tag, plain);

        String decimal = prefix + String.format(Locale.ROOT, "%.1f", (double) slot);
        if (tag.contains(decimal)) return safeDouble(tag, decimal);

        // Warium's generated code concatenates a double, so slot 1 is commonly "1.0".
        String doubleString = prefix + Double.toString((double) slot);
        if (tag.contains(doubleString)) return safeDouble(tag, doubleString);

        return fallback;
    }

    private static boolean safeBool(CompoundTag tag, String key) {
        if (tag == null || key == null || !tag.contains(key)) return false;
        try {
            return tag.getBoolean(key);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static double safeDouble(CompoundTag tag, String key) {
        if (tag == null || key == null || !tag.contains(key)) return 0.0D;
        try {
            return tag.getDouble(key);
        } catch (Throwable ignored) {
            try {
                return tag.getInt(key);
            } catch (Throwable ignoredToo) {
                return 0.0D;
            }
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static String cacheKey(ServerLevel level, BlockPos controlPos) {
        return level.dimension().location().toString() + ":" + controlPos.asLong();
    }

    private record CachedRadarPos(BlockPos radarPos, long lastSeenTick) {}
}
