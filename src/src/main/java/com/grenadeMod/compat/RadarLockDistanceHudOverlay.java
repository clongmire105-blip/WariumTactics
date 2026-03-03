package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.lang.reflect.Method;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class RadarLockDistanceHudOverlay {

    private static final String SEAT_CLASS =
            "net.mcreator.valkyrienwarium.entity.SeatEntityEntity";

    // Client-side utility class you were already using
    private static final String VS_CLIENT_UTILS =
            "org.valkyrienskies.mod.client.VSClientGameUtilsKt";

    private static final String TAG_CONTROL_X = "ControlX";
    private static final String TAG_CONTROL_Y = "ControlY";
    private static final String TAG_CONTROL_Z = "ControlZ";

    private static final int SPEED_UPDATE_PERIOD_TICKS = 2;

    private static long lastSpeedTick = Long.MIN_VALUE;
    private static double cachedShipSpeed = 0.0;

    // Cached reflection handles (ship speed)
    private static Method getClientShipManagingPos;
    private static Method shipGetVelocity;
    private static Method vecX, vecY, vecZ;

    // Cached reflection handle (world coordinate conversion)
    private static Method vsToWorldCoordinates_Level_Vec3;

    @SubscribeEvent
    public static void onRenderGuiOverlay(RenderGuiOverlayEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        if (event.getOverlay() == null) return;
        if (!event.getOverlay().id().getPath().equals("hotbar")) return;

        Entity seat = mc.player.getVehicle();
        if (seat == null) return;
        if (!seat.getClass().getName().equals(SEAT_CLASS)) return;

        Integer targets = readSeatInt(seat, "DATA_Targets");
        Integer selected = readSeatInt(seat, "DATA_SelectedTarget");
        if (targets == null || selected == null || targets <= 0 || selected <= 0) return;

        Integer tx = readSeatInt(seat, "DATA_TargetX");
        Integer ty = readSeatInt(seat, "DATA_TargetY");
        Integer tz = readSeatInt(seat, "DATA_TargetZ");
        if (tx == null || ty == null || tz == null) return;

        // Raw positions (may be shipyard-space if radar/target is on a VS ship)
        Vec3 originRaw = readRadarOrigin(seat);
        Vec3 targetRaw = new Vec3(
                tx.intValue() + 0.5D,
                ty.intValue() + 0.5D,
                tz.intValue() + 0.5D
        );

        // Convert BOTH points to true world-space if VS is present
        Vec3 originWorld = toWorldCoordinatesIfPossible(mc.level, originRaw);
        Vec3 targetWorld = toWorldCoordinatesIfPossible(mc.level, targetRaw);

        // Distance in meters (1 block = 1 meter)
        double distanceMeters = originWorld.distanceTo(targetWorld);

        // Update speed every few ticks (lookup ship at world-space target position)
        long now = mc.level.getGameTime();
        if (lastSpeedTick == Long.MIN_VALUE || now - lastSpeedTick >= SPEED_UPDATE_PERIOD_TICKS) {
            cachedShipSpeed = getExactClientShipSpeed(BlockPos.containing(targetWorld));
            lastSpeedTick = now;
        }

        String text = String.format("%.1f m  |  SPD: %.1f m/s", distanceMeters, cachedShipSpeed);
        
        try {
            // Move distance/speed info up so it doesn't overlap with FRIENDLY
            drawAboveHotbar(event.getGuiGraphics(), mc, text, -10);
        } catch (Throwable t) {
            // Safety
        }
    }

    // =========================================================
    // Coordinate conversion: shipyard-space -> world-space (VS)
    // =========================================================

    private static Vec3 toWorldCoordinatesIfPossible(Level level, Vec3 pos) {
        try {
            if (vsToWorldCoordinates_Level_Vec3 == null) {
                // VS 2.4.x commonly provides: org.valkyrienskies.mod.common.VSGameUtilsKt
                // Some setups may expose a different class name; keep a fallback.
                Class<?> clazz = null;
                String[] candidates = new String[] {
                        "org.valkyrienskies.mod.common.VSGameUtilsKt",
                        "org.valkyrienskies.mod.common.VSGameUtils"
                };

                for (String name : candidates) {
                    try {
                        clazz = Class.forName(name);
                        break;
                    } catch (Throwable ignored) {}
                }

                if (clazz != null) {
                    vsToWorldCoordinates_Level_Vec3 =
                            clazz.getMethod("toWorldCoordinates", Level.class, Vec3.class);
                    vsToWorldCoordinates_Level_Vec3.setAccessible(true);
                }
            }

            if (vsToWorldCoordinates_Level_Vec3 != null) {
                Object out = vsToWorldCoordinates_Level_Vec3.invoke(null, level, pos);
                if (out instanceof Vec3 v) return v;
            }
        } catch (Throwable ignored) {
            // VS not present or method signature differs; fall through
        }

        return pos; // no-op if VS not available
    }

    // =========================================================
    // Valkyrien Skies CLIENT ship velocity (exact)
    // =========================================================

    private static double getExactClientShipSpeed(BlockPos pos) {
        try {
            Object ship = getClientShipManagingPos(pos);
            if (ship == null) return 0.0;

            Object vel = shipGetVelocity(ship);
            double x = callVec(vel, 'x');
            double y = callVec(vel, 'y');
            double z = callVec(vel, 'z');

            // VS velocity is meters/sec
            return Math.sqrt(x * x + y * y + z * z);
        } catch (Throwable t) {
            return 0.0;
        }
    }

    private static Object getClientShipManagingPos(BlockPos pos) throws Exception {
        if (getClientShipManagingPos == null) {
            Class<?> cls = Class.forName(VS_CLIENT_UTILS);
            for (Method m : cls.getDeclaredMethods()) {
                if (m.getName().equals("getClientShipManagingPos") && m.getParameterCount() == 1) {
                    m.setAccessible(true);
                    getClientShipManagingPos = m;
                    break;
                }
            }
        }
        return getClientShipManagingPos == null ? null
                : getClientShipManagingPos.invoke(null, pos);
    }

    private static Object shipGetVelocity(Object ship) throws Exception {
        if (shipGetVelocity == null) {
            shipGetVelocity = ship.getClass().getMethod("getVelocity");
            shipGetVelocity.setAccessible(true);
        }
        return shipGetVelocity.invoke(ship);
    }

    private static double callVec(Object vec, char axis) throws Exception {
        Method m;
        if (axis == 'x') {
            if (vecX == null) vecX = vec.getClass().getMethod("x");
            m = vecX;
        } else if (axis == 'y') {
            if (vecY == null) vecY = vec.getClass().getMethod("y");
            m = vecY;
        } else {
            if (vecZ == null) vecZ = vec.getClass().getMethod("z");
            m = vecZ;
        }
        return ((Number) m.invoke(vec)).doubleValue();
    }

    // =========================================================
    // HUD helpers
    // =========================================================

    private static void drawAboveHotbar(GuiGraphics gg, Minecraft mc, String text, int yOffset) {
        Font font = mc.font;
        int x = (mc.getWindow().getGuiScaledWidth() - font.width(text)) / 2;
        int y = mc.getWindow().getGuiScaledHeight() - 35 + yOffset;
        gg.drawString(font, text, x, y, 0xFF00FF00, true);
    }

    @SuppressWarnings("unchecked")
    private static Integer readSeatInt(Entity seat, String field) {
        try {
            Class<?> cls = Class.forName(SEAT_CLASS);
            Object acc = cls.getField(field).get(null);
            return seat.getEntityData().get((EntityDataAccessor<Integer>) acc);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Vec3 readRadarOrigin(Entity seat) {
        try {
            CompoundTag pt = seat.getPersistentData();
            if (pt.contains(TAG_CONTROL_X)) {
                return new Vec3(
                        pt.getDouble(TAG_CONTROL_X),
                        pt.getDouble(TAG_CONTROL_Y),
                        pt.getDouble(TAG_CONTROL_Z)
                );
            }
        } catch (Throwable ignored) {}
        return seat.position();
    }
}
