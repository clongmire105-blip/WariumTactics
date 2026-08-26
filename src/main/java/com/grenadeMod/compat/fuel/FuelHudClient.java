package com.grenadeMod.compat.fuel;

import com.grenadeMod.compat.ModNetworking;
import com.grenadeMod.compat.aws.MissileWarningHudClient;
import com.grenadeMod.compat.hud.VehicleHudState;
import com.grenadeMod.compat.hud.HudFeatureConfig;
import com.grenadeMod.compat.rscamera.RsCameraClientState;
import com.grenadeMod.compat.tvmissile.TvMissileClientState;
import com.grenadeMod.compat.radar.SmallRadarHudClient;
import com.grenadeMod.compat.weapon.RequestWeaponHudC2SPacket;
import com.grenadeMod.grenadeMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.mcreator.valkyrienwarium.entity.SeatEntityEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.core.api.ships.properties.ShipTransform;
import org.valkyrienskies.mod.api.ValkyrienSkies;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public class FuelHudClient {

    private static final ResourceLocation CONTROL_SEAT_ID = new ResourceLocation("valkyrien_warium", "control_seat");
    private static final ResourceLocation HUD_RENDER_OVERLAY = VanillaGuiOverlay.HOTBAR.id();

    // Default HUD color (ARGB). Can be overridden per vehicle control node via HudColor.
    private static final int DEFAULT_HUD_COLOR = 0xFF55FF55;
    private static int hudColor = DEFAULT_HUD_COLOR;
    private static boolean hudEnabled = true;
    private static int hudFeatureMask = HudFeatureConfig.ALL;

    private static long lastRequestGameTime = -9999;
    private static long lastWeaponReqGameTime = -9999;

    // Tick-owned active control node. Render path only reads this cached value.
    private static BlockPos activeControlPos = null;

    // Cached render strings built once per client tick.
    private static String cachedXLine = "";
    private static String cachedYLine = "";
    private static String cachedZLine = "";
    private static String cachedPitchLine = null;
    private static String cachedRollLine = null;
    private static String cachedSpeedLine = "SPD   0.0 m/s";
    private static String cachedExternalFuelLine = null;
    private static final List<String> cachedFuelLines = new ArrayList<>();

    // Cache seat accessors once; WariumVS is a hard dependency in this project.
    private static final EntityDataAccessor<Integer> ACC_ROLL = SeatEntityEntity.DATA_Roll;
    private static final EntityDataAccessor<Integer> ACC_PITCH = SeatEntityEntity.DATA_Pitch;
    private static final EntityDataAccessor<Integer> SEAT_CHANNEL_ACC = SeatEntityEntity.DATA_Channel;

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            clearHudState();
            return;
        }

        Player player = mc.player;
        if (TvMissileClientState.isViewing()) {
            clearHudState();
            return;
        }
        BlockPos controlPos = resolveLinkedControlPos(player);
        if (controlPos == null) {
            clearHudState();
            return;
        }

        activeControlPos = controlPos.immutable();

        // Pull HUD color/enabled from the linked vehicle control node BE.
        try {
            var be = mc.level.getBlockEntity(activeControlPos);
            if (be != null) {
                var tag = be.getPersistentData();
                hudColor = tag.contains("HudColor") ? tag.getInt("HudColor") : DEFAULT_HUD_COLOR;
                hudEnabled = !tag.contains("HudEnabled") || tag.getBoolean("HudEnabled");
                hudFeatureMask = tag.contains("HudFeatureMask")
                        ? HudFeatureConfig.sanitize(tag.getInt("HudFeatureMask"))
                        : HudFeatureConfig.ALL;
            } else {
                hudColor = DEFAULT_HUD_COLOR;
                hudEnabled = true;
                hudFeatureMask = HudFeatureConfig.ALL;
            }
        } catch (Throwable ignored) {
            hudColor = DEFAULT_HUD_COLOR;
            hudEnabled = true;
            hudFeatureMask = HudFeatureConfig.ALL;
        }

        // Update local telemetry estimates once per tick.
        VehicleHudState.update(player);
        rebuildCachedHudText(mc, player, activeControlPos);

        // No need to spam server or keep stale state if this HUD is disabled.
        if (!hudEnabled) {
            FuelClientState.clear();
            return;
        }

        long gt = mc.level.getGameTime();

        // Throttle fuel summary requests or refresh immediately when control node changes.
        if ((isFeatureEnabled(HudFeatureConfig.FUEL) || isFeatureEnabled(HudFeatureConfig.TRANSPONDER))
                && (gt - lastRequestGameTime >= 20
                || FuelClientState.lastControlPos == null
                || !FuelClientState.lastControlPos.equals(activeControlPos))) {
            ModNetworking.INSTANCE.sendToServer(new RequestFuelSummaryC2SPacket(activeControlPos));
            lastRequestGameTime = gt;
        }

        // The turret indicator needs a smoother cadence than the text-only weapon snapshot.
        int weaponRequestInterval = isFeatureEnabled(HudFeatureConfig.TURRET_INDICATOR) ? 5 : 20;
        if ((isFeatureEnabled(HudFeatureConfig.WEAPONS) || isFeatureEnabled(HudFeatureConfig.TURRET_INDICATOR))
                && gt - lastWeaponReqGameTime >= weaponRequestInterval) {
            int ch = readSeatChannelIfPossible(player);
            ModNetworking.INSTANCE.sendToServer(new RequestWeaponHudC2SPacket(activeControlPos, ch));
            lastWeaponReqGameTime = gt;
        }

        // Small radar minimap HUD: lightweight snapshot request, no world/area scan on the client.
        if (isFeatureEnabled(HudFeatureConfig.RADAR)) {
            SmallRadarHudClient.tick(mc, activeControlPos);
        } else {
            SmallRadarHudClient.clear();
        }

        // Linked missile-warning HUD: display only; warning block still performs native WariumVS detection.
        if (isFeatureEnabled(HudFeatureConfig.MISSILE_WARNING)) {
            MissileWarningHudClient.tick(mc, activeControlPos);
        } else {
            MissileWarningHudClient.clear();
        }
    }

    @SubscribeEvent
    public static void onRenderOverlay(RenderGuiOverlayEvent.Post event) {
        if (event.getOverlay() == null || !event.getOverlay().id().equals(HUD_RENDER_OVERLAY)) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (RsCameraClientState.isViewing() || TvMissileClientState.isViewing()) return;
        if (activeControlPos == null || !hudEnabled) return;

        GuiGraphics gg = event.getGuiGraphics();
        Font font = mc.font;

        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();

        // -------------------------
        // Compass tape (top-center)
        // -------------------------
        if (isFeatureEnabled(HudFeatureConfig.COMPASS)) {
            renderCompassTape(gg, font, sw, 8, VehicleHudState.headingDeg);
        }

        // Linked missile warning text, centered just below the compass tape.
        if (isFeatureEnabled(HudFeatureConfig.MISSILE_WARNING)) {
            MissileWarningHudClient.renderHud(gg, font, sw, hudColor);
        }

        // -------------------------
        // Coordinates (under compass-left) + Pitch/Roll/Speed (under compass-right)
        // -------------------------
        int compassCenterX = sw / 2;
        int compassPixelsPerDegree = 2;
        int compassSpanDeg = 60;
        int compassHalfWidthPx = compassSpanDeg * compassPixelsPerDegree;
        int compassLeftEndX = compassCenterX - compassHalfWidthPx;
        int compassRightEndX = compassCenterX + compassHalfWidthPx;

        int lineH = font.lineHeight + 2;
        int infoBaseY = 46;

        if (isFeatureEnabled(HudFeatureConfig.COORDINATES)) {
            gg.drawString(font, cachedXLine, compassLeftEndX, infoBaseY, hudColor, true);
            gg.drawString(font, cachedYLine, compassLeftEndX, infoBaseY + lineH, hudColor, true);
            gg.drawString(font, cachedZLine, compassLeftEndX, infoBaseY + (2 * lineH), hudColor, true);
        }

        int attitudeWidth = Math.max(
                Math.max(cachedPitchLine == null ? 0 : font.width(cachedPitchLine),
                        cachedRollLine == null ? 0 : font.width(cachedRollLine)),
                font.width(cachedSpeedLine));
        int attitudeLeftX = compassRightEndX - attitudeWidth;
        if (isFeatureEnabled(HudFeatureConfig.ATTITUDE) && cachedPitchLine != null) {
            gg.drawString(font, cachedPitchLine, attitudeLeftX, infoBaseY, hudColor, true);
        }
        if (isFeatureEnabled(HudFeatureConfig.ATTITUDE) && cachedRollLine != null) {
            gg.drawString(font, cachedRollLine, attitudeLeftX, infoBaseY + lineH, hudColor, true);
        }
        if (isFeatureEnabled(HudFeatureConfig.SPEED)) {
            gg.drawString(font, cachedSpeedLine, attitudeLeftX, infoBaseY + (2 * lineH), hudColor, true);
        }

        String transponderCode = FuelClientState.transponderCode.isBlank()
                ? "xxxx"
                : FuelClientState.transponderCode;
        String transponderLine = "XPDR [" + transponderCode + "]";
        int transponderHotbarLeft = (sw / 2) - 91;
        int transponderX = Math.max(10, transponderHotbarLeft - 170);
        if (isFeatureEnabled(HudFeatureConfig.TRANSPONDER)) {
            gg.drawString(font, transponderLine, transponderX, sh / 2, hudColor, true);
        }

        // -------------------------
        // Fuel (left of hotbar)
        // -------------------------
        int hotbarLeft = (sw / 2) - 91;
        int xLeft = Math.max(10, hotbarLeft - 170);
        int fuelY = sh - 72 - (font.lineHeight + 2);
        int fuelLineY = fuelY + (font.lineHeight + 2);

        if (isFeatureEnabled(HudFeatureConfig.FUEL)) {
            gg.drawString(font, "FUEL", xLeft, fuelY, hudColor, true);
            if (cachedExternalFuelLine != null) {
                gg.drawString(font, cachedExternalFuelLine, xLeft, fuelLineY, hudColor, true);
                fuelLineY += (font.lineHeight + 2);
            }

            for (String fuelLine : cachedFuelLines) {
                gg.drawString(font, fuelLine, xLeft, fuelLineY, hudColor, true);
                fuelLineY += (font.lineHeight + 2);
            }
        }

        // -------------------------
        // Weapons (right of hotbar)
        // -------------------------
        int wx = (sw / 2) + 92;
        int wy = sh - 72;
        if (isFeatureEnabled(HudFeatureConfig.WEAPONS)) {
            gg.drawString(font, "TGRTS: " + com.grenadeMod.compat.weapon.WeaponClientState.radarTargets, wx, wy - (font.lineHeight + 2), hudColor, true);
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

        if (isFeatureEnabled(HudFeatureConfig.TURRET_INDICATOR)) {
            int turretCenterX = attitudeLeftX + attitudeWidth + 34;
            int turretCenterY = infoBaseY + (2 * lineH) + (font.lineHeight / 2);
            renderTurretIndicator(gg, turretCenterX, turretCenterY, hudColor,
                    com.grenadeMod.compat.weapon.WeaponClientState.turretAngleDegrees);
        }

        // Non-blocking small-radar minimap. This stays out of the center view so pilots can keep flying.
        if (isFeatureEnabled(HudFeatureConfig.RADAR)) {
            SmallRadarHudClient.renderHud(gg, font, sw, sh, hudColor);
        }
    }

    private static void rebuildCachedHudText(Minecraft mc, Player player, BlockPos controlPos) {
        cachedXLine = "X " + player.getBlockX();
        cachedYLine = "Y " + player.getBlockY();
        cachedZLine = "Z " + player.getBlockZ();
        cachedSpeedLine = String.format(Locale.ROOT, "SPD  %.1f m/s", VehicleHudState.speedBps);

        cachedPitchLine = null;
        cachedRollLine = null;

        Entity seat = player.getVehicle();
        if (seat != null) {
            Attitude att = readVsShipAttitude(player, controlPos);
            // WariumVS exposes these axes opposite to the labels used by its pilot
            // HUD. Swap the sources so PITCH and ROLL describe the visible motion.
            Integer pitch = att != null ? att.rollDeg : readSeatRoll(seat);
            Integer roll = att != null ? att.pitchDeg : readSeatPitch(seat);

            if (pitch != null) {
                cachedPitchLine = "PITCH " + pitch + "°";
            }
            if (roll != null) {
                cachedRollLine = "ROLL  " + roll + "°";
            }
        }

        cachedExternalFuelLine = null;
        cachedFuelLines.clear();

        if (FuelClientState.lastControlPos == null || !FuelClientState.lastControlPos.equals(controlPos)) {
            return;
        }

        long gt = mc.level != null ? mc.level.getGameTime() : 0L;
        if (gt - FuelClientState.lastUpdateGameTime > 40L) {
            return;
        }

        if (FuelClientState.externalCapacity > 0) {
            String extId = FuelClientState.externalFluidId == null ? "empty" : FuelClientState.externalFluidId;
            String extLabel = simplifyFluidLabel(extId).toUpperCase(Locale.ROOT);
            if (extLabel.isBlank()) extLabel = "EMPTY";
            cachedExternalFuelLine = "EXTERNAL " + extLabel + " "
                    + FuelClientState.externalAmount + " / " + FuelClientState.externalCapacity + " mB";
        }

        int line = 0;
        for (Map.Entry<String, long[]> e : FuelClientState.lastSummary.entrySet()) {
            String fluidId = e.getKey();
            long amt = e.getValue()[0];
            long cap = e.getValue()[1];

            String label = simplifyFluidLabel(fluidId).toUpperCase(Locale.ROOT);
            cachedFuelLines.add(label + " " + amt + " / " + cap + " mB");
            line++;
            if (line >= 4) break;
        }

        if (cachedExternalFuelLine == null && cachedFuelLines.isEmpty()) {
            if (FuelClientState.totalCapacityAll > 0L) {
                cachedFuelLines.add("EMPTY 0 / " + FuelClientState.totalCapacityAll + " mB");
            } else {
                cachedFuelLines.add("NO SOURCE LINKED");
            }
        }
    }

    public static int currentHudColor() {
        return hudColor;
    }

    public static boolean isFeatureEnabled(int feature) {
        return hudEnabled && activeControlPos != null && (hudFeatureMask & feature) != 0;
    }

    public static boolean isHudActive() {
        return hudEnabled && activeControlPos != null;
    }

    private static void clearHudState() {
        activeControlPos = null;
        hudColor = DEFAULT_HUD_COLOR;
        hudEnabled = true;
        hudFeatureMask = HudFeatureConfig.ALL;
        cachedXLine = "";
        cachedYLine = "";
        cachedZLine = "";
        cachedPitchLine = null;
        cachedRollLine = null;
        cachedSpeedLine = "SPD   0.0 m/s";
        cachedExternalFuelLine = null;
        cachedFuelLines.clear();
        FuelClientState.clear();
        VehicleHudState.clear();
        SmallRadarHudClient.clear();
        MissileWarningHudClient.clear();
        com.grenadeMod.compat.weapon.WeaponClientState.clear();
    }

    private static void renderTurretIndicator(GuiGraphics graphics, int centerX, int centerY,
                                              int color, float angleDegrees) {
        if (!Float.isFinite(angleDegrees)) return;
        int cx = centerX;
        int cy = centerY;

        // Large hollow turret planform, kept clear of the minimap and weapon text.
        int[] px = {cx, cx + 12, cx + 8, cx - 8, cx - 12};
        int[] py = {cy - 13, cy - 4, cy + 11, cy + 11, cy - 4};
        for (int i = 0; i < px.length; i++) {
            int next = (i + 1) % px.length;
            drawHudLine(graphics, px[i], py[i], px[next], py[next], color);
        }

        double radians = Math.toRadians(angleDegrees);
        int endX = cx + (int) Math.round(Math.sin(radians) * 28.0D);
        int endY = cy - (int) Math.round(Math.cos(radians) * 28.0D);
        drawHudLine(graphics, cx, cy, endX, endY, color);
    }

    private static void drawHudLine(GuiGraphics graphics, int x0, int y0, int x1, int y1, int color) {
        int dx = Math.abs(x1 - x0);
        int sx = x0 < x1 ? 1 : -1;
        int dy = -Math.abs(y1 - y0);
        int sy = y0 < y1 ? 1 : -1;
        int error = dx + dy;
        while (true) {
            graphics.fill(x0, y0, x0 + 1, y0 + 1, color);
            if (x0 == x1 && y0 == y1) break;
            int twice = 2 * error;
            if (twice >= dy) {
                error += dy;
                x0 += sx;
            }
            if (twice <= dx) {
                error += dx;
                y0 += sy;
            }
        }
    }

    /**
     * Determines whether the player is seated in a WariumVS seat that is linked to a vehicle
     * control node. We do not scan the world around the seat. We read the seat entity's linked
     * ControlX/Y/Z key directly, and only fall back to the exact seat block position if needed.
     */
    private static BlockPos resolveLinkedControlPos(Player player) {
        Entity vehicle = player.getVehicle();
        if (!isSeatEntity(vehicle)) return null;

        BlockPos fromSeatData = readControlPosFromSeat(vehicle);
        if (fromSeatData != null) {
            return fromSeatData;
        }

        // Cheap fallback: if the entity is sitting directly on the control seat block, read that BE.
        return readControlPosFromSeatBlock(player.level(), vehicle.blockPosition());
    }

    private static boolean isSeatEntity(Entity entity) {
        if (entity == null) return false;
        String cn = entity.getClass().getName();
        return cn.endsWith("SeatEntityEntity");
    }

    private static BlockPos readControlPosFromSeat(Entity seat) {
        try {
            CompoundTag pt = seat.getPersistentData();
            if (pt != null && pt.contains("ControlX") && pt.contains("ControlY") && pt.contains("ControlZ")) {
                int x = (int) Math.floor(pt.getDouble("ControlX"));
                int y = (int) Math.floor(pt.getDouble("ControlY"));
                int z = (int) Math.floor(pt.getDouble("ControlZ"));
                return new BlockPos(x, y, z);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static BlockPos readControlPosFromSeatBlock(Level level, BlockPos seatPos) {
        try {
            if (level == null || seatPos == null) return null;

            var state = level.getBlockState(seatPos);
            var blockId = ForgeRegistries.BLOCKS.getKey(state.getBlock());
            if (blockId == null || !CONTROL_SEAT_ID.equals(blockId)) return null;

            var be = level.getBlockEntity(seatPos);
            if (be == null) return null;

            var tag = be.getPersistentData();
            if (!tag.contains("ControlX") || !tag.contains("ControlY") || !tag.contains("ControlZ")) return null;

            int x = (int) Math.floor(tag.getDouble("ControlX"));
            int y = (int) Math.floor(tag.getDouble("ControlY"));
            int z = (int) Math.floor(tag.getDouble("ControlZ"));
            return new BlockPos(x, y, z);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void drawRightAligned(GuiGraphics gg, Font font, String text, int rightX, int y, int color, boolean shadow) {
        int w = font.width(text);
        gg.drawString(font, text, rightX - w, y, color, shadow);
    }

    private static void renderCompassTape(GuiGraphics gg, Font font, int screenWidth, int y, float headingDeg) {
        int centerX = screenWidth / 2;
        int pixelsPerDegree = 2;
        int spanDeg = 60;

        gg.drawString(font, "^", centerX - (font.width("^") / 2), y, hudColor, true);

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

        String hdg = String.format(Locale.ROOT, "%03.0f", headingDeg);
        gg.drawString(font, hdg, centerX - (font.width(hdg) / 2), y + 30, hudColor, true);
    }

    private static int normalizeDeg(int deg) {
        int d = deg % 360;
        if (d < 0) d += 360;
        return d;
    }

    private static String compassLabel(int deg) {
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

    private static int readSeatChannelIfPossible(Player player) {
        try {
            Entity v = player.getVehicle();
            if (!isSeatEntity(v)) return 0;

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

    private static Integer readSeatRoll(Entity seat) {
        try {
            return seat.getEntityData().get(ACC_ROLL);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Integer readSeatPitch(Entity seat) {
        try {
            return seat.getEntityData().get(ACC_PITCH);
        } catch (Throwable t) {
            return null;
        }
    }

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

            Ship ship = ValkyrienSkies.getShipManagingEntity(player);
            if (ship == null && player.getVehicle() != null) {
                ship = ValkyrienSkies.getShipManagingEntity(player.getVehicle());
            }
            if (ship == null && fallbackBlockPos != null) {
                ship = ValkyrienSkies.getShipManagingBlock(level, fallbackBlockPos);
            }
            if (ship == null) return null;

            ShipTransform tx = ship.getTransform();
            if (tx == null) return null;

            Quaterniond q = new Quaterniond(tx.getShipToWorldRotation());

            Vector3d forward = new Vector3d(0, 0, -1);
            Vector3d up = new Vector3d(0, 1, 0);
            q.transform(forward);
            q.transform(up);

            if (forward.lengthSquared() < 1e-9 || up.lengthSquared() < 1e-9) return null;
            forward.normalize();
            up.normalize();

            double horiz = Math.sqrt(forward.x * forward.x + forward.z * forward.z);
            double pitchRad = Math.atan2(forward.y, horiz);

            Vector3d worldUp = new Vector3d(0, 1, 0);
            Vector3d rightHoriz = worldUp.cross(forward, new Vector3d());
            double rhLen2 = rightHoriz.lengthSquared();
            if (rhLen2 < 1e-9) {
                return new Attitude((int) Math.round(Math.toDegrees(pitchRad)), 0);
            }
            rightHoriz.normalize();

            Vector3d upNoRoll = forward.cross(rightHoriz, new Vector3d()).normalize();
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

    // Left in place for future use.
    @SuppressWarnings("unused")
    private static void renderRollIndicator(GuiGraphics gg, int sw, int y, int rollDeg) {
        int roll = Math.max(-60, Math.min(60, rollDeg));
        int cx = sw / 2;
        int width = 140;
        int left = cx - width / 2;
        int right = cx + width / 2;
        int baseY = y;

        gg.fill(left, baseY, right, baseY + 1, 0x80FFFFFF);

        for (int d = -60; d <= 60; d += 15) {
            int x = cx + (d * (width / 120));
            int h = (d % 30 == 0) ? 8 : 5;
            gg.fill(x, baseY - h, x + 1, baseY + 1, 0xFFFFFFFF);
        }

        int caretX = cx + (roll * (width / 120));
        gg.fill(caretX - 1, baseY - 12, caretX + 1, baseY - 2, hudColor);
    }

    // Left in place for future use.
    @SuppressWarnings("unused")
    private static void renderPitchIndicator(GuiGraphics gg, int sw, int sh, int pitchDeg) {
        int cx = sw / 2;
        int cy = sh / 2 + 20;
        int pitch = Math.max(-45, Math.min(45, pitchDeg));
        int offsetY = (int) (-pitch * 2.0);

        gg.fill(cx - 10, cy, cx + 10, cy + 1, hudColor);
        gg.fill(cx, cy - 10, cx + 1, cy + 10, hudColor);

        for (int d = -30; d <= 30; d += 10) {
            int y = cy + offsetY + (int) (d * 2.0);
            int len = (d % 20 == 0) ? 26 : 18;
            gg.fill(cx - len, y, cx + len, y + 1, 0xB0FFFFFF);
        }
    }
}
