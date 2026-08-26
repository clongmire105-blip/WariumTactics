package com.grenadeMod.compat.laserdesignator;

import com.grenadeMod.compat.StrikeWarheadContent;
import com.grenadeMod.compat.weapon.WeaponHudLinkSavedData;
import com.grenadeMod.compat.rscamera.RsCameraBlockEntity;
import com.grenadeMod.compat.rscamera.RsCameraViewState;
import com.grenadeMod.compat.rscamera.RsCameraLinkSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.mod.api.ValkyrienSkies;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Server-side bridge between maintained handheld laser-designator locks and linked strike-ordnance weapons.
 */
public final class LaserDesignationWeaponSupport {
    private LaserDesignationWeaponSupport() {}

    public static final String NBT_TOP_ATTACK = "WT_LaserTopAttack";
    public static final String NBT_TARGET_SHIP = "WT_LaserTargetShipId";
    public static final String NBT_TARGET_X = "WT_LaserTargetX";
    public static final String NBT_TARGET_Y = "WT_LaserTargetY";
    public static final String NBT_TARGET_Z = "WT_LaserTargetZ";
    public static final String NBT_DESIGNATOR = "WT_LaserDesignator";
    public static final String NBT_FREQUENCY = "WT_LaserFrequencyHz";
    public static final String NBT_APEX_REACHED = "WT_LaserApexReached";
    public static final String NBT_LAUNCH_TICK = "WT_LaserLaunchTick";

    private static final ResourceLocation ORDINANCE_CORE = new ResourceLocation("crusty_chunks", "ordinance_core");
    private static final ResourceLocation ORDINANCE_THRUSTER = new ResourceLocation("crusty_chunks", "ordinance_thruster");

    public static boolean hasLinkedHeavyStrikeOrdnance(ServerLevel level, BlockPos controlPos, int channel) {
        if (level == null || controlPos == null) return false;
        try {
            WeaponHudLinkSavedData data = WeaponHudLinkSavedData.get(level);
            Set<BlockPos> linked = data.getLinkedWeapons(controlPos, clampChannel(channel));
            for (BlockPos weaponPos : linked) {
                if (isLoadedHeavyStrikeOrdnance(level, weaponPos)) return true;
            }

            // If the explicit link exists on a different channel, still allow passive HUD awareness.
            // Firing selection remains channel-based through the seat/control system.
            for (BlockPos weaponPos : data.getLinkedWeaponsAnyChannel(controlPos)) {
                if (isLoadedHeavyStrikeOrdnance(level, weaponPos)) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static List<LaserTargetHudSnapshot> buildHudTargets(ServerLevel level, BlockPos controlPos, int channel, int selectedSlot) {
        if (!hasLinkedHeavyStrikeOrdnance(level, controlPos, channel)) return List.of();
        return buildTargets(level, controlPos, selectedSlot);
    }

    public static LaserDesignation selectLaunchTarget(ServerLevel level, BlockPos launcherPos, int selectedSlot) {
        return selectLaunchTarget(level, launcherPos, selectedSlot, null);
    }

    public static LaserDesignation selectLaunchTarget(ServerLevel level, BlockPos launcherPos, int selectedSlot,
                                                       net.minecraft.server.level.ServerPlayer controller) {
        if (level == null || launcherPos == null) return null;
        if (controller != null) {
            LaserDesignation slave = LaserDesignationServerEvents.getActiveSlaveDesignation(controller);
            if (slave != null) return slave;
        }
        BlockPos controlPos = resolveControlForWeapon(level, launcherPos);
        if (controlPos == null) return null;

        int receiverFrequency = viewingCameraFrequency(controller);
        List<LaserDesignation> designations = activeDesignationsForControl(level, controlPos, receiverFrequency);
        if (designations.isEmpty()) return null;
        int idx = selectedIndex(selectedSlot, designations.size());
        return designations.get(idx);
    }

    public static BlockPos resolveControlForWeapon(ServerLevel level, BlockPos weaponPos) {
        if (level == null || weaponPos == null) return null;

        BlockEntity be = level.getBlockEntity(weaponPos);
        BlockPos fromTag = be == null ? null : readControlPos(be.getPersistentData());
        if (fromTag != null) return fromTag;

        try {
            WeaponHudLinkSavedData data = WeaponHudLinkSavedData.get(level);
            for (Map.Entry<BlockPos, Map<Integer, Set<BlockPos>>> controlEntry : data.getLinksView().entrySet()) {
                for (Set<BlockPos> weapons : controlEntry.getValue().values()) {
                    if (weapons != null && weapons.contains(weaponPos)) {
                        return controlEntry.getKey();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static int readSelectedTargetSlot(Entity vehicle) {
        try {
            if (vehicle instanceof net.mcreator.valkyrienwarium.entity.SeatEntityEntity seat) {
                return Math.max(0, seat.getEntityData().get(net.mcreator.valkyrienwarium.entity.SeatEntityEntity.DATA_SelectedTarget));
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    public static boolean isLoadedHeavyStrikeOrdnance(ServerLevel level, BlockPos corePos) {
        if (level == null || corePos == null || !level.isLoaded(corePos)) return false;
        BlockState core = level.getBlockState(corePos);
        ResourceLocation coreId = ForgeRegistries.BLOCKS.getKey(core.getBlock());
        if (!ORDINANCE_CORE.equals(coreId)) return false;

        Direction launchDir = getOrdinanceLaunchDirection(core);
        BlockPos headPos = corePos.relative(launchDir);
        BlockPos rearPos = corePos.relative(launchDir.getOpposite());
        if (level.getBlockState(headPos).getBlock() != StrikeWarheadContent.ORDINANCE_HEAVY_STRIKE_WARHEAD_BLOCK.get()) return false;

        ResourceLocation rearId = ForgeRegistries.BLOCKS.getKey(level.getBlockState(rearPos).getBlock());
        return ORDINANCE_THRUSTER.equals(rearId);
    }

    public static Vec3 latestTargetPosition(ServerLevel level, long shipId, Vec3 fallback) {
        return latestTargetPosition(level, shipId, null, fallback);
    }

    public static Vec3 latestTargetPosition(ServerLevel level, long shipId, UUID designatorPlayer, Vec3 fallback) {
        return latestTargetPosition(level, shipId, designatorPlayer, 0, fallback);
    }

    public static Vec3 latestTargetPosition(ServerLevel level, long shipId, UUID designatorPlayer,
                                             int frequency, Vec3 fallback) {
        if (level == null) return fallback;
        LaserDesignation designation = findLiveDesignation(level, shipId, designatorPlayer, frequency);
        return designation == null || designation.targetPosition() == null ? fallback : designation.targetPosition();
    }

    /**
     * Resolves the actively maintained paint that belongs to a launched weapon. A missile with a
     * designator UUID deliberately follows only that operator's record: another player's paint on
     * the same ship must not silently keep a lost lock alive. FOLLOW mode remains live because its
     * record is refreshed in place with the new point each camera scan.
     */
    public static LaserDesignation findLiveDesignation(ServerLevel level, long shipId, UUID designatorPlayer,
                                                        int frequency) {
        if (level == null) return null;
        long now = level.getGameTime();
        int channel = frequency > 0 ? LaserFrequency.sanitize(frequency) : 0;
        LaserDesignation newest = null;

        for (LaserDesignation designation : LaserDesignationService.getAllFreshForDimension(level.dimension(), now)) {
            if (designation == null || designation.targetPosition() == null) continue;
            if (designatorPlayer != null && !designatorPlayer.equals(designation.designatorPlayer())) continue;
            if (designatorPlayer == null && shipId != Long.MIN_VALUE && designation.targetShipId() != shipId) continue;
            if (designatorPlayer == null && shipId == Long.MIN_VALUE) continue;
            if (channel > 0 && designation.frequencyHz() != channel) continue;
            if (newest == null || designation.lastSeenTick() > newest.lastSeenTick()) {
                newest = designation;
            }
        }
        return newest;
    }

    private static List<LaserTargetHudSnapshot> buildTargets(ServerLevel level, BlockPos controlPos, int selectedSlot) {
        List<LaserDesignation> designations = activeDesignationsForControl(level, controlPos);
        if (designations.isEmpty()) return List.of();

        Vec3 origin = worldCenter(level, controlPos);
        int selectedIndex = selectedIndex(selectedSlot, designations.size());
        List<LaserTargetHudSnapshot> out = new ArrayList<>();
        for (int i = 0; i < designations.size() && i < LaserTargetHudSnapshot.MAX_TARGETS; i++) {
            LaserDesignation d = designations.get(i);
            Vec3 target = d.targetPosition();
            if (target == null) continue;
            Vec3 rel = target.subtract(origin);
            out.add(new LaserTargetHudSnapshot(
                    i + 1,
                    d.targetShipId(),
                    target.x, target.y, target.z,
                    rel.x, rel.y, rel.z,
                    rel.length(),
                    i == selectedIndex
            ));
        }
        return out;
    }

    private static List<LaserDesignation> activeDesignationsForControl(ServerLevel level, BlockPos controlPos) {
        return activeDesignationsForControl(level, controlPos, receiverFrequencyForControl(level, controlPos));
    }

    private static List<LaserDesignation> activeDesignationsForControl(ServerLevel level, BlockPos controlPos, int receiverFrequency) {
        if (level == null || controlPos == null) return List.of();
        long now = level.getGameTime();
        long ownShip = resolveShipIdAtBlock(level, controlPos);
        Vec3 origin = worldCenter(level, controlPos);

        List<LaserDesignation> out = new ArrayList<>();
        for (LaserDesignation d : LaserDesignationService.getAllFreshForDimension(level.dimension(), now)) {
            if (d == null || d.targetPosition() == null) continue;
            if (ownShip != Long.MIN_VALUE && d.targetShipId() == ownShip) continue;
            if (d.infantryPaint() && receiverFrequency != Integer.MIN_VALUE
                    && d.frequencyHz() != LaserFrequency.sanitize(receiverFrequency)) continue;
            out.add(d);
        }
        out.sort(Comparator.comparingDouble(d -> d.targetPosition().distanceToSqr(origin)));
        return out;
    }

    private static int viewingCameraFrequency(net.minecraft.server.level.ServerPlayer player) {
        if (player == null) return Integer.MIN_VALUE;
        RsCameraViewState.Entry view = RsCameraViewState.get(player);
        if (view == null) return Integer.MIN_VALUE;
        ServerLevel level = player.server.getLevel(view.cameraDim());
        if (level != null && level.getBlockEntity(view.cameraPos()) instanceof RsCameraBlockEntity camera) {
            return camera.getLaserFrequency();
        }
        return Integer.MIN_VALUE;
    }

    private static int receiverFrequencyForControl(ServerLevel level, BlockPos controlPos) {
        if (level == null || controlPos == null) return Integer.MIN_VALUE;
        try {
            for (BlockPos cameraPos : RsCameraLinkSavedData.get(level).getLinkedCameras(controlPos)) {
                if (level.getBlockEntity(cameraPos) instanceof RsCameraBlockEntity camera
                        && camera.hasLaserDesignatorUpgrade()) {
                    return camera.getLaserFrequency();
                }
            }
        } catch (Throwable ignored) {
        }
        return Integer.MIN_VALUE;
    }

    private static int selectedIndex(int selectedSlot, int size) {
        if (size <= 0) return 0;
        if (selectedSlot <= 0) return 0;
        return Math.floorMod(selectedSlot - 1, size);
    }

    private static int clampChannel(int ch) {
        if (ch < 0) return 0;
        if (ch > 9) return 9;
        return ch;
    }

    private static BlockPos readControlPos(CompoundTag tag) {
        if (tag == null) return null;
        if (tag.contains("WeaponControlPos")) return BlockPos.of(tag.getLong("WeaponControlPos"));
        if (tag.contains("ControlPos")) return BlockPos.of(tag.getLong("ControlPos"));
        if (tag.contains("ControlX") && tag.contains("ControlY") && tag.contains("ControlZ")) {
            int x = (int) Math.floor(tag.getDouble("ControlX"));
            int y = (int) Math.floor(tag.getDouble("ControlY"));
            int z = (int) Math.floor(tag.getDouble("ControlZ"));
            return new BlockPos(x, y, z);
        }
        return null;
    }

    private static Direction getOrdinanceLaunchDirection(BlockState coreState) {
        if (coreState != null && coreState.hasProperty(BlockStateProperties.ATTACH_FACE) && coreState.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            AttachFace face = coreState.getValue(BlockStateProperties.ATTACH_FACE);
            Direction horiz = coreState.getValue(BlockStateProperties.HORIZONTAL_FACING);
            if (face == AttachFace.FLOOR) return Direction.UP;
            if (face == AttachFace.CEILING) return Direction.DOWN;
            return horiz;
        }
        return Direction.UP;
    }

    private static long resolveShipIdAtBlock(ServerLevel level, BlockPos pos) {
        try {
            Ship ship = ValkyrienSkies.getShipManagingBlock(level, pos);
            return ship == null ? Long.MIN_VALUE : ship.getId();
        } catch (Throwable ignored) {
            return Long.MIN_VALUE;
        }
    }

    private static Vec3 worldCenter(ServerLevel level, BlockPos pos) {
        Vec3 local = Vec3.atCenterOf(pos);
        try {
            return ValkyrienSkies.positionToWorld(level, local);
        } catch (Throwable ignored) {
            return local;
        }
    }
}
