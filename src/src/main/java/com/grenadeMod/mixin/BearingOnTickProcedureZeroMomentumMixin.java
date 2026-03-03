package com.grenadeMod.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Method;

/**
 * WariumVS bearing drift fix:
 * When the player stops inputting controls, aggressively damp angular velocity to ~0
 * so the turret doesn't "coast" past where the player released input.
 *
 * Implemented via reflection so we do not require WariumVS on the compile classpath.
 */
@Mixin(targets = "net.mcreator.valkyrienwarium.procedures.BearingOnTickProcedure", remap = false)
public class BearingOnTickProcedureZeroMomentumMixin {

    // Tune: higher = stops faster. If you see jitter, reduce.
    private static final double STOP_GAIN = 2_500_000.0;
    private static final double MIN_OMEGA = 1.0e-4;

    private static Method m_getLoadedShipManagingPos;
    private static Method m_shipGetOmega;
    private static Method m_forceGetOrCreate;
    private static Method m_forceAddRotation;
    private static Class<?> c_forceMode;
    private static Object FORCE_MODE_GLOBAL;

    @Inject(method = "execute", at = @At("TAIL"))
    private static void wariumtactics$zeroMomentum(LevelAccessor world, double x, double y, double z, CallbackInfo ci) {
        if (!ModList.get().isLoaded("valkyrienskies")) return;
        if (!ModList.get().isLoaded("valkyrien_warium")) return;

        if (!(world instanceof ServerLevel level)) return;

        BlockPos bearingPos = BlockPos.containing(x, y, z);
        BlockEntity be = level.getBlockEntity(bearingPos);
        if (be == null) return;

        // WariumVS stores current input key as string in BE persistent data.
        String key = be.getPersistentData().getString("Key");
        boolean hasInput = "Pitch+".equals(key) || "Pitch-".equals(key) || "Yaw+".equals(key) || "Yaw-".equals(key);
        if (hasInput) return;

        // ControlX/Y/Z points to the linked control block on the turret ship.
        double cx = be.getPersistentData().getDouble("ControlX");
        double cy = be.getPersistentData().getDouble("ControlY");
        double cz = be.getPersistentData().getDouble("ControlZ");
        if (cx == 0 && cy == 0 && cz == 0) return;
        BlockPos controlPos = BlockPos.containing(cx, cy, cz);

        Object ship = getLoadedShipManagingPos(level, controlPos);
        if (ship == null) return;

        Vec3 omega = getShipOmega(ship);
        if (omega == null) return;
        if (omega.lengthSqr() < MIN_OMEGA * MIN_OMEGA) return;

        // Apply strong damping torque opposite angular velocity.
        Vector3d torque = new Vector3d(-omega.x * STOP_GAIN, -omega.y * STOP_GAIN, -omega.z * STOP_GAIN);
        addGlobalTorque(ship, torque);
    }

    private static Object getLoadedShipManagingPos(ServerLevel level, BlockPos pos) {
        try {
            if (m_getLoadedShipManagingPos == null) {
                Class<?> c = Class.forName("org.valkyrienskies.mod.common.VSGameUtilsKt");
                // signature: getLoadedShipManagingPos(ServerLevel, Vec3i)
                m_getLoadedShipManagingPos = c.getMethod("getLoadedShipManagingPos", ServerLevel.class, net.minecraft.core.Vec3i.class);
                m_getLoadedShipManagingPos.setAccessible(true);
            }
            return m_getLoadedShipManagingPos.invoke(null, level, pos);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Vec3 getShipOmega(Object ship) {
        try {
            if (m_shipGetOmega == null) {
                m_shipGetOmega = ship.getClass().getMethod("getOmega");
                m_shipGetOmega.setAccessible(true);
            }
            Object o = m_shipGetOmega.invoke(ship);
            if (o == null) return null;
            double ox = readVecComponent(o, "x");
            double oy = readVecComponent(o, "y");
            double oz = readVecComponent(o, "z");
            return new Vec3(ox, oy, oz);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void addGlobalTorque(Object ship, Vector3d torque) {
        try {
            // ForceInducedShips.getOrCreate(LoadedServerShip)
            if (m_forceGetOrCreate == null) {
                Class<?> forceShips = Class.forName("net.mcreator.valkyrienwarium.ships.ForceInducedShips");
                // signature uses LoadedServerShip at runtime; reflect as Object to avoid compile dependency
                for (Method m : forceShips.getMethods()) {
                    if (m.getName().equals("getOrCreate") && m.getParameterCount() == 1) {
                        m_forceGetOrCreate = m;
                        m_forceGetOrCreate.setAccessible(true);
                        break;
                    }
                }
                if (m_forceGetOrCreate == null) return;
            }

            Object fis = m_forceGetOrCreate.invoke(null, ship);
            if (fis == null) return;

            if (c_forceMode == null) {
                c_forceMode = Class.forName("net.mcreator.valkyrienwarium.ships.ForceMode");
                @SuppressWarnings("unchecked")
                Class<? extends Enum> e = (Class<? extends Enum>) c_forceMode.asSubclass(Enum.class);
                FORCE_MODE_GLOBAL = Enum.valueOf(e, "GLOBAL");
            }

            if (m_forceAddRotation == null) {
                m_forceAddRotation = fis.getClass().getMethod("addRotation", Vector3d.class, c_forceMode);
                m_forceAddRotation.setAccessible(true);
            }

            m_forceAddRotation.invoke(fis, torque, FORCE_MODE_GLOBAL);
        } catch (Throwable ignored) {
        }
    }

    private static double readVecComponent(Object vec, String axis) throws Exception {
        // x(), y(), z()
        try {
            Method m = vec.getClass().getMethod(axis);
            Object r = m.invoke(vec);
            return ((Number) r).doubleValue();
        } catch (NoSuchMethodException ignored) {}

        // getX(), getY(), getZ()
        String cap = axis.substring(0, 1).toUpperCase() + axis.substring(1);
        try {
            Method m = vec.getClass().getMethod("get" + cap);
            Object r = m.invoke(vec);
            return ((Number) r).doubleValue();
        } catch (NoSuchMethodException ignored) {}

        // public field x/y/z
        return ((Number) vec.getClass().getField(axis).get(vec)).doubleValue();
    }
}
