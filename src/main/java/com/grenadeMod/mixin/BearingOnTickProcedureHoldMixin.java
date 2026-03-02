package com.grenadeMod.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Method;

/**
 * Patch WariumVS turret bearings so they don't "droop" under gravity when player input stops.
 *
 * IMPORTANT: This class must compile even when WariumVS is NOT on the compile classpath.
 * Therefore: NO imports or direct references to net.mcreator.valkyrienwarium.* types.
 *
 * Runtime behavior is guarded by ModList checks so none of the reflection paths are executed
 * unless VS + WariumVS are actually loaded.
 */
@Mixin(targets = "net.mcreator.valkyrienwarium.procedures.BearingOnTickProcedure", remap = false)
public class BearingOnTickProcedureHoldMixin {

    // Tunables:
    private static final double BRAKE_GAIN = 2_000_000.0; // scalar similar to WariumVS force magnitudes
    private static final double MIN_OMEGA  = 1.0e-4;      // ignore micro jitter

    @Inject(method = "execute", at = @At("TAIL"))
    private static void wariumtactics$applyIdleBrake(LevelAccessor world, double x, double y, double z, CallbackInfo ci) {
        // Must not run unless both mods are present.
        if (!ModList.get().isLoaded("valkyrienskies")) return;
        if (!ModList.get().isLoaded("valkyrien_warium")) return;

        if (!(world instanceof ServerLevel level)) return;

        final BlockPos bearingPos = BlockPos.containing(x, y, z);
        final BlockEntity be = level.getBlockEntity(bearingPos);
        if (be == null) return;

        // WariumVS stores current control key string in persistent data under "Key".
        final String key = be.getPersistentData().getString("Key");
        final boolean hasInput =
                "Pitch+".equals(key) || "Pitch-".equals(key) || "Yaw+".equals(key) || "Yaw-".equals(key);
        if (hasInput) return; // don't fight active control

        // Linked turret control node coordinates (ControlX/Y/Z). If unset, nothing to do.
        final double cx = be.getPersistentData().getDouble("ControlX");
        final double cy = be.getPersistentData().getDouble("ControlY");
        final double cz = be.getPersistentData().getDouble("ControlZ");
        if (cx == 0 && cy == 0 && cz == 0) return;

        final BlockPos controlPos = BlockPos.containing(cx, cy, cz);

        // Resolve turret ship via VS utility (reflection so we don't hard-link in odd envs).
        final Object turretShip = getLoadedShipManagingPos(level, controlPos);
        if (turretShip == null) return;

        final Vec3 axisWorld = computeAxisWorld(level, bearingPos, key);
        if (axisWorld == null) return;

        // Read omega vector from ship (reflection): ship.getOmega() -> Vector3d/Vector3dc-like.
        final Vec3 omegaMc = getShipOmegaAsVec3(turretShip);
        if (omegaMc == null) return;

        final double omegaAxis = omegaMc.dot(axisWorld);
        if (Math.abs(omegaAxis) < MIN_OMEGA) return;

        // Apply braking rotation about axis: opposite angular velocity.
        final Vec3 brake = axisWorld.scale(-omegaAxis * BRAKE_GAIN);
        final Vector3d jBrake = new Vector3d(brake.x, brake.y, brake.z);

        addShipRotationForce(turretShip, jBrake);
    }

    /**
     * Determine which axis to brake about.
     *
     * - If last key was pitch-related, brake about a horizontal axis derived from bearing facing.
     * - Otherwise (yaw/unknown/idle), brake about world up.
     */
    private static Vec3 computeAxisWorld(ServerLevel level, BlockPos bearingPos, String key) {
        final boolean pitchMode = key != null && key.startsWith("Pitch");
        if (!pitchMode) {
            return new Vec3(0, 1, 0);
        }

        final BlockState state = level.getBlockState(bearingPos);
        Direction facing = null;
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        } else if (state.hasProperty(BlockStateProperties.FACING)) {
            facing = state.getValue(BlockStateProperties.FACING);
        }

        if (facing == null) return new Vec3(1, 0, 0);

        // If the bearing faces north/south, pitch axis is east/west. If it faces east/west, pitch axis is north/south.
        return switch (facing) {
            case NORTH, SOUTH -> new Vec3(1, 0, 0);
            case EAST, WEST   -> new Vec3(0, 0, 1);
            default           -> new Vec3(1, 0, 0);
        };
    }

    // ----------------------------
    // Reflection helpers (NO WariumVS imports)
    // ----------------------------

    private static Object getLoadedShipManagingPos(ServerLevel level, BlockPos pos) {
        try {
            final Class<?> c = Class.forName("org.valkyrienskies.mod.common.VSGameUtilsKt");
            // Kotlin static methods compile as real static methods on the *Kt class.
            final Method m = c.getMethod("getLoadedShipManagingPos", ServerLevel.class, BlockPos.class);
            return m.invoke(null, level, pos);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Vec3 getShipOmegaAsVec3(Object ship) {
        try {
            final Method getOmega = ship.getClass().getMethod("getOmega");
            final Object omega = getOmega.invoke(ship);
            if (omega == null) return null;

            final double ox = readVecComponent(omega, "x");
            final double oy = readVecComponent(omega, "y");
            final double oz = readVecComponent(omega, "z");
            return new Vec3(ox, oy, oz);
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Reads x/y/z from either:
     * - fields: x, y, z
     * - getters: x(), y(), z()
     * - methods: getX(), getY(), getZ()
     */
    private static double readVecComponent(Object vec, String axis) throws Exception {
        // 1) x(), y(), z()
        try {
            final Method m = vec.getClass().getMethod(axis);
            final Object r = m.invoke(vec);
            return ((Number) r).doubleValue();
        } catch (NoSuchMethodException ignored) {}

        try {
            final Method m = vec.getClass().getMethod(axis + "()");
            final Object r = m.invoke(vec);
            return ((Number) r).doubleValue();
        } catch (NoSuchMethodException ignored) {}

        // 2) getX/getY/getZ
        final String cap = axis.substring(0, 1).toUpperCase() + axis.substring(1);
        try {
            final Method m = vec.getClass().getMethod("get" + cap);
            final Object r = m.invoke(vec);
            return ((Number) r).doubleValue();
        } catch (NoSuchMethodException ignored) {}

        // 3) public field x/y/z
        try {
            return ((Number) vec.getClass().getField(axis).get(vec)).doubleValue();
        } catch (NoSuchFieldException ignored) {}

        // 4) If nothing matches, fail.
        throw new NoSuchMethodException("Cannot read component " + axis + " from " + vec.getClass().getName());
    }

    private static void addShipRotationForce(Object ship, Vector3d torque) {
        try {
            // ForceInducedShips.getOrCreate(ship).addRotation(vec, ForceMode.POSITION)
            final Class<?> forceShips = Class.forName("net.mcreator.valkyrienwarium.ships.ForceInducedShips");
            final Method getOrCreate = forceShips.getMethod("getOrCreate", Object.class);
            final Object fis = getOrCreate.invoke(null, ship);
            if (fis == null) return;

            final Class<?> forceMode = Class.forName("net.mcreator.valkyrienwarium.ships.ForceMode");
            @SuppressWarnings("unchecked")
            final Object positionMode = Enum.valueOf((Class<? extends Enum>) forceMode.asSubclass(Enum.class), "POSITION");

            final Method addRotation = fis.getClass().getMethod("addRotation", Vector3d.class, forceMode);
            addRotation.invoke(fis, torque, positionMode);
        } catch (Throwable ignored) {
            // If WariumVS internals change, we fail silently rather than crash the server.
        }
    }
}