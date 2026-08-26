package com.grenadeMod.compat.weapon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.registries.ForgeRegistries;

import com.grenadeMod.compat.rscamera.RsCameraAimLinkSavedData;
import com.grenadeMod.compat.ValkyrienSkiesHelper;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import com.grenadeMod.compat.weapon.DirectionalVerticalSlabBlock;
import com.grenadeMod.compat.weapon.VerticalSlabType;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.Ship;

import java.util.*;

/**
 * Milestone #4 (server-side snapshot):
 *  - abbreviations + strict whitelist
 *  - ammo/max + RDY/EMPTY
 *  - BCN/ART cooldown as "WAIT X.Xs"
 *
 * This runs server-side at low frequency (1/sec) and sends preformatted strings to the client.
 */
public class WeaponHudService {

    private static final Map<ResourceLocation, String> ABBREV = new HashMap<>();
    private static final Set<ResourceLocation> COOLDOWN_WEAPONS = new HashSet<>();
    private static final Map<ResourceLocation, Integer> AMMO_CAP_OVERRIDE = new HashMap<>();
    private static final Map<Long, Long> LEGACY_SCAN_COOLDOWN = new HashMap<>();
    private static final Map<Long, Long> TURRET_SCAN_COOLDOWN = new HashMap<>();
    private static final long LEGACY_SCAN_INTERVAL_TICKS = 100L;
    private static final long TURRET_SCAN_INTERVAL_TICKS = 600L;

    private static final ResourceLocation AUTOCANNON_DRUM = new ResourceLocation("crusty_chunks", "autocannon_drum");
    private static final ResourceLocation ROTATOR = new ResourceLocation("valkyrien_warium", "rotator");
    private static final ResourceLocation VERTICAL_ROTATOR = new ResourceLocation("valkyrien_warium", "vertical_rotator");
    private static final ResourceLocation CONTROL_SEAT = new ResourceLocation("valkyrien_warium", "control_seat");

    static {
        put("crusty_chunks", "light_machine_gun", "LMG");
        put("crusty_chunks", "machine_gun", "MG");
        put("crusty_chunks", "heavy_machine_gun", "HMG");
        put("crusty_chunks", "flame_thrower", "FLM");

        put("crusty_chunks", "rotary_auto_cannon", "RAC");
        put("crusty_chunks", "light_autocannon", "LAC");
        put("crusty_chunks", "autocannon", "HAC");
        put("wariumtactics", "double_autocannon_slab_wing", "QAC");
        put("wariumtactics", "vertical_double_autocannon_slab_wing", "QAC");

        put("crusty_chunks", "battle_cannon_breech", "BCN");
        put("crusty_chunks", "artillerybreech", "ART");

        put("crusty_chunks", "rocket_pod", "RKT-AT");
        put("wariumtactics", "hydra_rocket_pod", "RKT-L");
        put("crusty_chunks", "large_rocket_pod", "RKT-H");
        put("crusty_chunks", "countermeasure_dispenser", "CM");
        put("crusty_chunks", "minigun", "MINI");

        put("crusty_chunks", "strike_spear_missile_hardpoint", "MSL-S");
        put("crusty_chunks", "radar_spear_missile_hardpoint", "MSL-R");
        put("crusty_chunks", "fire_spear_missile_hardpoint", "MSL-F");
        put("crusty_chunks", "seeker_spear_missile_hardpoint", "MSL-K");
        put("crusty_chunks", "empty_missile_hardpoint", "MSL-E");

        put("crusty_chunks", "gas_bomb", "GAS");
        put("crusty_chunks", "small_bomb", "BMB-S");
        put("crusty_chunks", "cluster_of_bombs", "CBM");
        put("wariumtactics", "cluster_of_mines", "CBM-M");
        put("crusty_chunks", "fission_bomb", "BMB-M");
        put("crusty_chunks", "fusion_bomb", "BMB-M");
        put("crusty_chunks", "redstone_tnt", "BMB-M");

        put("crusty_chunks", "ordinance_core", "CORE");
        put("wariumtactics", "tv_ordinance_nose_warhead_block", "TV");
        put("crusty_chunks", "ordinance_heavy_warhead", "HE");
        put("crusty_chunks", "ordinance_incendiary_warhead", "FIR");
        put("crusty_chunks", "ordinance_kinetic_head", "KIN");
        put("crusty_chunks", "ordinance_cluster_warhead", "CLU");

        COOLDOWN_WEAPONS.add(new ResourceLocation("crusty_chunks", "battle_cannon_breech"));
        COOLDOWN_WEAPONS.add(new ResourceLocation("crusty_chunks", "artillerybreech"));

        // capacity overrides
        AMMO_CAP_OVERRIDE.put(new ResourceLocation("crusty_chunks", "rocket_pod"), 9);
        AMMO_CAP_OVERRIDE.put(new ResourceLocation("wariumtactics", "hydra_rocket_pod"), 19);
        AMMO_CAP_OVERRIDE.put(new ResourceLocation("crusty_chunks", "large_rocket_pod"), 4);
        // Countermeasure launcher uses a persistent "Ammo" counter with a hard max of 12.
        AMMO_CAP_OVERRIDE.put(new ResourceLocation("crusty_chunks", "countermeasure_dispenser"), 12);
        for (String color : new String[]{
                "black", "blue", "brown", "cyan", "gray", "green", "light_blue", "light_gray",
                "lime", "magenta", "orange", "pink", "purple", "red", "white", "yellow"
        }) {
            ResourceLocation id = new ResourceLocation("wariumtactics", color + "_countermeasure_dispenser");
            ABBREV.put(id, "CM");
            AMMO_CAP_OVERRIDE.put(id, 12);
        }

        // Minigun uses a persistent "Ammo" counter; pick a sensible HUD cap (tweakable if you prefer).
        AMMO_CAP_OVERRIDE.put(new ResourceLocation("crusty_chunks", "minigun"), 200);

        AMMO_CAP_OVERRIDE.put(new ResourceLocation("crusty_chunks", "light_autocannon"), 200);
        AMMO_CAP_OVERRIDE.put(new ResourceLocation("crusty_chunks", "rotary_auto_cannon"), 200);
        AMMO_CAP_OVERRIDE.put(new ResourceLocation("crusty_chunks", "autocannon"), 75);
        AMMO_CAP_OVERRIDE.put(new ResourceLocation("wariumtactics", "double_autocannon_slab_wing"), 200);
        AMMO_CAP_OVERRIDE.put(new ResourceLocation("wariumtactics", "vertical_double_autocannon_slab_wing"), 200);

        AMMO_CAP_OVERRIDE.put(new ResourceLocation("crusty_chunks", "light_machine_gun"), 200);
        AMMO_CAP_OVERRIDE.put(new ResourceLocation("crusty_chunks", "machine_gun"), 200);
        AMMO_CAP_OVERRIDE.put(new ResourceLocation("crusty_chunks", "heavy_machine_gun"), 200);

        // bombs, noses, missile hardpoints are single-payload for HUD
        for (String p : new String[]{
                "gas_bomb","small_bomb","cluster_of_bombs","fission_bomb","fusion_bomb","redstone_tnt",
                "ordinance_heavy_warhead","ordinance_incendiary_warhead","ordinance_kinetic_head","ordinance_cluster_warhead",
                "strike_spear_missile_hardpoint","radar_spear_missile_hardpoint","fire_spear_missile_hardpoint","seeker_spear_missile_hardpoint"
        }) {
            AMMO_CAP_OVERRIDE.put(new ResourceLocation("crusty_chunks", p), 1);
        }
        AMMO_CAP_OVERRIDE.put(new ResourceLocation("wariumtactics", "cluster_of_mines"), 1);
        AMMO_CAP_OVERRIDE.put(new ResourceLocation("wariumtactics", "tv_ordinance_nose_warhead_block"), 1);
    }

    private static void put(String ns, String path, String abbr) {
        ABBREV.put(new ResourceLocation(ns, path), abbr);
    }

    public static boolean hasAbbrev(ResourceLocation id) {
        return ABBREV.containsKey(id);
    }

    /**
     * Read the current radar target count from the linked control node.
     *
     * WariumVS radar procedures write the live target count to the control node BE persistent data
     * under the key "Targets". Reading that cached value is much cheaper and more reliable than
     * trying to rediscover radar blocks or query VS ships during HUD rendering.
     */
    public static int readRadarTargetCount(ServerLevel level, BlockPos controlPos) {
        if (level == null || controlPos == null) return 0;

        BlockEntity be = level.getBlockEntity(controlPos);
        if (be == null) return 0;

        CompoundTag tag = be.getPersistentData();
        return Math.max(0, safeInt(tag, "Targets"));
    }

    public static List<String> buildWeaponLines(ServerLevel level, BlockPos controlPos, int channel) {
        List<String> out = new ArrayList<>();
        WeaponHudLinkSavedData linksData = WeaponHudLinkSavedData.get(level);

        // Keep saved links aligned with native WariumVS channel/control edits.
        reconcileLinks(level, controlPos, linksData);

        Set<BlockPos> linked = linksData.getLinkedWeapons(controlPos, channel);
        if (!linked.isEmpty()) {
            List<BlockPos> sorted = new ArrayList<>(linked);
            sorted.sort(Comparator.comparingDouble(p -> p.distSqr(controlPos)));

            for (BlockPos weaponPos : sorted) {
                BlockEntity be = level.getBlockEntity(weaponPos);
                if (be == null) continue;

                BlockState state = level.getBlockState(weaponPos);
                ResourceLocation id = ForgeRegistries.BLOCKS.getKey(state.getBlock());
                if (id == null) continue;

                String ab = abbreviation(state, id);
                if (ab == null) continue;

                CompoundTag tag = be.getPersistentData();
                boolean camLinked = false;
                try {
                    camLinked = RsCameraAimLinkSavedData.get(level).isWeaponLinked(weaponPos);
                } catch (Throwable ignored) {}
                if (COOLDOWN_WEAPONS.contains(id)) {
                    String line = formatCooldownLine(ab, tag);
                    if (camLinked) line = "[CAM] " + line;
                    out.add(line);
                } else {
                    String line = formatAmmoLine(level, be, id, ab);
                    if (camLinked) line = "[CAM] " + line;
                    out.add(line);
                }

                if (out.size() >= 6) return out;
            }

            return out;
        }

        // Fallback world scan for older links that predate SavedData migration.
        // Keep it throttled so legacy support does not turn into a recurring TPS hitch.
        long gt = level.getGameTime();
        long controlKey = controlPos.asLong();
        Long lastLegacyScan = LEGACY_SCAN_COOLDOWN.get(controlKey);
        if (lastLegacyScan != null && (gt - lastLegacyScan) < LEGACY_SCAN_INTERVAL_TICKS) {
            return out;
        }
        LEGACY_SCAN_COOLDOWN.put(controlKey, gt);

        int rChunks = 2; // preserve legacy reach, but scan infrequently and persist the result
        for (int cx = -rChunks; cx <= rChunks; cx++) {
            for (int cz = -rChunks; cz <= rChunks; cz++) {
                BlockPos p = controlPos.offset(cx * 16, 0, cz * 16);
                if (!level.hasChunkAt(p)) continue;
                var chunk = level.getChunkAt(p);

                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be == null) continue;
                    CompoundTag tag = be.getPersistentData();
                    if (!matchesControl(tag, controlPos)) continue;

                    int ch = tag.contains("WeaponHudChannel") ? tag.getInt("WeaponHudChannel")
                            : (tag.contains("WeaponChannel") ? tag.getInt("WeaponChannel") : -1);

                    BlockState state = level.getBlockState(be.getBlockPos());
                    ResourceLocation id = ForgeRegistries.BLOCKS.getKey(state.getBlock());
                    if (id == null) continue;

                    String ab = abbreviation(state, id);
                    if (ab == null) continue; // strict whitelist

                    // Persist the discovered legacy link so future HUD requests do not rescan.
                    linksData.linkWeapon(controlPos, ch, be.getBlockPos());

                    if (ch != channel) continue;

                    boolean camLinked = false;
                    try {
                        camLinked = RsCameraAimLinkSavedData.get(level).isWeaponLinked(be.getBlockPos());
                    } catch (Throwable ignored) {}

                    if (COOLDOWN_WEAPONS.contains(id)) {
                        String line = formatCooldownLine(ab, tag);
                        if (camLinked) line = "[CAM] " + line;
                        out.add(line);
                    } else {
                        String line = formatAmmoLine(level, be, id, ab);
                        if (camLinked) line = "[CAM] " + line;
                        out.add(line);
                    }

                    if (out.size() >= 6) return out;
                }
            }
        }
        return out;
    }

    private static String abbreviation(BlockState state, ResourceLocation id) {
        if (id != null && "wariumtactics".equals(id.getNamespace())
                && "double_autocannon_slab_wing".equals(id.getPath())
                && state != null && state.hasProperty(BlockStateProperties.SLAB_TYPE)
                && state.getValue(BlockStateProperties.SLAB_TYPE) != SlabType.DOUBLE) {
            return "TAC";
        }
        if (id != null && "wariumtactics".equals(id.getNamespace())
                && "vertical_double_autocannon_slab_wing".equals(id.getPath())
                && state != null && state.hasProperty(DirectionalVerticalSlabBlock.TYPE)
                && state.getValue(DirectionalVerticalSlabBlock.TYPE) != VerticalSlabType.DOUBLE) {
            return "TAC";
        }
        return ABBREV.get(id);
    }

    /**
     * Returns the linked rotator child's yaw relative to its mounting frame.
     * Ground-mounted turrets use world north; ship-mounted turrets use the parent
     * ship's forward direction. This is the same loaded-ship resolution WariumVS
     * uses to drive the bearing itself.
     */
    public static float readRelativeTurretAngle(ServerLevel level, BlockPos controlPos, int channel) {
        if (level == null || controlPos == null) return Float.NaN;
        try {
            WeaponHudLinkSavedData links = WeaponHudLinkSavedData.get(level);
            reconcileTurretLinks(level, controlPos, links);

            Ship parent = ValkyrienSkiesHelper.getLoadedShipManagingPos(level, controlPos);
            Vector3d referenceForward = parent == null ? new Vector3d(0.0D, 0.0D, -1.0D) : shipForward(parent);
            if (!hasHorizontalDirection(referenceForward)) return Float.NaN;

            List<BlockPos> rotators = new ArrayList<>(links.getLinkedRotators(controlPos));
            rotators.sort(Comparator.comparingDouble(pos -> pos.distSqr(controlPos)));
            for (BlockPos rotatorPos : rotators) {
                if (!level.hasChunkAt(rotatorPos) || !isRotator(level.getBlockState(rotatorPos))) continue;

                Ship turret = resolveRotatorChildShip(level, rotatorPos, parent);
                if (turret == null || turret.getTransform() == null
                        || (parent != null && turret.getId() == parent.getId())) continue;

                Vector3d turretForward = shipForward(turret);
                if (!hasHorizontalDirection(turretForward)) continue;

                float turretHeading = headingDegrees(turretForward);
                float referenceHeading = headingDegrees(referenceForward);
                return Mth.wrapDegrees(turretHeading - referenceHeading);
            }
        } catch (Throwable ignored) {
        }
        return Float.NaN;
    }

    private static void reconcileTurretLinks(ServerLevel level, BlockPos controlPos,
                                             WeaponHudLinkSavedData links) {
        for (BlockPos rotatorPos : new HashSet<>(links.getLinkedRotators(controlPos))) {
            if (!level.hasChunkAt(rotatorPos)) continue;
            BlockEntity be = level.getBlockEntity(rotatorPos);
            if (be == null || !isRotator(level.getBlockState(rotatorPos))
                    || (hasExplicitControlBinding(be.getPersistentData())
                    && !matchesControl(be.getPersistentData(), controlPos))) {
                links.unlinkRotator(controlPos, rotatorPos);
            }
        }

        for (BlockPos seatPos : new HashSet<>(links.getLinkedSeats(controlPos))) {
            if (!level.hasChunkAt(seatPos)) continue;
            BlockEntity be = level.getBlockEntity(seatPos);
            if (be == null || !isControlSeat(level.getBlockState(seatPos))
                    || (hasExplicitControlBinding(be.getPersistentData())
                    && !matchesControl(be.getPersistentData(), controlPos))) {
                links.unlinkSeat(controlPos, seatPos);
            }
        }

        boolean needsRotator = links.getLinkedRotators(controlPos).isEmpty();
        boolean needsSeat = links.getLinkedSeats(controlPos).isEmpty();
        if (!needsRotator && !needsSeat) return;

        long gameTime = level.getGameTime();
        long controlKey = controlPos.asLong();
        Long lastScan = TURRET_SCAN_COOLDOWN.get(controlKey);
        if (lastScan != null && gameTime - lastScan < TURRET_SCAN_INTERVAL_TICKS) return;
        TURRET_SCAN_COOLDOWN.put(controlKey, gameTime);

        // Compatibility discovery for vehicles linked before component links were persisted.
        // Native WariumVS stores the selected node as ControlX/Y/Z on linked block entities.
        int chunkRadius = 2;
        for (int cx = -chunkRadius; cx <= chunkRadius; cx++) {
            for (int cz = -chunkRadius; cz <= chunkRadius; cz++) {
                BlockPos probe = controlPos.offset(cx * 16, 0, cz * 16);
                if (!level.hasChunkAt(probe)) continue;
                var chunk = level.getChunkAt(probe);
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be == null || !matchesControl(be.getPersistentData(), controlPos)) continue;
                    BlockPos pos = be.getBlockPos();
                    BlockState state = level.getBlockState(pos);
                    if (needsRotator && isRotator(state)) {
                        links.linkRotator(controlPos, pos);
                    } else if (needsSeat && isControlSeat(state)) {
                        links.linkSeat(controlPos, pos);
                    }
                }
            }
        }
    }

    private static Ship resolveRotatorChildShip(ServerLevel level, BlockPos rotatorPos, Ship parent) {
        LinkedHashSet<BlockPos> metadataSources = new LinkedHashSet<>();
        metadataSources.add(rotatorPos);
        metadataSources.add(rotatorPos.above());
        for (Direction direction : Direction.values()) {
            metadataSources.add(rotatorPos.relative(direction));
        }

        for (BlockPos sourcePos : metadataSources) {
            if (!level.hasChunkAt(sourcePos)) continue;
            BlockEntity source = level.getBlockEntity(sourcePos);
            if (source == null) continue;
            BlockPos bearingPos = readTaggedPosition(source.getPersistentData(),
                    "BearingX", "BearingY", "BearingZ");
            Ship child = shipOtherThan(level, bearingPos, parent);
            if (child != null) return child;
        }

        // Freshly assembled rotators normally put the shaft/child immediately above the base.
        // Neighbor checks also cover vertical variants and old WariumVS layouts.
        for (BlockPos candidate : metadataSources) {
            Ship child = shipOtherThan(level, candidate, parent);
            if (child != null) return child;
        }
        return null;
    }

    private static Ship shipOtherThan(ServerLevel level, BlockPos pos, Ship excluded) {
        if (pos == null) return null;
        Ship ship = ValkyrienSkiesHelper.getLoadedShipManagingPos(level, pos);
        if (ship == null || ship.getTransform() == null) return null;
        return excluded != null && ship.getId() == excluded.getId() ? null : ship;
    }

    private static BlockPos readTaggedPosition(CompoundTag tag, String xKey, String yKey, String zKey) {
        if (tag == null || !tag.contains(xKey) || !tag.contains(yKey) || !tag.contains(zKey)) return null;
        try {
            return BlockPos.containing(tag.getDouble(xKey), tag.getDouble(yKey), tag.getDouble(zKey));
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Vector3d shipForward(Ship ship) {
        Vector3d forward = new Vector3d(0.0D, 0.0D, -1.0D);
        if (ship != null && ship.getTransform() != null) {
            new Quaterniond(ship.getTransform().getShipToWorldRotation()).transform(forward);
        }
        return forward;
    }

    private static Direction horizontalFacing(BlockState state) {
        if (state == null) return null;
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        }
        if (state.hasProperty(BlockStateProperties.FACING)) {
            Direction facing = state.getValue(BlockStateProperties.FACING);
            return facing.getAxis().isHorizontal() ? facing : null;
        }
        return null;
    }

    private static boolean isRotator(BlockState state) {
        ResourceLocation id = state == null ? null : ForgeRegistries.BLOCKS.getKey(state.getBlock());
        return ROTATOR.equals(id) || VERTICAL_ROTATOR.equals(id);
    }

    private static boolean isControlSeat(BlockState state) {
        ResourceLocation id = state == null ? null : ForgeRegistries.BLOCKS.getKey(state.getBlock());
        return CONTROL_SEAT.equals(id);
    }

    private static boolean hasHorizontalDirection(Vector3d vector) {
        return vector != null && (vector.x * vector.x) + (vector.z * vector.z) >= 1.0e-8D;
    }

    private static float headingDegrees(Vector3d forward) {
        return (float) Math.toDegrees(Math.atan2(forward.x, -forward.z));
    }

    private static void reconcileLinks(ServerLevel level, BlockPos controlPos, WeaponHudLinkSavedData linksData) {
        // Reconcile existing SavedData links against live BE channel values.
        Set<BlockPos> known = new HashSet<>(linksData.getLinkedWeaponsAnyChannel(controlPos));
        for (BlockPos weaponPos : known) {
            BlockEntity be = level.getBlockEntity(weaponPos);
            if (be == null) {
                linksData.unlinkWeapon(controlPos, weaponPos);
                continue;
            }

            ResourceLocation id = ForgeRegistries.BLOCKS.getKey(level.getBlockState(weaponPos).getBlock());
            if (id == null || !hasAbbrev(id)) {
                linksData.unlinkWeapon(controlPos, weaponPos);
                continue;
            }

            CompoundTag tag = be.getPersistentData();

            // IMPORTANT: Do NOT require a control-pos tag on the weapon.
            // Our linking system stores the association in SavedData; many weapons do not
            // (and should not) store a ControlX/Y/Z or WeaponControlPos binding.
            //
            // However, if a legacy link DOES have an explicit control binding on the weapon,
            // honor it and unlink if it no longer matches this control node.
            if (hasExplicitControlBinding(tag) && !matchesControl(tag, controlPos)) {
                linksData.unlinkWeapon(controlPos, weaponPos);
                continue;
            }

            int liveChannel = readWeaponChannel(tag);
            linksData.linkWeapon(controlPos, liveChannel, weaponPos);
        }

        // NOTE: We intentionally do NOT do an expensive world scan here anymore.
        // Links are created explicitly via WeaponLinkHandler and persisted in SavedData.
    }

    private static boolean hasExplicitControlBinding(CompoundTag tag) {
        return tag.contains("WeaponControlPos") || tag.contains("ControlPos")
                || (tag.contains("ControlX") && tag.contains("ControlY") && tag.contains("ControlZ"));
    }

    private static String formatCooldownLine(String abbr, CompoundTag tag) {
        double rem = 0.0;
        if (tag.contains("cooldown")) rem = tag.getDouble("cooldown");
        else if (tag.contains("Cooldown")) rem = tag.getDouble("Cooldown");

        double sec = rem / 20.0;
        if (sec <= 0.05) return abbr + " RDY";
        return String.format(Locale.ROOT, "%s WAIT %.1fs", abbr, sec);
    }

    private static String formatAmmoLine(ServerLevel level, BlockEntity be, ResourceLocation id, String abbr) {
        int max = AMMO_CAP_OVERRIDE.getOrDefault(id, -1);

        // Ordinance core: detect which nose/head is attached and display CORE-<ABBR>.
        // TV ordnance needs the rear block too because the same TV nose becomes either
        // a TV missile with an ordinance thruster or a TV glide bomb with ordinance fins.
        if ("ordinance_core".equals(id.getPath())) {
            String payload = detectOrdinancePayload(level, be.getBlockPos());
            String coreLabel = (payload == null) ? "CORE" : ("CORE-" + payload);
            return coreLabel + " 1/1 RDY";
        }

        // machine guns: persistent Ammo/AmmoSize
        String path = id.getPath();
        if (path.contains("machine_gun") || path.equals("light_machine_gun") || path.equals("heavy_machine_gun")) {
            CompoundTag t = be.getPersistentData();

            // Heavy machine gun grenade mode: show as distinct weapon label.
            if ("heavy_machine_gun".equals(path) && isGrenadeMode(t)) {
                // We don't have reliable round accounting for grenade mode without deeper Warium hooks,
                // but we can still surface it as a separate weapon type.
                return "HMG-G RDY";
            }

            int cur = readInt(t, "Ammo");
            int size = readInt(t, "AmmoSize");
            if (size > 0) max = size;
            if (max < 0) max = 0;
            return ammoString(abbr, cur, max);
        }

        // autocannons: adjacent drum Ammo/AmmoType
        if (path.equals("light_autocannon") || path.equals("rotary_auto_cannon")
                || path.equals("autocannon") || path.equals("double_autocannon_slab_wing")
                || path.equals("vertical_double_autocannon_slab_wing")) {
            boolean wantSmall = !path.equals("autocannon");
            int cur = readAutocannonFromDrum(level, be.getBlockPos(), wantSmall);
            if (max < 0) max = wantSmall ? 200 : 75;
            return ammoString(abbr, cur, max);
        }

        // Many Warium/CrustyChunks blocks store ammo directly on the block entity as "Ammo".
        // Prefer that over inventory heuristics (e.g., rocket pods, countermeasures, minigun).
        {
            CompoundTag t = be.getPersistentData();
            if (t.contains("Ammo")) {
                int cur = readInt(t, "Ammo");
                if (max < 0) max = AMMO_CAP_OVERRIDE.getOrDefault(id, -1);
                if (max <= 0) {
                    return abbr + " " + cur + " RDY";
                }
                if (cur > max) cur = max;
                return ammoString(abbr, cur, max);
            }
        }

        // single payload items
        if (max == 1) {
            return abbr + " 1/1 RDY";
        }

        // generic inventory fallback (pods, CM, etc.)
        int cur = countItems(be);
        if (max < 0) {
            max = maxFromInventory(be);
        }
        if (max <= 0) {
            return abbr + " RDY";
        }
        if (cur > max) cur = max;
        return ammoString(abbr, cur, max);
    }

    private static int readAutocannonFromDrum(ServerLevel level, BlockPos cannonPos, boolean wantSmall) {
        int total = 0;
        for (Direction d : Direction.values()) {
            BlockPos p = cannonPos.relative(d);
            BlockState st = level.getBlockState(p);
            ResourceLocation bid = ForgeRegistries.BLOCKS.getKey(st.getBlock());
            if (bid == null || !bid.equals(AUTOCANNON_DRUM)) continue;
            BlockEntity drum = level.getBlockEntity(p);
            if (drum == null) continue;
            CompoundTag t = drum.getPersistentData();
            String ammoType = t.contains("AmmoType") ? t.getString("AmmoType") : "";
            String at = ammoType.toLowerCase(Locale.ROOT);
            boolean isSmall = at.contains("small");
            boolean isLarge = at.contains("large");
            if (wantSmall && !isSmall) continue;
            if (!wantSmall && !isLarge) continue;
            total += readInt(t, "Ammo");
        }
        return total;
    }

    private static String detectOrdinancePayload(ServerLevel level, BlockPos corePos) {
        BlockState coreState = level.getBlockState(corePos);
        Direction launchDir = getOrdinanceLaunchDirection(coreState);

        if (launchDir != null) {
            BlockPos headPos = corePos.relative(launchDir);
            ResourceLocation headId = ForgeRegistries.BLOCKS.getKey(level.getBlockState(headPos).getBlock());
            String direct = detectOrdinanceHeadId(level, corePos, headPos, headId, launchDir);
            if (direct != null) return direct;
        }

        // Fallback: old builds and some copied Warium blockstates can lack the expected
        // attach-face/horizontal-facing properties. Preserve the previous six-neighbor scan.
        for (Direction d : Direction.values()) {
            BlockPos p = corePos.relative(d);
            ResourceLocation bid = ForgeRegistries.BLOCKS.getKey(level.getBlockState(p).getBlock());
            String detected = detectOrdinanceHeadId(level, corePos, p, bid, d);
            if (detected != null) return detected;
        }
        return null;
    }

    private static String detectOrdinanceHeadId(ServerLevel level, BlockPos corePos, BlockPos headPos, ResourceLocation bid, Direction headDirection) {
        if (bid == null) return null;

        if ("wariumtactics".equals(bid.getNamespace())) {
            String path = bid.getPath();
            if ("ordinance_heavy_strike_warhead_block".equals(path)) return "TOW";
            if ("ordinance_mine_cluster_warhead_block".equals(path)) return "MCL";
            if ("tv_ordinance_nose_warhead_block".equals(path)) {
                ResourceLocation rearId = ForgeRegistries.BLOCKS.getKey(level.getBlockState(corePos.relative(headDirection.getOpposite())).getBlock());
                if (rearId != null && "crusty_chunks".equals(rearId.getNamespace())) {
                    if ("ordinance_thruster".equals(rearId.getPath())) return "TV-M";
                    if ("ordinance_fins".equals(rearId.getPath())) return "TV-B";
                }
                return "TV";
            }
        }

        if (!"crusty_chunks".equals(bid.getNamespace())) return null;
        String path = bid.getPath();
        // New seeker heads (Warium 1.2.7)
        if ("ordinance_sarh_seeker".equals(path)) return "SARH";
        if ("ordinance_ir_seeker_head".equals(path)) return "IR";
        if ("ordinance_heavy_warhead".equals(path)) return "HE";
        if ("ordinance_incendiary_warhead".equals(path)) return "FIR";
        if ("ordinance_kinetic_head".equals(path)) return "KIN";
        if ("ordinance_cluster_warhead".equals(path)) return "CLU";
        return null;
    }

    private static Direction getOrdinanceLaunchDirection(BlockState coreState) {
        if (coreState != null && coreState.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.ATTACH_FACE)
                && coreState.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING)) {
            var face = coreState.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.ATTACH_FACE);
            var horiz = coreState.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING);
            if (face == net.minecraft.world.level.block.state.properties.AttachFace.FLOOR) return Direction.UP;
            if (face == net.minecraft.world.level.block.state.properties.AttachFace.CEILING) return Direction.DOWN;
            return horiz;
        }
        return null;
    }

    private static boolean isGrenadeMode(CompoundTag tag) {
        // Definitive keys observed in HMG grenade-mode BE data
        if (tag.contains("GrenadeShellHE") || tag.contains("GrenadeShellLastFireTick")) return true;
        // Heuristic: Warium may store fire mode as a boolean or int; handle common patterns.
        if (tag.contains("GrenadeMode")) return tag.getBoolean("GrenadeMode");
        if (tag.contains("grenadeMode")) return tag.getBoolean("grenadeMode");
        if (tag.contains("Mode")) return tag.getInt("Mode") == 1;
        if (tag.contains("mode")) return tag.getInt("mode") == 1;
        if (tag.contains("FireMode")) return tag.getString("FireMode").toLowerCase(Locale.ROOT).contains("grenade");
        // fallback: any key containing 'grenade' set to true-ish
        for (String k : tag.getAllKeys()) {
            if (k.toLowerCase(Locale.ROOT).contains("grenade")) {
                try {
                    if (tag.getBoolean(k)) return true;
                } catch (Throwable ignored) {}
            }
        }
        return false;
    }

    private static int countItems(BlockEntity be) {
        return be.getCapability(ForgeCapabilities.ITEM_HANDLER).map(handler -> {
            int c = 0;
            for (int i = 0; i < handler.getSlots(); i++) {
                ItemStack s = handler.getStackInSlot(i);
                if (!s.isEmpty()) c += s.getCount();
            }
            return c;
        }).orElse(0);
    }

    private static int maxFromInventory(BlockEntity be) {
        return be.getCapability(ForgeCapabilities.ITEM_HANDLER).map(handler -> {
            int cap = 0;
            for (int i = 0; i < handler.getSlots(); i++) {
                cap += handler.getSlotLimit(i);
            }
            return cap;
        }).orElse(0);
    }

    private static int readInt(CompoundTag tag, String key) {
        try {
            if (tag.contains(key)) return (int) Math.floor(tag.getDouble(key));
        } catch (Throwable ignored) {}
        return 0;
    }

    private static int readWeaponChannel(CompoundTag tag) {
        int ch = 0;

        // Prefer the native weapon channel key(s). Do NOT use our old HUD mirror key here,
        // otherwise channel edits via the native GUI can appear “stuck”.
        try {
            if (tag.contains("Channel")) ch = (int) Math.floor(tag.getDouble("Channel"));
            else if (tag.contains("WeaponChannel")) ch = (int) Math.floor(tag.getDouble("WeaponChannel"));
        } catch (Throwable ignored) { }

        if (ch < 0) return 0;
        if (ch > 9) return 9;
        return ch;
    }

    private static String ammoString(String abbr, int cur, int max) {
        if (max <= 0) return abbr + " RDY";
        if (cur <= 0) return abbr + " 0/" + max + " EMPTY";
        return abbr + " " + cur + "/" + max + " RDY";
    }

    private static boolean matchesControl(CompoundTag tag, BlockPos control) {
        if (tag.contains("WeaponControlPos")) return BlockPos.of(tag.getLong("WeaponControlPos")).equals(control);
        if (tag.contains("ControlPos")) return BlockPos.of(tag.getLong("ControlPos")).equals(control);
        if (tag.contains("ControlX") && tag.contains("ControlY") && tag.contains("ControlZ")) {
            int cx = (int) Math.floor(tag.getDouble("ControlX"));
            int cy = (int) Math.floor(tag.getDouble("ControlY"));
            int cz = (int) Math.floor(tag.getDouble("ControlZ"));
            return cx == control.getX() && cy == control.getY() && cz == control.getZ();
        }
        return false;
    }

    private static int safeInt(CompoundTag tag, String key) {
        if (tag == null || key == null || !tag.contains(key)) return 0;
        try {
            return (int) Math.floor(tag.getDouble(key));
        } catch (Throwable ignored) {}
        try {
            return tag.getInt(key);
        } catch (Throwable ignored) {}
        return 0;
    }

}
