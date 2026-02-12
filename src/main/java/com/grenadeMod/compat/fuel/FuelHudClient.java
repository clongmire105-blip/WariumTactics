package com.grenadeMod.compat.fuel;

import com.grenadeMod.compat.ModNetworking;
import com.grenadeMod.compat.hud.VehicleHudState;
import com.grenadeMod.compat.weapon.WeaponClientState;
import com.grenadeMod.compat.weapon.RequestWeaponHudC2SPacket;
import com.grenadeMod.grenadeMod;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.core.api.ships.properties.ShipTransform;
import org.valkyrienskies.mod.api.ValkyrienSkies;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Map;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public class FuelHudClient {

    private static final ResourceLocation CONTROL_SEAT_ID = new ResourceLocation("valkyrien_warium", "control_seat");

    // Default HUD color (ARGB). Can be overridden per vehicle control node via HudColor.
    private static final int DEFAULT_HUD_COLOR = 0xFF55FF55;
    private static int hudColor = DEFAULT_HUD_COLOR;
    private static boolean hudEnabled = true;

    private static long lastRequestGameTime = -9999;
    private static long lastWeaponReqGameTime = -9999;

    // Cache roll/pitch accessors for SeatEntityEntity (avoid reflection every frame)
    private static Class<?> SEAT_CLS;
    private static net.minecraft.network.syncher.EntityDataAccessor<Integer> ACC_ROLL;
    private static net.minecraft.network.syncher.EntityDataAccessor<Integer> ACC_PITCH;

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        Player player = mc.player;

        BlockPos controlPos = findControlPosIfSeated(mc, player);
        if (controlPos == null) {
            FuelClientState.clear();
            VehicleHudState.clear();
            return;
        }

        // Pull HUD color from the linked vehicle control node BE (client-side read, cheap).
        try {
            var be = mc.level.getBlockEntity(controlPos);
            if (be != null) {
                var tag = be.getPersistentData();
                if (tag.contains("HudColor")) {
                    hudColor = tag.getInt("HudColor");
                } else {
                    hudColor = DEFAULT_HUD_COLOR;
                }
                hudEnabled = !tag.contains("HudEnabled") || tag.getBoolean("HudEnabled");
            } else {
                hudColor = DEFAULT_HUD_COLOR;
                hudEnabled = true;
            }
        } catch (Throwable ignored) {
            hudColor = DEFAULT_HUD_COLOR;
            hudEnabled = true;
        }

        // Update local telemetry estimates (Milestone 1)
        VehicleHudState.update(player);

        // Throttle fuel summary requests (every 10 ticks) or when control node changes
        long gt = mc.level.getGameTime();
        if (gt - lastRequestGameTime >= 10
            || FuelClientState.lastControlPos == null
            || !FuelClientState.lastControlPos.equals(controlPos)) {

            ModNetworking.INSTANCE.sendToServer(new RequestFuelSummaryC2SPacket(controlPos));
            lastRequestGameTime = gt;
        }

        // Weapon HUD snapshot (server-side), throttled to 1/sec, independent of fuel refresh.
        if (gt - lastWeaponReqGameTime >= 20) {
            int ch = readSeatChannelIfPossible(player);
            ModNetworking.INSTANCE.sendToServer(new RequestWeaponHudC2SPacket(controlPos, ch));
            lastWeaponReqGameTime = gt;
        }
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        Player player = mc.player;
        BlockPos controlPos = findControlPosIfSeated(mc, player);
        if (controlPos == null || !hudEnabled) return;

        GuiGraphics gg = event.getGuiGraphics();
        Font font = mc.font;

        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();

        // -------------------------
        // Compass tape (top-center)
        // -------------------------
        renderCompassTape(gg, font, sw, 8, VehicleHudState.headingDeg);

        // -------------------------
        // Coordinates (under compass-left) + Pitch/Roll/Speed (under compass-right)
        // -------------------------
        int cx = player.getBlockX();
        int cy = player.getBlockY();
        int cz = player.getBlockZ();

        // Must mirror renderCompassTape() span so anchors line up visually.
        int compassCenterX = sw / 2;
        int compassPixelsPerDegree = 2;
        int compassSpanDeg = 60;
        int compassHalfWidthPx = compassSpanDeg * compassPixelsPerDegree;
        int compassLeftEndX = compassCenterX - compassHalfWidthPx;
        int compassRightEndX = compassCenterX + compassHalfWidthPx;

        int lineH = font.lineHeight + 2;
        int infoBaseY = 46; // sits just under the compass heading readout

        // Left stack: X/Y/Z
        gg.drawString(font, "X " + cx, compassLeftEndX, infoBaseY, hudColor, true);
        gg.drawString(font, "Y " + cy, compassLeftEndX, infoBaseY + lineH, hudColor, true);
        gg.drawString(font, "Z " + cz, compassLeftEndX, infoBaseY + (2 * lineH), hudColor, true);

        // Right stack: Pitch/Roll + Speed
        Entity seat = player.getVehicle();
        if (seat != null) {
            // Prefer Valkyrien Skies ship transform (true vehicle attitude).
            // Use the control node block position to resolve the managing ship (more reliable than the seat entity).
            // Fallback to SeatEntityEntity synced fields if VS ship isn't available.
            Attitude att = readVsShipAttitude(player, controlPos);
            Integer pitch = att != null ? att.pitchDeg : readSeatPitch(seat);
            Integer roll  = att != null ? att.rollDeg  : readSeatRoll(seat);

            // Invert sign so HUD matches the expected pitch/roll convention.
            if (pitch != null) pitch = -pitch;
            if (roll != null)  roll  = -roll;

            if (pitch != null) {
                drawRightAligned(gg, font, "PITCH " + pitch + "°", compassRightEndX, infoBaseY, hudColor, true);
            }
            if (roll != null) {
                drawRightAligned(gg, font, "ROLL  " + roll + "°", compassRightEndX, infoBaseY + lineH, hudColor, true);
            }
        }

        String spdLine = String.format("SPD  %.1f m/s", VehicleHudState.speedBps);
        drawRightAligned(gg, font, spdLine, compassRightEndX, infoBaseY + (2 * lineH), hudColor, true);

        // -------------------------
        // Fuel (left of hotbar)
        // -------------------------
        int hotbarLeft = (sw / 2) - 91;
        int xLeft = Math.max(10, hotbarLeft - 170);
        int fuelY = sh - 72; // lifted above hotbar

        // External (drop) tank display (separate from internal fuel summary)
        if (FuelClientState.externalCapacity > 0 && FuelClientState.lastControlPos != null && FuelClientState.lastControlPos.equals(controlPos)) {
            long gt = mc.level.getGameTime();
            if (gt - FuelClientState.lastUpdateGameTime <= 40) {
                String extId = FuelClientState.externalFluidId == null ? "empty" : FuelClientState.externalFluidId;
                String extLabel = simplifyFluidLabel(extId).toUpperCase();
                if (extLabel.isBlank()) extLabel = "EMPTY";
                String extLine = "EXTERNAL " + extLabel + " " + FuelClientState.externalAmount + "/" + FuelClientState.externalCapacity;
                gg.drawString(font, extLine, xLeft, fuelY - (font.lineHeight + 2), hudColor, true);
            }
        }

        if (FuelClientState.lastControlPos != null && FuelClientState.lastControlPos.equals(controlPos)) {
            long gt = mc.level.getGameTime();
            if (gt - FuelClientState.lastUpdateGameTime <= 40) {
                int line = 0;
                for (Map.Entry<String, long[]> e : FuelClientState.lastSummary.entrySet()) {
                    String fluidId = e.getKey();
                    long amt = e.getValue()[0];
                    long cap = e.getValue()[1];

                    String label = simplifyFluidLabel(fluidId).toUpperCase();
                    String textLine = "FUEL " + label + " " + amt + " / " + cap + " mB";

                    gg.drawString(font, textLine, xLeft, fuelY + (line * (font.lineHeight + 2)), hudColor, true);
                    line++;
                    if (line >= 4) break; // cap lines to keep HUD tidy
                }
            }
        }

// -------------------------
        // Weapons (right of hotbar) - Milestone #3
        // -------------------------
        int wx = (sw / 2) + 92;
        int wy = sh - 72; // aligned with fuel block
        gg.drawString(font, "CH " + com.grenadeMod.compat.weapon.WeaponClientState.channel, wx, wy, hudColor, true);
        int ly = wy + (font.lineHeight + 2);
        int shown = 0;
        for (String lineText : com.grenadeMod.compat.weapon.WeaponClientState.lines) {
            gg.drawString(font, lineText, wx, ly, hudColor, true);
            ly += (font.lineHeight + 2);
            shown++;
            if (shown >= 6) break;
        }
    }


private static void drawRightAligned(GuiGraphics gg, Font font, String text, int rightX, int y, int color, boolean shadow) {
    int w = font.width(text);
    gg.drawString(font, text, rightX - w, y, color, shadow);
}

    private static void renderCompassTape(GuiGraphics gg, Font font, int screenWidth, int y, float headingDeg) {
        // Original (simpler) compass tape: more robust and easier to read.
        // 0=N, 90=E, 180=S, 270=W.
        int centerX = screenWidth / 2;
        int pixelsPerDegree = 2; // 2px per degree => 180deg spans 360px
        int spanDeg = 60;        // show +/-60 degrees around center

        // Center caret
        gg.drawString(font, "^", centerX - (font.width("^") / 2), y, hudColor, true);

        // Labels every 30 degrees, minor ticks every 10 degrees
        for (int d = -spanDeg; d <= spanDeg; d += 10) {
            int x = centerX + (d * pixelsPerDegree);
            if (d % 30 == 0) {
                int deg = normalizeDeg(Math.round(headingDeg + d));
                String lbl = compassLabel(deg);
                gg.drawString(font, "|", x, y + 8, hudColor, true);
                gg.drawString(font, lbl, x - (font.width(lbl) / 2), y + 18, hudColor, true);
            } else {
                gg.drawString(font, ".", x, y + 10, hudColor, true);
            }
        }

        // Numeric heading near center
        String hdg = String.format("%03.0f", headingDeg);
        gg.drawString(font, hdg, centerX - (font.width(hdg) / 2), y + 30, hudColor, true);
    }

    private static int normalizeDeg(int deg) {
        int d = deg % 360;
        if (d < 0) d += 360;
        return d;
    }

    private static String compassLabel(int deg) {
        // 8-way labels
        if (deg >= 338 || deg < 23) return "N";
        if (deg < 68) return "NE";
        if (deg < 113) return "E";
        if (deg < 158) return "SE";
        if (deg < 203) return "S";
        if (deg < 248) return "SW";
        if (deg < 293) return "W";
        return "NW";
    }

    private static String simplifyFluidLabel(String fluidId) {
        int idx = fluidId.indexOf(':');
        if (idx >= 0 && idx + 1 < fluidId.length()) return fluidId.substring(idx + 1);
        return fluidId;
    }

    private static BlockPos findControlPosIfSeated(Minecraft mc, Player player) {
        Entity vehicle = player.getVehicle();
        if (vehicle == null) return null;

        // WariumVS seats are typically net.mcreator.valkyrienwarium.entity.SeatEntityEntity
        String cn = vehicle.getClass().getName();
        if (!cn.endsWith("SeatEntityEntity")) return null;

        BlockPos seatPos = vehicle.blockPosition();

        // Search a small area for the control seat block entity
        int r = 3;
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    BlockPos p = seatPos.offset(dx, dy, dz);
                    var be = mc.level.getBlockEntity(p);
                    if (be == null) continue;

                    var blockId = ForgeRegistries.BLOCKS.getKey(mc.level.getBlockState(p).getBlock());
                    if (blockId == null || !blockId.equals(CONTROL_SEAT_ID)) continue;

                    var tag = be.getPersistentData();
                    if (tag.contains("ControlX") && tag.contains("ControlY") && tag.contains("ControlZ")) {
                        int cx = (int) Math.floor(tag.getDouble("ControlX"));
                        int cy = (int) Math.floor(tag.getDouble("ControlY"));
                        int cz = (int) Math.floor(tag.getDouble("ControlZ"));
                        return new BlockPos(cx, cy, cz);
                    }
                }
            }
        }
        return null;
    }

    // Read seat channel without depending on private helpers in other classes.
    private static Class<?> SEAT_CLASS_CACHED = null;
    @SuppressWarnings("unchecked")
    private static net.minecraft.network.syncher.EntityDataAccessor<Integer> SEAT_CHANNEL_ACC = null;

    private static int readSeatChannelIfPossible(Player player) {
        try {
            Entity v = player.getVehicle();
            if (v == null) return 0;
            String cn = v.getClass().getName();
            if (!cn.endsWith("SeatEntityEntity")) return 0;

            if (SEAT_CHANNEL_ACC == null) {
                if (SEAT_CLASS_CACHED == null) {
                    SEAT_CLASS_CACHED = Class.forName("net.mcreator.valkyrienwarium.entity.SeatEntityEntity");
                }
                Object raw = SEAT_CLASS_CACHED.getField("DATA_Channel").get(null);
                SEAT_CHANNEL_ACC = (net.minecraft.network.syncher.EntityDataAccessor<Integer>) raw;
            }

            Integer ch = v.getEntityData().get(SEAT_CHANNEL_ACC);
            if (ch == null) return 0;
            int c = ch;
            if (c < 0) c = 0;
            if (c > 9) c = 9;
            return c;
        } catch (Throwable t) {
            return 0;
        }
    }

    // -------------------------
    // Roll/Pitch accessors + render
    // -------------------------
    @SuppressWarnings("unchecked")
    private static Integer readSeatRoll(Entity seat) {
        try {
            if (SEAT_CLS == null) SEAT_CLS = Class.forName("net.mcreator.valkyrienwarium.entity.SeatEntityEntity");
            if (ACC_ROLL == null) ACC_ROLL = (net.minecraft.network.syncher.EntityDataAccessor<Integer>) SEAT_CLS.getField("DATA_Roll").get(null);
            return seat.getEntityData().get(ACC_ROLL);
        } catch (Throwable t) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static Integer readSeatPitch(Entity seat) {
        try {
            if (SEAT_CLS == null) SEAT_CLS = Class.forName("net.mcreator.valkyrienwarium.entity.SeatEntityEntity");
            if (ACC_PITCH == null) ACC_PITCH = (net.minecraft.network.syncher.EntityDataAccessor<Integer>) SEAT_CLS.getField("DATA_Pitch").get(null);
            return seat.getEntityData().get(ACC_PITCH);
        } catch (Throwable t) {
            return null;
        }
    }

    // -------------------------
    // VS ship attitude (pitch/roll) from ship transform
    // -------------------------

    private static final class Attitude {
        final int pitchDeg;
        final int rollDeg;
        Attitude(int pitchDeg, int rollDeg) {
            this.pitchDeg = pitchDeg;
            this.rollDeg = rollDeg;
        }
    }

    /**
     * Computes aircraft-style attitude:
     *  - Pitch: nose up/down relative to horizon.
     *  - Roll: bank angle around the ship's forward axis.
     */
    private static Attitude readVsShipAttitude(Player player, BlockPos fallbackBlockPos) {
        try {
            if (player == null) return null;

            Level level = player.level();
            if (level == null) return null;

            // Try resolving via the player (most reliable when seated/controlling).
            Ship ship = ValkyrienSkies.getShipManagingEntity(player);

            // If that fails, try the vehicle entity (some seats aren't managed directly).
            if (ship == null && player.getVehicle() != null) {
                ship = ValkyrienSkies.getShipManagingEntity(player.getVehicle());
            }

            // Final fallback: resolve from a known block position on the ship (control node).
            if (ship == null && fallbackBlockPos != null) {
                ship = ValkyrienSkies.getShipManagingBlock(level, fallbackBlockPos);
            }
            if (ship == null) return null;

            ShipTransform tx = ship.getTransform();
            if (tx == null) return null;

            // Copy to mutable quaternion for transforms.
            Quaterniond q = new Quaterniond(tx.getShipToWorldRotation());

            // Basis vectors in world space. (Assume ship local forward = -Z, up = +Y.)
            Vector3d forward = new Vector3d(0, 0, -1);
            Vector3d up = new Vector3d(0, 1, 0);
            q.transform(forward);
            q.transform(up);

            if (forward.lengthSquared() < 1e-9 || up.lengthSquared() < 1e-9) return null;
            forward.normalize();
            up.normalize();

            // Pitch: angle between forward and horizontal plane.
            double horiz = Math.sqrt(forward.x * forward.x + forward.z * forward.z);
            double pitchRad = Math.atan2(forward.y, horiz);

            // Roll: signed bank angle of 'up' around 'forward' relative to world up.
            Vector3d worldUp = new Vector3d(0, 1, 0);
            Vector3d rightHoriz = worldUp.cross(forward, new Vector3d());
            double rhLen2 = rightHoriz.lengthSquared();
            if (rhLen2 < 1e-9) {
                // Forward is too close to vertical; roll is ill-defined.
                return new Attitude((int) Math.round(Math.toDegrees(pitchRad)), 0);
            }
            rightHoriz.normalize();

            // Up vector that would correspond to zero roll for this forward direction.
            Vector3d upNoRoll = forward.cross(rightHoriz, new Vector3d()).normalize();

            // Roll = atan2( dot(up, rightHoriz), dot(up, upNoRoll) )
            double sin = up.dot(rightHoriz);
            double cos = up.dot(upNoRoll);
            double rollRad = Math.atan2(sin, cos);

            int pitchDeg = (int) Math.round(Math.toDegrees(pitchRad));
            int rollDeg = (int) Math.round(Math.toDegrees(rollRad));

            return new Attitude(pitchDeg, rollDeg);
        } catch (Throwable ignored) {
            return null;
        }
    }

    // Roll indicator: small tick arc centered under the compass.
    private static void renderRollIndicator(GuiGraphics gg, int sw, int y, int rollDeg) {
        // Clamp to +/-60 for display
        int roll = Math.max(-60, Math.min(60, rollDeg));
        int cx = sw / 2;
        int width = 140;
        int left = cx - width / 2;
        int right = cx + width / 2;
        int baseY = y;

        // baseline
        gg.fill(left, baseY, right, baseY + 1, 0x80FFFFFF);

        // ticks every 15 degrees
        for (int d = -60; d <= 60; d += 15) {
            int x = cx + (d * (width / 120));
            int h = (d % 30 == 0) ? 8 : 5;
            gg.fill(x, baseY - h, x + 1, baseY + 1, 0xFFFFFFFF);
        }

        // moving caret based on roll
        int caretX = cx + (roll * (width / 120));
        gg.fill(caretX - 1, baseY - 12, caretX + 1, baseY - 2, hudColor);
    }

    // Pitch indicator: simple ladder near screen center.
    private static void renderPitchIndicator(GuiGraphics gg, int sw, int sh, int pitchDeg) {
        int cx = sw / 2;
        int cy = sh / 2 + 20;
        int pitch = Math.max(-45, Math.min(45, pitchDeg));

        // Map pitch degrees to pixels (2px per degree)
        int offsetY = (int) (-pitch * 2.0);

        // center marker
        gg.fill(cx - 10, cy, cx + 10, cy + 1, hudColor);
        gg.fill(cx, cy - 10, cx + 1, cy + 10, hudColor);

        // ladder lines every 10 degrees
        for (int d = -30; d <= 30; d += 10) {
            int y = cy + offsetY + (int) (d * 2.0);
            int len = (d % 20 == 0) ? 26 : 18;
            gg.fill(cx - len, y, cx + len, y + 1, 0xB0FFFFFF);
        }
    }
}
