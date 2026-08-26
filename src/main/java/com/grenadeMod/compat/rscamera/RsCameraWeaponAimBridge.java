package com.grenadeMod.compat.rscamera;

import com.grenadeMod.compat.ValkyrienSkiesHelper;
import com.grenadeMod.compat.laserdesignator.LaserDesignation;
import com.grenadeMod.compat.laserdesignator.LaserDesignationServerEvents;
import com.grenadeMod.compat.laserdesignator.LaserDesignationWeaponSupport;
import com.grenadeMod.compat.weapon.WeaponHudService;
import com.grenadeMod.grenadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.mcreator.crustychunks.entity.StrikeSpearProjectileEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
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

    // Remote-weapons-computer limits only. Camera view and normal Warium aimers keep their own limits.
    public static final float CAMERA_WEAPON_YAW_LIMIT = 60.0f;
    public static final float CAMERA_WEAPON_PITCH_UP_LIMIT = 44.5f;
    public static final float CAMERA_WEAPON_PITCH_DOWN_LIMIT = -44.5f;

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
    private static final String NBT_CAMERA_LASER_RAY = "WT_CameraLaserRay";
    private static final String NBT_GUIDED = "WT_Guided";
    private static final String NBT_CONTROLLER = "WT_Controller";
    private static final String NBT_CAMERA_AIM_X = "WT_CameraAimX";
    private static final String NBT_CAMERA_AIM_Y = "WT_CameraAimY";
    private static final String NBT_CAMERA_AIM_Z = "WT_CameraAimZ";

    private record Basis(Vec3 forward, Vec3 right, Vec3 up) {}
    private record CameraPaint(ServerPlayer controller, LaserDesignation designation) {}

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

        applyLookWorld(level, cameraPos, cameraBe, lookWorld);
    }

    /**
     * Drives linked weapons from the exact camera entity pose sent by the client.
     * The pose is camera-ship-local for a VS camera and world-local otherwise.
     */
    public static void applyCameraPoseAim(ServerLevel level, BlockPos cameraPos,
                                          float cameraYawDeg, float cameraPitchDeg) {
        if (level == null || cameraPos == null) return;
        if (!Float.isFinite(cameraYawDeg) || !Float.isFinite(cameraPitchDeg)) return;

        RsCameraBlockEntity cameraBe = getCameraBlockEntity(level, cameraPos);
        if (cameraBe == null || !cameraBe.hasRemoteWeaponsComputerUpgrade()) return;

        Vec3 localLook = Vec3.directionFromRotation(
                Mth.clamp(cameraPitchDeg, -90.0f, 90.0f),
                Mth.wrapDegrees(cameraYawDeg));
        Vec3 lookWorld = normalizeOr(toWorldDirectionExact(level, cameraPos, localLook), localLook);
        applyLookWorld(level, cameraPos, cameraBe, lookWorld);
    }

    private static void applyLookWorld(ServerLevel level, BlockPos cameraPos,
                                       RsCameraBlockEntity cameraBe, Vec3 lookWorld) {
        if (lookWorld == null || lookWorld.lengthSqr() <= EPS) return;

        RsCameraAimLinkSavedData links = RsCameraAimLinkSavedData.get(level);
        CameraPaint cameraPaint = cameraBe.hasLaserDesignatorUpgrade()
                ? findActiveCameraPaint(level, cameraPos, cameraBe)
                : null;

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
                // Warium stores aim as tangent offsets from the block's local facing.
                // A normalized world direction is rejected by its firing procedures at wider yaw angles.
                Vec3 localYawOffset = fallbackRight(facing).scale(yawTan);
                Vec3 cameraProjectileDirection = computeLocalProjectileDirection(facing, relYaw, relPitch);

                var tag = be.getPersistentData();
                tag.putDouble("Pitch", pitchTan);
                tag.putDouble("X", localYawOffset.x);
                tag.putDouble("Z", localYawOffset.z);
                tag.putDouble(NBT_CAMERA_AIM_X, cameraProjectileDirection.x);
                tag.putDouble(NBT_CAMERA_AIM_Y, cameraProjectileDirection.y);
                tag.putDouble(NBT_CAMERA_AIM_Z, cameraProjectileDirection.z);

                // Strike Spear guidance is stored on the projectile itself, not just the launcher.
                // For camera-linked strike launchers, populate any freshly spawned nearby Strike Spear
                // projectile from the current camera view without replacing the normal Warium fire procedure.
                if (cameraBe.hasLaserDesignatorUpgrade() && isLaserGuidedWeapon(id)) {
                    writeLaserGuidanceToLauncherAndNearbyProjectiles(
                            level, cameraPos, weaponPos, facing, lookWorld, id, cameraPaint);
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
        if (e.phase != TickEvent.Phase.END) return;

        MinecraftServer server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;

        for (Map.Entry<UUID, RsCameraViewState.Entry> me : RsCameraViewState.getViewingEntries()) {
            UUID playerId = me.getKey();
            RsCameraViewState.Entry entry = me.getValue();
            if (entry == null) continue;

            ServerLevel level = server.getLevel(entry.cameraDim());
            if (level == null) continue;

            if (RsCameraAimState.hasCameraPose(playerId)) {
                applyCameraPoseAim(level, entry.cameraPos(),
                        RsCameraAimState.getCameraYaw(playerId),
                        RsCameraAimState.getCameraPitch(playerId));
            } else {
                applyAim(level, entry.cameraPos(),
                        RsCameraAimState.getYaw(playerId),
                        RsCameraAimState.getPitch(playerId));
            }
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

    private static Vec3 toWorld(ServerLevel level, BlockPos anchorPos, Vec3 pos) {
        if (level == null || anchorPos == null || pos == null) return pos;
        try {
            if (ModList.get().isLoaded("valkyrienskies")) {
                return ValkyrienSkiesHelper.toWorldCoordinates(level, anchorPos, pos);
            }
        } catch (Throwable ignored) {}
        return pos;
    }

    private static Vec3 toWorldDirection(ServerLevel level, BlockPos anchorPos, Vec3 localDirection) {
        if (level == null || anchorPos == null || localDirection == null) return localDirection;
        try {
            if (ModList.get().isLoaded("valkyrienskies")) {
                Vec3 transformed = ValkyrienSkiesHelper.toWorldDirection(level, anchorPos, localDirection);
                if (transformed != null && transformed.lengthSqr() > EPS) return transformed;
            }
        } catch (Throwable ignored) {}
        return localDirection;
    }

    private static Vec3 toWorldDirectionExact(ServerLevel level, BlockPos anchorPos, Vec3 localDirection) {
        if (level == null || anchorPos == null || localDirection == null) return localDirection;
        try {
            if (ModList.get().isLoaded("valkyrienskies")) {
                Vec3 transformed = ValkyrienSkiesHelper.toWorldDirectionExact(level, anchorPos, localDirection);
                if (transformed != null && transformed.lengthSqr() > EPS) return transformed;
            }
        } catch (Throwable ignored) {}
        return localDirection;
    }

    private static Vec3 normalizeOr(Vec3 v, Vec3 fallback) {
        if (v == null) return fallback;
        double len2 = v.lengthSqr();
        if (len2 <= EPS) return fallback;
        return v.scale(1.0 / Math.sqrt(len2));
    }

    private static Basis makeBasis(ServerLevel level, BlockPos pos, Direction facing) {
        if (facing == null) facing = Direction.NORTH;

        Vec3 localForward = new Vec3(facing.getStepX(), facing.getStepY(), facing.getStepZ());
        Vec3 forward = normalizeOr(toWorldDirectionExact(level, pos, localForward), localForward);
        Vec3 up = normalizeOr(toWorldDirectionExact(level, pos, new Vec3(0.0, 1.0, 0.0)), new Vec3(0.0, 1.0, 0.0));
        Vec3 right = normalizeOr(forward.cross(up), fallbackRight(facing));
        Vec3 correctedUp = normalizeOr(right.cross(forward), up);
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

    /**
     * Returns the launch direction for a Warium projectile while its weapon is
     * actively driven by a remote weapons computer. Warium's native fire
     * procedures validate tangent-form X/Z values against a one-block range;
     * that validation becomes discontinuous at 45 degrees and can replace a
     * valid wide-angle aim with the barrel's straight-ahead vector.
     */
    public static Vec3 resolveCameraProjectileDirection(LevelAccessor level,
                                                        double x, double y, double z,
                                                        double originalX, double originalY,
                                                        double originalZ) {
        Vec3 original = new Vec3(originalX, originalY, originalZ);
        if (!(level instanceof ServerLevel serverLevel)) return original;

        BlockPos weaponPos = BlockPos.containing(x, y, z);
        if (!isWeaponCameraLocked(serverLevel, weaponPos)) return original;

        BlockEntity weapon = serverLevel.getBlockEntity(weaponPos);
        if (weapon == null) return original;

        var tag = weapon.getPersistentData();
        if (!tag.contains(NBT_CAMERA_AIM_X)
                || !tag.contains(NBT_CAMERA_AIM_Y)
                || !tag.contains(NBT_CAMERA_AIM_Z)) {
            return original;
        }

        double aimX = tag.getDouble(NBT_CAMERA_AIM_X);
        double aimY = tag.getDouble(NBT_CAMERA_AIM_Y);
        double aimZ = tag.getDouble(NBT_CAMERA_AIM_Z);
        if (!Double.isFinite(aimX) || !Double.isFinite(aimY) || !Double.isFinite(aimZ)) {
            return original;
        }

        Vec3 cameraAim = new Vec3(aimX, aimY, aimZ);
        return normalizeOr(cameraAim, original);
    }

    private static Vec3 computeLocalProjectileDirection(Direction facing, float yawDeg, float pitchDeg) {
        Direction horizontalFacing = facing == null || facing.getAxis() == Direction.Axis.Y
                ? Direction.NORTH
                : facing;
        float clampedYaw = Mth.clamp(
                Mth.wrapDegrees(yawDeg),
                -CAMERA_WEAPON_YAW_LIMIT,
                CAMERA_WEAPON_YAW_LIMIT);
        float clampedPitch = Mth.clamp(
                pitchDeg,
                CAMERA_WEAPON_PITCH_DOWN_LIMIT,
                CAMERA_WEAPON_PITCH_UP_LIMIT);

        double yawRad = clampedYaw * DEG2RAD;
        double pitchRad = clampedPitch * DEG2RAD;
        double cosPitch = Math.cos(pitchRad);
        Vec3 forward = new Vec3(
                horizontalFacing.getStepX(), 0.0, horizontalFacing.getStepZ());
        Vec3 right = fallbackRight(horizontalFacing);

        Vec3 direction = forward.scale(Math.cos(yawRad) * cosPitch)
                .add(right.scale(Math.sin(yawRad) * cosPitch))
                .add(0.0, Math.sin(pitchRad), 0.0);
        return normalizeOr(direction, forward);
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
        return Mth.clamp(Mth.wrapDegrees(deg), -CAMERA_WEAPON_YAW_LIMIT, CAMERA_WEAPON_YAW_LIMIT);
    }

    private static float computeRelativePitch(Vec3 lookWorld, Basis weaponBasis) {
        double f = lookWorld.dot(weaponBasis.forward());
        double r = lookWorld.dot(weaponBasis.right());
        double u = lookWorld.dot(weaponBasis.up());
        double horiz = Math.sqrt(f * f + r * r);
        float deg = (float) Math.toDegrees(Math.atan2(u, horiz));
        return Mth.clamp(deg, CAMERA_WEAPON_PITCH_DOWN_LIMIT, CAMERA_WEAPON_PITCH_UP_LIMIT);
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

    private static void writeLaserGuidanceToLauncherAndNearbyProjectiles(
            ServerLevel level, BlockPos cameraPos, BlockPos weaponPos, Direction facing,
            Vec3 lookWorld, ResourceLocation weaponId, CameraPaint cameraPaint) {
        if (level == null || cameraPos == null || weaponPos == null || facing == null || lookWorld == null) return;

        if (isStrikeSpearLauncher(weaponId)) {
            clearLegacyStrikeSpearLaserRay(level, weaponPos);
            return;
        }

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
                launcherBe.getPersistentData().putBoolean(NBT_CAMERA_LASER_RAY, true);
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

    private static void clearLegacyStrikeSpearLaserRay(ServerLevel level, BlockPos weaponPos) {
        BlockEntity launcher = level.getBlockEntity(weaponPos);
        if (launcher != null && launcher.getPersistentData().getBoolean(NBT_CAMERA_LASER_RAY)) {
            clearCameraLaserRay(launcher.getPersistentData());
            launcher.setChanged();
        }
    }

    /**
     * Warium adds the projectile before its half-block launcher lookup writes LX/LY/LZ.
     * On a VS ship that lookup mixes ship-local and world coordinates and misses the
     * projectile. Capture the exact entity while addFreshEntity is still inside the
     * hardpoint fire call and stamp its camera paint immediately.
     */
    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)
                || !(event.getEntity() instanceof StrikeSpearProjectileEntity projectile)) {
            return;
        }

        BlockPos launcherPos = StrikeSpearLaunchContext.currentLauncher(level);
        if (launcherPos != null) {
            initializePaintedStrikeSpear(level, projectile, launcherPos);
        }
    }

    /**
     * Resolves a Strike Spear's exact launcher link from Warium's LX/LY/LZ launch
     * metadata. This runs before Warium's native flight procedure on the first
     * projectile tick, avoiding muzzle-position guesses that fail on VS ships.
     */
    public static boolean initializePaintedStrikeSpearFromLauncher(
            ServerLevel level, StrikeSpearProjectileEntity projectile) {
        if (level == null || projectile == null || projectile.isRemoved()) return false;

        var tag = projectile.getPersistentData();
        if (tag.getBoolean(LaserDesignationWeaponSupport.NBT_TOP_ATTACK)) return true;
        if (!tag.contains("LX") || !tag.contains("LY") || !tag.contains("LZ")) return false;

        BlockPos launcherPos = BlockPos.containing(
                tag.getDouble("LX"), tag.getDouble("LY"), tag.getDouble("LZ"));
        return initializePaintedStrikeSpear(level, projectile, launcherPos);
    }

    /**
     * Initializes one exact Strike Spear from one exact hardpoint. This is the
     * deterministic launch path used for VS hardpoints; no projectile proximity
     * search or shipyard/world-coordinate guess is involved.
     */
    public static boolean initializePaintedStrikeSpear(
            ServerLevel level, StrikeSpearProjectileEntity projectile, BlockPos launcherPos) {
        if (level == null || projectile == null || projectile.isRemoved() || launcherPos == null) {
            return false;
        }

        var tag = projectile.getPersistentData();
        if (tag.getBoolean(LaserDesignationWeaponSupport.NBT_TOP_ATTACK)) return true;

        BlockPos cameraPos;
        try {
            cameraPos = RsCameraAimLinkSavedData.get(level).getCameraForWeapon(launcherPos);
        } catch (Throwable ignored) {
            return false;
        }
        if (cameraPos == null
                || !(level.getBlockEntity(cameraPos) instanceof RsCameraBlockEntity camera)
                || !camera.hasRemoteWeaponsComputerUpgrade()
                || !camera.hasLaserDesignatorUpgrade()) {
            return false;
        }

        CameraPaint cameraPaint = selectCameraPaintForLaunch(
                level, launcherPos, cameraPos, camera);
        if (cameraPaint == null || cameraPaint.designation() == null
                || cameraPaint.designation().targetPosition() == null) {
            return false;
        }

        projectile.setOwner(cameraPaint.controller());
        LaserDesignationServerEvents.notifySlaveLaunch(
                cameraPaint.controller(), cameraPaint.designation());
        initializeStrikeSpearTopAttack(
                projectile, launcherPos, cameraPaint.controller(),
                cameraPaint.designation(), level.getGameTime());
        return tag.getBoolean(LaserDesignationWeaponSupport.NBT_TOP_ATTACK);
    }

    private static CameraPaint selectCameraPaintForLaunch(
            ServerLevel level, BlockPos launcherPos, BlockPos cameraPos,
            RsCameraBlockEntity camera) {
        for (Map.Entry<UUID, RsCameraViewState.Entry> entry : RsCameraViewState.getViewingEntries()) {
            RsCameraViewState.Entry view = entry.getValue();
            if (view == null || !view.cameraDim().equals(level.dimension())
                    || !view.cameraPos().equals(cameraPos)) {
                continue;
            }

            ServerPlayer controller = level.getServer().getPlayerList().getPlayer(entry.getKey());
            if (controller == null) continue;

            int selectedSlot = LaserDesignationWeaponSupport.readSelectedTargetSlot(
                    controller.getVehicle());
            LaserDesignation designation = LaserDesignationWeaponSupport.selectLaunchTarget(
                    level, launcherPos, selectedSlot, controller);
            if (designation == null) {
                designation = LaserDesignationWeaponSupport.findLiveDesignation(
                        level, Long.MIN_VALUE, controller.getUUID(),
                        camera.getLaserFrequency());
            }
            if (designation != null && designation.targetPosition() != null) {
                return new CameraPaint(controller, designation);
            }
        }
        return null;
    }

    private static void initializeStrikeSpearTopAttack(Entity projectile, BlockPos launcherPos,
                                                       ServerPlayer controller, LaserDesignation designation,
                                                       long launchTick) {
        if (projectile == null || launcherPos == null || controller == null
                || designation == null || designation.targetPosition() == null) {
            return;
        }
        var tag = projectile.getPersistentData();
        if (tag.getBoolean(LaserDesignationWeaponSupport.NBT_TOP_ATTACK)) return;

        Vec3 target = designation.targetPosition();
        tag.putBoolean(NBT_GUIDED, true);
        tag.putBoolean(LaserDesignationWeaponSupport.NBT_TOP_ATTACK, true);
        tag.putLong(LaserDesignationWeaponSupport.NBT_TARGET_SHIP, designation.targetShipId());
        if (designation.designatorPlayer() != null) {
            tag.putUUID(LaserDesignationWeaponSupport.NBT_DESIGNATOR, designation.designatorPlayer());
        }
        tag.putInt(LaserDesignationWeaponSupport.NBT_FREQUENCY, designation.frequencyHz());
        tag.putDouble(LaserDesignationWeaponSupport.NBT_TARGET_X, target.x);
        tag.putDouble(LaserDesignationWeaponSupport.NBT_TARGET_Y, target.y);
        tag.putDouble(LaserDesignationWeaponSupport.NBT_TARGET_Z, target.z);
        tag.putLong(LaserDesignationWeaponSupport.NBT_LAUNCH_TICK, launchTick);
        tag.putUUID(NBT_CONTROLLER, controller.getUUID());
        tag.putDouble("LX", launcherPos.getX());
        tag.putDouble("LY", launcherPos.getY());
        tag.putDouble("LZ", launcherPos.getZ());
    }

    private static CameraPaint findActiveCameraPaint(ServerLevel level, BlockPos cameraPos,
                                                     RsCameraBlockEntity camera) {
        for (Map.Entry<UUID, RsCameraViewState.Entry> entry : RsCameraViewState.getViewingEntries()) {
            RsCameraViewState.Entry view = entry.getValue();
            if (view == null || !view.cameraDim().equals(level.dimension())
                    || !view.cameraPos().equals(cameraPos)) {
                continue;
            }
            ServerPlayer controller = level.getServer().getPlayerList().getPlayer(entry.getKey());
            if (controller == null) continue;

            LaserDesignation designation = LaserDesignationServerEvents.getActiveSlaveDesignation(controller);
            if (designation == null) {
                designation = LaserDesignationWeaponSupport.findLiveDesignation(
                        level, Long.MIN_VALUE, controller.getUUID(), camera.getLaserFrequency());
            }
            if (designation != null && designation.targetPosition() != null) {
                return new CameraPaint(controller, designation);
            }
        }
        return null;
    }

    private static void clearCameraLaserRay(net.minecraft.nbt.CompoundTag tag) {
        tag.remove("LaserStartX");
        tag.remove("LaserStartY");
        tag.remove("LaserStartZ");
        tag.remove("LaserEndX");
        tag.remove("LaserEndY");
        tag.remove("LaserEndZ");
        tag.remove(NBT_CAMERA_LASER_RAY);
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
        return toWorld(level, weaponPos, muzzleSY);
    }

    public static Vec3 resolveCameraViewOriginWorld(ServerLevel level, BlockPos cameraPos) {
        return resolveCameraViewOrigin(level, cameraPos);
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
