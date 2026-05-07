package com.grenadeMod.compat.rscamera;

import com.grenadeMod.compat.ValkyrienSkiesHelper;
import com.grenadeMod.compat.weapon.WeaponHudService;
import com.grenadeMod.grenadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;
import java.util.UUID;

/**
 * While a player is viewing an RS camera, drive any camera-linked weapons' aim from the camera look offsets.
 *
 * IMPORTANT:
 * - The camera's yaw/pitch offsets are relative to the CAMERA block's forward direction.
 * - Weapons consume yaw/pitch relative to the WEAPON block's forward direction.
 * - On VS ships, camera and weapon bases may be rotated into world space by the ship transform.
 *
 * The old implementation wrote the raw camera offsets directly into every linked weapon. That only works when
 * the weapon's local forward matches the camera's local forward. This replacement resolves both the camera and
 * each weapon into a common world-space basis, then converts the camera look vector back into each weapon's
 * local yaw/pitch. That keeps ground and VS-ship behavior aligned.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID)
public class RsCameraWeaponAimBridge {

    // Warium hard limits (degrees)
    public static final float LIM_YAW = 30.5f;
    public static final float LIM_PITCH_UP = 44.5f;
    public static final float LIM_PITCH_DOWN = -21.5f;

    private static final double DEG2RAD = Math.PI / 180.0;
    private static final double EPS = 1.0e-7;
    private static final double STRIKE_SPEAR_LASER_RANGE = 600.0;
    private static final ResourceLocation STRIKE_SPEAR_HARDPOINT_ID = new ResourceLocation("crusty_chunks", "strike_spear_missile_hardpoint");
    private static final ResourceLocation VS_WARIUM_STRIKE_SPEAR_HARDPOINT_ID = new ResourceLocation("valkyrien_warium", "strike_spear_missile_hardpoint");
    private static final ResourceLocation SPEAR_POD_ID = new ResourceLocation("crusty_chunks", "large_rocket_pod");
    private static final ResourceLocation VS_WARIUM_SPEAR_POD_ID = new ResourceLocation("valkyrien_warium", "large_rocket_pod");
    private static final ResourceLocation ORDINANCE_CORE_ID = new ResourceLocation("crusty_chunks", "ordinance_core");
    private static final ResourceLocation VS_WARIUM_ORDINANCE_CORE_ID = new ResourceLocation("valkyrien_warium", "ordinance_core");
    private static final ResourceLocation STRIKE_SPEAR_PROJECTILE_ID = new ResourceLocation("crusty_chunks", "strike_spear_projectile");
    private static final ResourceLocation STRIKE_SPEAR_MISSILE_PROJECTILE_ID = new ResourceLocation("crusty_chunks", "strike_spear_missile_projectile");
    private static final ResourceLocation WARIUM_STRIKE_SPEAR_PROJECTILE_ID = new ResourceLocation("warium", "strike_spear_projectile");
    private static final ResourceLocation WARIUM_STRIKE_SPEAR_MISSILE_PROJECTILE_ID = new ResourceLocation("warium", "strike_spear_missile_projectile");
    private static final ResourceLocation CRUSTY_ROCKET_PROJECTILE_ID = new ResourceLocation("crusty_chunks", "rocket");
    private static final ResourceLocation WARIUM_ROCKET_PROJECTILE_ID = new ResourceLocation("warium", "rocket");

    private record Basis(Vec3 forward, Vec3 right, Vec3 up) {}

    private RsCameraWeaponAimBridge() {}

    /**
     * True if the given weaponPos is camera-aim-linked AND the owning camera is currently being viewed.
     * Used by write-guards to prevent other systems from briefly zeroing Pitch/X/Z mid-tick.
     */
    public static boolean isWeaponCameraLocked(ServerLevel level, BlockPos weaponPos) {
        if (level == null || weaponPos == null) return false;
        try {
            RsCameraAimLinkSavedData links = RsCameraAimLinkSavedData.get(level);
            BlockPos cam = links.getCameraForWeapon(weaponPos);
            if (cam == null) return false;
            RsCameraBlockEntity rbe = getCameraBlockEntity(level, cam);
            if (rbe == null || !rbe.hasRemoteWeaponsComputerUpgrade()) return false;

            for (Map.Entry<java.util.UUID, RsCameraViewState.Entry> me : RsCameraViewState.getViewingEntries()) {
                RsCameraViewState.Entry e = me.getValue();
                if (e == null) continue;
                if (!e.cameraDim().equals(level.dimension())) continue;
                if (!e.cameraPos().equals(cam)) continue;
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }


    private static RsCameraBlockEntity getCameraBlockEntity(ServerLevel level, BlockPos cameraPos) {
        if (level == null || cameraPos == null) return null;
        return level.getBlockEntity(cameraPos) instanceof RsCameraBlockEntity rbe ? rbe : null;
    }

    public static void applyNeutral(ServerLevel level, BlockPos cameraPos) {
        applyAim(level, cameraPos, 0.0f, 0.0f);
    }

    public static void applyAim(ServerLevel level, BlockPos cameraPos, float yawOffsetDeg, float pitchOffsetDeg) {
        if (level == null || cameraPos == null) return;

        RsCameraBlockEntity cameraBe = getCameraBlockEntity(level, cameraPos);
        if (cameraBe == null || !cameraBe.hasRemoteWeaponsComputerUpgrade()) return;

        Direction cameraFacing = extractCameraFacing(level.getBlockState(cameraPos));
        Basis cameraBasis = makeBasis(level, cameraPos, cameraFacing);
        Vec3 lookWorld = computeLookWorld(cameraBasis, yawOffsetDeg, pitchOffsetDeg);

        RsCameraAimLinkSavedData links = RsCameraAimLinkSavedData.get(level);

        // Allow our own writes to Pitch/X/Z even if a guard is installed.
        boolean prev = RsCameraWeaponAimWriteGuard.enter();
        try {
            for (BlockPos weaponPos : links.getWeaponsForCamera(cameraPos)) {
                if (weaponPos == null) continue;

                BlockState state = level.getBlockState(weaponPos);
                ResourceLocation id = ForgeRegistries.BLOCKS.getKey(state.getBlock());
                if (id == null || !WeaponHudService.hasAbbrev(id)) {
                    // Keep mappings clean if block changed.
                    links.unlinkWeapon(weaponPos);
                    continue;
                }

                BlockEntity be = level.getBlockEntity(weaponPos);
                if (be == null) continue;

                Direction facing = extractFacing(state);
                if (facing.getAxis() == Direction.Axis.Y) facing = Direction.NORTH;

                Basis weaponBasis = makeBasis(level, weaponPos, facing);
                float relYaw = computeRelativeYaw(lookWorld, weaponBasis);
                float relPitch = computeRelativePitch(lookWorld, weaponBasis);

                double yawTan = Math.tan(relYaw * DEG2RAD);
                double pitchTan = Math.tan(relPitch * DEG2RAD);
                double sign = (facing == Direction.NORTH || facing == Direction.EAST) ? 1.0 : -1.0;

                var tag = be.getPersistentData();
                tag.putDouble("Pitch", pitchTan);
                if (facing.getStepX() == 0) {
                    tag.putDouble("X", yawTan * sign);
                    tag.putDouble("Z", 0.0);
                } else {
                    tag.putDouble("Z", yawTan * sign);
                    tag.putDouble("X", 0.0);
                }

                // Strike Spear guidance is stored on the projectile itself, not just the launcher.
                // For camera-linked strike launchers, populate any freshly spawned nearby Strike Spear
                // projectile from the current camera view without replacing the normal Warium fire procedure.
                if (cameraBe.hasLaserDesignatorUpgrade() && isLaserGuidedWeapon(id)) {
                    writeLaserGuidanceToLauncherAndNearbyProjectiles(level, cameraPos, weaponPos, facing, lookWorld, id);
                }

                be.setChanged();
                try {
                    level.sendBlockUpdated(weaponPos, state, state, 3);
                } catch (Throwable ignored) {}
            }
        } finally {
            RsCameraWeaponAimWriteGuard.exit(prev);
        }
    }

    public static Vec3 computeLookWorldFromCamera(ServerLevel level, BlockPos cameraPos, float yawOffsetDeg, float pitchOffsetDeg) {
        if (level == null || cameraPos == null) return new Vec3(0.0, 0.0, 1.0);
        Direction cameraFacing = extractCameraFacing(level.getBlockState(cameraPos));
        Basis cameraBasis = makeBasis(level, cameraPos, cameraFacing);
        return computeLookWorld(cameraBasis, yawOffsetDeg, pitchOffsetDeg);
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.START && e.phase != TickEvent.Phase.END) return;

        MinecraftServer server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;

        for (Map.Entry<UUID, RsCameraViewState.Entry> me : RsCameraViewState.getViewingEntries()) {
            UUID playerId = me.getKey();
            RsCameraViewState.Entry entry = me.getValue();
            if (entry == null) continue;

            ServerLevel level = server.getLevel(entry.cameraDim());
            if (level == null) continue;

            float yawOff = RsCameraAimState.getYaw(playerId);
            float pitchOff = RsCameraAimState.getPitch(playerId);

            applyAim(level, entry.cameraPos(), yawOff, pitchOff);
        }
    }

    private static Vec3 toWorld(ServerLevel level, Vec3 pos) {
        if (level == null || pos == null) return pos;
        try {
            if (ModList.get().isLoaded("valkyrienskies")) {
                return ValkyrienSkiesHelper.toWorldCoordinates(level, pos);
            }
        } catch (Throwable ignored) {}
        return pos;
    }

    private static Vec3 normalizeOr(Vec3 v, Vec3 fallback) {
        if (v == null) return fallback;
        double len2 = v.lengthSqr();
        if (len2 <= EPS) return fallback;
        return v.scale(1.0 / Math.sqrt(len2));
    }

    private static Basis makeBasis(ServerLevel level, BlockPos pos, Direction facing) {
        if (facing == null) facing = Direction.NORTH;

        Vec3 centerSY = Vec3.atCenterOf(pos);
        Vec3 fwdSY = centerSY.add(facing.getStepX(), facing.getStepY(), facing.getStepZ());
        Vec3 upSY = centerSY.add(0.0, 1.0, 0.0);

        Vec3 centerW = toWorld(level, centerSY);
        Vec3 fwdW = toWorld(level, fwdSY);
        Vec3 upW = toWorld(level, upSY);

        Vec3 forward = normalizeOr(fwdW.subtract(centerW), new Vec3(facing.getStepX(), facing.getStepY(), facing.getStepZ()));
        Vec3 up = normalizeOr(upW.subtract(centerW), new Vec3(0.0, 1.0, 0.0));
        Vec3 right = normalizeOr(up.cross(forward), fallbackRight(facing));
        Vec3 correctedUp = normalizeOr(forward.cross(right), up);
        return new Basis(forward, right, correctedUp);
    }

    private static Vec3 fallbackRight(Direction facing) {
        return switch (facing) {
            case NORTH -> new Vec3(1.0, 0.0, 0.0);
            case SOUTH -> new Vec3(-1.0, 0.0, 0.0);
            case EAST -> new Vec3(0.0, 0.0, 1.0);
            case WEST -> new Vec3(0.0, 0.0, -1.0);
            default -> new Vec3(1.0, 0.0, 0.0);
        };
    }

    private static Vec3 computeLookWorld(Basis cameraBasis, float yawOffsetDeg, float pitchOffsetDeg) {
        float yawDeg = Mth.clamp(yawOffsetDeg, -90.0f, 90.0f);
        float pitchDeg = Mth.clamp(pitchOffsetDeg, -90.0f, 90.0f);

        double yawRad = yawDeg * DEG2RAD;
        double pitchRad = pitchDeg * DEG2RAD;
        double cosPitch = Math.cos(pitchRad);

        Vec3 look = cameraBasis.forward().scale(Math.cos(yawRad) * cosPitch)
                .add(cameraBasis.right().scale(Math.sin(yawRad) * cosPitch))
                .add(cameraBasis.up().scale(Math.sin(pitchRad)));

        return normalizeOr(look, cameraBasis.forward());
    }

    private static float computeRelativeYaw(Vec3 lookWorld, Basis weaponBasis) {
        double f = lookWorld.dot(weaponBasis.forward());
        double r = lookWorld.dot(weaponBasis.right());
        float deg = (float) Math.toDegrees(Math.atan2(r, f));
        return Mth.clamp(Mth.wrapDegrees(deg), -LIM_YAW, LIM_YAW);
    }

    private static float computeRelativePitch(Vec3 lookWorld, Basis weaponBasis) {
        double f = lookWorld.dot(weaponBasis.forward());
        double r = lookWorld.dot(weaponBasis.right());
        double u = lookWorld.dot(weaponBasis.up());
        double horiz = Math.sqrt(f * f + r * r);
        float deg = (float) Math.toDegrees(Math.atan2(u, horiz));
        return Mth.clamp(deg, LIM_PITCH_DOWN, LIM_PITCH_UP);
    }

    private static boolean isStrikeSpearLauncher(ResourceLocation id) {
        return STRIKE_SPEAR_HARDPOINT_ID.equals(id)
                || VS_WARIUM_STRIKE_SPEAR_HARDPOINT_ID.equals(id)
                || SPEAR_POD_ID.equals(id)
                || VS_WARIUM_SPEAR_POD_ID.equals(id);
    }

    private static boolean isLaserGuidedWeapon(ResourceLocation id) {
        return isStrikeSpearLauncher(id) || ORDINANCE_CORE_ID.equals(id) || VS_WARIUM_ORDINANCE_CORE_ID.equals(id);
    }

    private static void writeLaserGuidanceToLauncherAndNearbyProjectiles(ServerLevel level, BlockPos cameraPos, BlockPos weaponPos, Direction facing, Vec3 lookWorld, ResourceLocation weaponId) {
        if (level == null || cameraPos == null || weaponPos == null || facing == null || lookWorld == null) return;

        Vec3 startWorld = resolveCameraViewOrigin(level, cameraPos);
        Vec3 dirWorld = normalizeOr(lookWorld, new Vec3(0.0, 0.0, 1.0));
        Vec3 endWorld = startWorld.add(dirWorld.scale(STRIKE_SPEAR_LASER_RANGE));

        // Warium's stock StrikeSpearFlightProcedure does NOT read LaserStart*/LaserEnd* from the projectile.
        // It reads LX/LY/LZ from the projectile, then reads LaserStart*/LaserEnd* from that launcher/core block entity.
        // Keep the launcher/core BE continuously populated while the RS camera is driving this weapon.
        try {
            BlockEntity launcherBe = level.getBlockEntity(weaponPos);
            if (launcherBe != null) {
                writeLaserGuidanceTag(launcherBe.getPersistentData(), startWorld, endWorld, weaponPos);
                launcherBe.setChanged();
                BlockState launcherState = level.getBlockState(weaponPos);
                level.sendBlockUpdated(weaponPos, launcherState, launcherState, 3);
            }
        } catch (Throwable ignored) {}

        Vec3 muzzle = resolveLauncherMuzzleWorld(level, weaponPos, facing);
        AABB box = new AABB(muzzle, muzzle).inflate(3.5D);
        for (Entity entity : level.getEntitiesOfClass(Entity.class, box, e -> e != null && isLaserGuidedProjectile(e, weaponId))) {
            try {
                writeLaserGuidanceTag(entity.getPersistentData(), startWorld, endWorld, weaponPos);
            } catch (Throwable ignored) {}
        }
    }

    private static void writeLaserGuidanceTag(net.minecraft.nbt.CompoundTag tag, Vec3 startWorld, Vec3 endWorld, BlockPos weaponPos) {
        if (tag == null || startWorld == null || endWorld == null || weaponPos == null) return;
        tag.putDouble("LaserStartX", startWorld.x);
        tag.putDouble("LaserStartY", startWorld.y);
        tag.putDouble("LaserStartZ", startWorld.z);
        tag.putDouble("LaserEndX", endWorld.x);
        tag.putDouble("LaserEndY", endWorld.y);
        tag.putDouble("LaserEndZ", endWorld.z);
        tag.putDouble("LX", weaponPos.getX());
        tag.putDouble("LY", weaponPos.getY());
        tag.putDouble("LZ", weaponPos.getZ());
    }

    private static boolean isStrikeSpearProjectile(Entity entity) {
        try {
            ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
            return STRIKE_SPEAR_PROJECTILE_ID.equals(id)
                    || STRIKE_SPEAR_MISSILE_PROJECTILE_ID.equals(id)
                    || WARIUM_STRIKE_SPEAR_PROJECTILE_ID.equals(id)
                    || WARIUM_STRIKE_SPEAR_MISSILE_PROJECTILE_ID.equals(id);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isOrdinanceRocketProjectile(Entity entity) {
        try {
            ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
            return CRUSTY_ROCKET_PROJECTILE_ID.equals(id) || WARIUM_ROCKET_PROJECTILE_ID.equals(id);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isLaserGuidedProjectile(Entity entity, ResourceLocation weaponId) {
        if (isStrikeSpearLauncher(weaponId)) return isStrikeSpearProjectile(entity);
        if (ORDINANCE_CORE_ID.equals(weaponId) || VS_WARIUM_ORDINANCE_CORE_ID.equals(weaponId)) return isOrdinanceRocketProjectile(entity);
        return false;
    }

    private static Vec3 resolveLauncherMuzzleWorld(ServerLevel level, BlockPos weaponPos, Direction facing) {
        Vec3 centerSY = Vec3.atCenterOf(weaponPos);
        Vec3 muzzleSY = centerSY.add(facing.getStepX() * 2.0, 0.0, facing.getStepZ() * 2.0);
        return toWorld(level, muzzleSY);
    }

    private static Vec3 resolveCameraViewOrigin(ServerLevel level, BlockPos cameraPos) {
        if (level == null || cameraPos == null) return Vec3.ZERO;
        try {
            BlockEntity be = level.getBlockEntity(cameraPos);
            if (be instanceof RsCameraBlockEntity rbe) {
                RsRemoteCameraEntity cam = rbe.getCameraEntity(level);
                if (cam != null) {
                    return cam.position();
                }
            }
        } catch (Throwable ignored) {}
        return toWorld(level, Vec3.atCenterOf(cameraPos));
    }

    private static Direction extractCameraFacing(BlockState state) {
        if (state == null) return Direction.NORTH;
        try {
            if (state.hasProperty(RsCameraBlock.FACING)) {
                return state.getValue(RsCameraBlock.FACING);
            }
        } catch (Throwable ignored) {}
        return Direction.NORTH;
    }

    private static Direction extractFacing(BlockState state) {
        if (state == null) return Direction.NORTH;

        try {
            if (state.hasProperty(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING)) {
                return state.getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);
            }
        } catch (Throwable ignored) {}

        try {
            if (state.hasProperty(net.minecraft.world.level.block.DirectionalBlock.FACING)) {
                return state.getValue(net.minecraft.world.level.block.DirectionalBlock.FACING);
            }
        } catch (Throwable ignored) {}

        try {
            for (var p : state.getProperties()) {
                if (p instanceof net.minecraft.world.level.block.state.properties.DirectionProperty dp) {
                    boolean horizontalOnly = true;
                    for (Direction v : dp.getPossibleValues()) {
                        if (v.getAxis() == Direction.Axis.Y) {
                            horizontalOnly = false;
                            break;
                        }
                    }
                    if (!horizontalOnly) continue;
                    Direction d = state.getValue(dp);
                    if (d != null) return d;
                }
            }
        } catch (Throwable ignored) {}

        return Direction.NORTH;
    }
}
