package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.registries.ForgeRegistries;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class RadarSlugFilterClient {

    private RadarSlugFilterClient() {}

    // Seat entity class name (MCreator)
    private static final String SEAT_CLASS = "net.mcreator.valkyrienwarium.entity.SeatEntityEntity";

    // PERFORMANCE: cache seat reflection lookups (EntityDataAccessor fields)
    private static final Map<String, EntityDataAccessor<Integer>> SEAT_INT_ACCESSORS = new HashMap<>();
    private static Class<?> SEAT_CLASS_CACHED = null;

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent e) {
        e.enqueueWork(() -> {
            // Deterministic HUD registration
            MinecraftForge.EVENT_BUS.addListener(RadarSlugFilterClient.Hud::onRenderGuiOverlay);

            // Whenever S2C list arrives: always update cache (HUD), update screen if open
            RadarSlugFilterFeature.ClientBridge.install((pos, slugs) -> {
                RadarSlugFilterFeature.ClientCache.put(pos, slugs);
                Minecraft mc = Minecraft.getInstance();
                if (mc.screen instanceof RadarSlugFilterClient.Screen s) {
                    // Storage is keyed by control-node position, not radar block pos
                    if (s.getKeyPos() != null && s.getKeyPos().equals(pos)) {
                        s.setSlugs(slugs);
                    }
                }
            });

            // Available ships list for GUI
            RadarSlugFilterFeature.ClientBridge.installShips(shipSlugs -> {
                Minecraft mc = Minecraft.getInstance();
                if (mc.screen instanceof RadarSlugFilterClient.Screen s) {
                    s.setAvailableShips(shipSlugs);
                }
            });
        });
    }

    // ------------------------------------------------------------
    // GUI Screen (your existing filter UI)
    // ------------------------------------------------------------
    public static final class Screen extends AbstractContainerScreen<RadarSlugFilterFeature.RadarMenu> {
        private List<String> slugs = new ArrayList<>();
        private List<String> availableShips = new ArrayList<>();

        // Control-node key used for storage/lookup (server keys friendly list by control node position).
        private BlockPos keyPos;

        private int listX, listY, listW, listH;
        private int shipListX, shipListY, shipListW, shipListH;

        public Screen(RadarSlugFilterFeature.RadarMenu menu, Inventory inv, Component title) {
            super(menu, inv, title);
            this.imageWidth = 250;
            this.imageHeight = 220;
        }

        @Override
        protected void init() {
            super.init();

            int left = this.leftPos;
            int top = this.topPos;

            listX = left + 12;
            listY = top + 30;
            listW = 100;
            listH = 175;

            shipListX = left + 120;
            shipListY = top + 30;
            shipListW = 120;
            shipListH = 175;

            // Resolve control-node key from the radar block BE on the client.
            // If the radar is not linked yet, we fall back to the radar block pos.
            this.keyPos = resolveControlKeyClient(menu.radarPos);

            RadarSlugFilterFeature.NET.sendToServer(new RadarSlugFilterFeature.ReqListC2S(keyPos));
            RadarSlugFilterFeature.NET.sendToServer(new RadarSlugFilterFeature.ReqShipsC2S());
        }

        public BlockPos getKeyPos() {
            return keyPos;
        }

        private BlockPos resolveControlKeyClient(BlockPos radarBlockPos) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return radarBlockPos;
            var be = mc.level.getBlockEntity(radarBlockPos);
            if (be == null) return radarBlockPos;
            CompoundTag pt = be.getPersistentData();
            if (pt.contains("ControlX") && pt.contains("ControlY") && pt.contains("ControlZ")) {
                int x = (int) Math.floor(pt.getDouble("ControlX"));
                int y = (int) Math.floor(pt.getDouble("ControlY"));
                int z = (int) Math.floor(pt.getDouble("ControlZ"));
                return new BlockPos(x, y, z);
            }
            return radarBlockPos;
        }

        public void setSlugs(List<String> list) {
            this.slugs = new ArrayList<>(list);
        }

        public void setAvailableShips(List<String> list) {
            this.availableShips = new ArrayList<>(list);
        }

        @Override
        protected void renderBg(GuiGraphics gg, float partialTick, int mouseX, int mouseY) {
            gg.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xAA000000);
            gg.fill(listX, listY, listX + listW, listY + listH, 0x33000000);
            gg.fill(shipListX, shipListY, shipListX + shipListW, shipListY + shipListH, 0x330000FF);
        }

        @Override
        public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
            renderBackground(gg);
            super.render(gg, mouseX, mouseY, partialTick);

            gg.drawString(font, "Filter List", listX, topPos + 20, 0xFFFFFF, false);
            gg.drawString(font, "Loaded Ships (+)", shipListX, topPos + 20, 0xFFFFFF, false);

            int y = listY + 6;
            for (String s : slugs) {
                boolean hovered = (mouseX >= listX && mouseX <= listX + listW && mouseY >= y && mouseY < y + 12);
                int color = hovered ? 0xFFFFFF : 0xFF5555;
                if (hovered) gg.fill(listX, y, listX + listW, y + 12, 0x44FFFFFF);
                gg.drawString(font, "X " + s, listX + 4, y, color, false);
                y += 12;
                if (y > listY + listH - 10) break;
            }

            y = shipListY + 6;
            for (String s : availableShips) {
                boolean hovered = (mouseX >= shipListX && mouseX <= shipListX + shipListW && mouseY >= y && mouseY < y + 12);
                int color = slugs.contains(s) ? (hovered ? 0xEEEEEE : 0xAAAAAA) : (hovered ? 0xFFFFFF : 0x55FF55);
                if (hovered) gg.fill(shipListX, y, shipListX + shipListW, y + 12, 0x44FFFFFF);
                gg.drawString(font, "+ " + s, shipListX + 4, y, color, false);
                y += 12;
                if (y > shipListY + shipListH - 10) break;
            }

            renderTooltip(gg, mouseX, mouseY);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (mouseX >= listX && mouseX <= listX + listW && mouseY >= listY && mouseY <= listY + listH) {
                int idx = (int) ((mouseY - (listY + 6)) / 12.0);
                if (idx >= 0 && idx < slugs.size()) {
                    String s = slugs.get(idx);
                    RadarSlugFilterFeature.NET.sendToServer(new RadarSlugFilterFeature.RemoveSlugC2S(keyPos, s));
                    return true;
                }
            }

            if (mouseX >= shipListX && mouseX <= shipListX + shipListW && mouseY >= shipListY && mouseY <= shipListY + shipListH) {
                int idx = (int) ((mouseY - (shipListY + 6)) / 12.0);
                if (idx >= 0 && idx < availableShips.size()) {
                    String s = availableShips.get(idx);
                    if (!slugs.contains(s)) {
                        RadarSlugFilterFeature.NET.sendToServer(new RadarSlugFilterFeature.AddSlugC2S(keyPos, s));
                    }
                    return true;
                }
            }

            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        protected void renderLabels(GuiGraphics gg, int mouseX, int mouseY) {
            // no-op
        }
    }

    // ------------------------------------------------------------
    // HUD overlay
    // ------------------------------------------------------------
    public static final class Hud {

        private static final boolean DEBUG = false;

        // Rate-limit list requests
        private static final Map<BlockPos, Long> LAST_REQ_MS = new HashMap<>();



        // ---- Friendly evaluation state ----
        // NOTE: This HUD originally used the "slug allowlist" system.
        // It now uses the RadarTransponderFeature IFF result (server computed).
        private static long LAST_FRIENDLY_CHECK_TICK = -1L;
        private static boolean LAST_FRIENDLY_RESULT = false;
        private static boolean LAST_EXTERNAL_FRIENDLY = false;
        private static long LAST_IFF_REQUEST_TICK = -1L;
        private static String LAST_CHECKED_SLUG = null; // kept for debug text

        /** Called by RadarTransponderClient when the server replies with an IFF result. */
        public static void setExternalFriendlyResult(boolean friendly) {
            LAST_EXTERNAL_FRIENDLY = friendly;
        }

        // Debug (optional)
        private static int DEBUG_SHIP_COUNT = -1;
        private static String DEBUG_SHIP_CLASS = null;
        private static String DEBUG_SHIPWORLD_CLASS = null;
        private static String DEBUG_VEC_METHOD = null;

        // Radar blocks supported
        private static final ResourceLocation SMALL_RADAR = new ResourceLocation("crusty_chunks", "small_radar");
        private static final ResourceLocation MODULAR_CORE = new ResourceLocation("crusty_chunks", "modular_radar_core");
        private static final ResourceLocation LARGE_RADAR = new ResourceLocation("crusty_chunks", "large_radar");
        private static final ResourceLocation VS_WARIUM_SMALL_RADAR = new ResourceLocation("valkyrien_warium", "small_radar");
        private static final ResourceLocation VS_WARIUM_MODULAR_CORE = new ResourceLocation("valkyrien_warium", "modular_radar_core");

        // 25 m/s ≈ 1.25 blocks/tick (assumes VS velocity is blocks/tick; 20 ticks/sec)
        private static final double MIN_SPEED_25_MS = 1.25;

        public static void onRenderGuiOverlay(RenderGuiOverlayEvent.Post e) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null) return;

            GuiGraphics gg = e.getGuiGraphics();

            Entity vehicle = mc.player.getVehicle();
            if (vehicle == null || !isSeat(vehicle)) {
                resetFriendlyCache();
                return;
            }
            if (DEBUG) {
                long gt = mc.level.getGameTime();
                if ((gt % 20L) == 0L) {
                    mc.player.displayClientMessage(
                            Component.literal("[RADARDBG] overlay=RUN seat=" + vehicle.getClass().getName()),
                            true
                    );
                }
            }
            // PERFORMANCE: Do NOT scan blocks around the seat every frame.
            // WariumVS already stores the linked radar position on the seat persistent data (ControlX/Y/Z).
            BlockPos radarPos = readRadarPosFromSeat(vehicle);
            if (radarPos == null) {
                resetFriendlyCache();
                return;
            }

            // Convert to true world-space if the seat provides shipyard-space coordinates.
            radarPos = toWorldBlockPosIfPossible(mc.level, radarPos);

            if (DEBUG) {
                long gt = mc.level.getGameTime();
                if ((gt % 20L) == 0L) {
                    mc.player.displayClientMessage(
                            Component.literal("[RADARDBG] radarPos=" + radarPos),
                            true
                    );
                }
            }


            requestListIfNeeded(radarPos);

            // LOCK GATE: no ship work unless locked
            Integer targets = readSeatInt(vehicle, "DATA_Targets");
            Integer selected = readSeatInt(vehicle, "DATA_SelectedTarget");
            boolean lockActive = (targets != null && selected != null && targets > 0 && selected > 0);

            if (!lockActive) {
                resetFriendlyCache();
                return;
            }

            Integer tx = readSeatInt(vehicle, "DATA_TargetX");
            Integer ty = readSeatInt(vehicle, "DATA_TargetY");
            Integer tz = readSeatInt(vehicle, "DATA_TargetZ");
            if (tx == null || ty == null || tz == null) {
                resetFriendlyCache();
                return;
            }
            BlockPos targetPos = new BlockPos(tx, ty, tz);
            // Convert to true world-space if VS is present (distance-independent IFF on servers).
            targetPos = toWorldBlockPosIfPossible(mc.level, targetPos);

            // Only evaluate at low frequency while locked (performance)
            long gameTick = mc.level.getGameTime();
            boolean isCheckTick = (gameTick % 20L) == 0L;
            boolean alreadyCheckedThisTick = (LAST_FRIENDLY_CHECK_TICK == gameTick);

            if (isCheckTick && !alreadyCheckedThisTick) {
                LAST_FRIENDLY_CHECK_TICK = gameTick;

                // NEW: Ask server to compare transponder codes.
                // radarPos here is the seat-provided control-key position (ControlX/Y/Z).
                if (LAST_IFF_REQUEST_TICK != gameTick) {
                    LAST_IFF_REQUEST_TICK = gameTick;
                    RadarTransponderFeature.NET.sendToServer(new RadarTransponderFeature.CheckIffC2S(radarPos, targetPos));
                }

                // Use the last server-provided result.
                LAST_FRIENDLY_RESULT = LAST_EXTERNAL_FRIENDLY;

                // Keep slug debug populated (optional).
                LAST_CHECKED_SLUG = null;
            }

            if (DEBUG) {
                int x = 5, y = 5, line = 10;
                int OK = 0x00FF00, BAD = 0xFF5555, WARN = 0xFFFF55, INFO = 0xFFFFFF;
                gg.drawString(mc.font, "Slug=" + LAST_CHECKED_SLUG, x, y, WARN, false); y += line;
                gg.drawString(mc.font, "Friendly=" + LAST_FRIENDLY_RESULT, x, y, LAST_FRIENDLY_RESULT ? OK : BAD, false); y += line;
                gg.drawString(mc.font, "Ships=" + DEBUG_SHIP_COUNT + " ShipClass=" + DEBUG_SHIP_CLASS, x, y, INFO, false); y += line;
                gg.drawString(mc.font, "ShipWorld=" + DEBUG_SHIPWORLD_CLASS, x, y, INFO, false); y += line;
                gg.drawString(mc.font, "VecMethod=" + DEBUG_VEC_METHOD, x, y, INFO, false); y += line;
            }

            if (LAST_FRIENDLY_RESULT) {
                int sw = mc.getWindow().getGuiScaledWidth();
                int sh = mc.getWindow().getGuiScaledHeight();

                // Move text UP to avoid radar lock distance HUD
                int y = sh - 70;

                // Blink: 4 ticks ON, 4 ticks OFF
                long t = mc.level.getGameTime();
                boolean show = ((t / 4L) % 2L) == 0L;
                if (!show) return;

                String text = "⚠ FRIENDLY ⚠";

                // Main pass
                gg.drawCenteredString(mc.font, text, sw / 2, y, 0x00FF00);
            }

        }

        private static void resetFriendlyCache() {
            LAST_FRIENDLY_CHECK_TICK = -1L;
            LAST_FRIENDLY_RESULT = false;
            LAST_EXTERNAL_FRIENDLY = false;
            LAST_IFF_REQUEST_TICK = -1L;
            LAST_CHECKED_SLUG = null;
        }

        private static boolean isSeat(Entity e) {
            try {
                return Class.forName(SEAT_CLASS).isInstance(e);
            } catch (Throwable t) {
                return false;
            }
        }

        private static void requestListIfNeeded(BlockPos radarPos) {
            if (RadarSlugFilterFeature.ClientCache.has(radarPos)) return;

            long now = System.currentTimeMillis();
            long last = LAST_REQ_MS.getOrDefault(radarPos, 0L);
            if (now - last < 1500L) return;
            LAST_REQ_MS.put(radarPos, now);

            RadarSlugFilterFeature.NET.sendToServer(new RadarSlugFilterFeature.ReqListC2S(radarPos));
        }

        @SuppressWarnings("unchecked")
        private static Integer readSeatInt(Entity seat, String field) {
            try {
                // Cache accessors so we don't do Class.forName/getField every call.
                EntityDataAccessor<Integer> acc = SEAT_INT_ACCESSORS.get(field);
                if (acc == null) {
                    Class<?> cls = SEAT_CLASS_CACHED;
                    if (cls == null) cls = (SEAT_CLASS_CACHED = Class.forName(SEAT_CLASS));
                    Object raw = cls.getField(field).get(null);
                    acc = (EntityDataAccessor<Integer>) raw;
                    SEAT_INT_ACCESSORS.put(field, acc);
                }

                return seat.getEntityData().get(acc);
            } catch (Throwable t) {
                return null;
            }
        }
        @SuppressWarnings("unchecked")
        private static <T> EntityDataAccessor<T> reportedCast(Object acc) {
            return (EntityDataAccessor<T>) acc;
        }

        // --- Seat-linked radar pos (ControlX/Y/Z) ---
        private static BlockPos readRadarPosFromSeat(Entity seat) {
            try {
                CompoundTag pt = seat.getPersistentData();
                if (pt != null && pt.contains("ControlX") && pt.contains("ControlY") && pt.contains("ControlZ")) {
                    int x = (int) Math.floor(pt.getDouble("ControlX"));
                    int y = (int) Math.floor(pt.getDouble("ControlY"));
                    int z = (int) Math.floor(pt.getDouble("ControlZ"));
                    return new BlockPos(x, y, z);
                }
            } catch (Throwable ignored) {}

            // Fallback: use the seat entity’s position as the “radar key”.
            // This ensures the HUD logic still runs and the allowlist can still be used.
            return seat.blockPosition();

        }

        // --- VS ship slug lookup using ship-managing-pos (no ship iteration) ---
        private static Method VS_GET_SHIP_MANAGING_POS;
        private static Method VS_TO_WORLD_COORDS;
        private static Method VS_GET_SHIPS_INTERSECTING;

        private static String tryGetShipSlugManagingPos(Level level, BlockPos pos) {
            try {
                // IMPORTANT:
                // Seat target coordinates (DATA_TargetX/Y/Z) are not guaranteed to be inside a ship's managed block AABB.
                // Using getShipManagingPos/getLoadedShipManagingPos can legitimately return null.
                // Instead, find the ship whose WORLD AABB intersects a small box around the target point.

                BlockPos worldPos = toWorldBlockPosIfPossible(level, pos);

                // Try strict managing-pos first (fast path) in case the point is inside a ship.
                Object ship = getShipManagingPos(level, worldPos);

                // Fallback: expand an AABB around the target point and ask VS for ships intersecting.
                if (ship == null) {
                    ship = findShipByIntersectingAabb(level, worldPos);
                }

                if (ship == null) {
                    DEBUG_SHIP_CLASS = null;
                    DEBUG_SHIPWORLD_CLASS = worldPos.toShortString();
                    return null;
                }

                DEBUG_SHIP_CLASS = ship.getClass().getName();
                DEBUG_SHIPWORLD_CLASS = worldPos.toShortString();
                // Prefer slug-like identifiers.
                String slug = tryMethods(ship, "getSlug", "slug", "getShipSlug", "getName", "getShipName");
                if (slug != null) return slug;

                // Fallback: some VS objects expose a 'slug' field.
                slug = tryField(ship, "slug");
                if (slug != null) return slug;
                slug = tryField(ship, "name");
                if (slug != null) return slug;

                // Last resort: id (won't match allowlist, but useful for debugging)
                return tryMethods(ship, "getId");
            } catch (Throwable t) {
                return null;
            }
        }

        private static Object findShipByIntersectingAabb(Level level, BlockPos worldPos) {
            try {
                // Resolve VSGameUtilsKt.getShipsIntersecting(Level, AABB)
                if (VS_GET_SHIPS_INTERSECTING == null) {
                    Class<?> clazz = Class.forName("org.valkyrienskies.mod.common.VSGameUtilsKt");
                    VS_GET_SHIPS_INTERSECTING = clazz.getMethod("getShipsIntersecting", Level.class, net.minecraft.world.phys.AABB.class);
                    VS_GET_SHIPS_INTERSECTING.setAccessible(true);
                }
                if (VS_GET_SHIPS_INTERSECTING == null) return null;

                // Expand radius until we find a ship.
                // With 5-15 ships loaded, this is cheap because:
                //  - we only call this once per second while locked
                //  - the AABB query is internal and efficient
                double cx = worldPos.getX() + 0.5;
                double cy = worldPos.getY() + 0.5;
                double cz = worldPos.getZ() + 0.5;

                double r = 1.5; // start tight
                for (int i = 0; i < 6; i++) { // up to ~48 block radius
                    net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(
                            cx - r, cy - r, cz - r,
                            cx + r, cy + r, cz + r
                    );
                    Object iterable = VS_GET_SHIPS_INTERSECTING.invoke(null, level, box);
                    if (iterable instanceof Iterable<?> it) {
                        for (Object ship : it) {
                            if (ship != null) {
                                DEBUG_VEC_METHOD = "VSGameUtilsKt.getShipsIntersecting";
                                return ship;
                            }
                        }
                    }
                    r *= 2.0;
                }
            } catch (Throwable ignored) {
                // keep null
            }
            return null;
        }

        private static BlockPos toWorldBlockPosIfPossible(Level level, BlockPos pos) {
            try {
                if (VS_TO_WORLD_COORDS == null) {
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
                        VS_TO_WORLD_COORDS = clazz.getMethod("toWorldCoordinates", Level.class, net.minecraft.world.phys.Vec3.class);
                        VS_TO_WORLD_COORDS.setAccessible(true);
                    }
                }

                if (VS_TO_WORLD_COORDS != null) {
                    net.minecraft.world.phys.Vec3 in = new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                    Object out = VS_TO_WORLD_COORDS.invoke(null, level, in);
                    if (out instanceof net.minecraft.world.phys.Vec3 v) {
                        return new BlockPos((int)Math.floor(v.x), (int)Math.floor(v.y), (int)Math.floor(v.z));
                    }
                }
            } catch (Throwable ignored) {}
            return pos;
        }

        private static Object getShipManagingPos(Level level, BlockPos pos) throws Exception {
            if (VS_GET_SHIP_MANAGING_POS == null) {
                Class<?> clazz = Class.forName("org.valkyrienskies.mod.common.VSGameUtilsKt");
                // Prefer getShipManagingPos(Level, BlockPos)
                try {
                    VS_GET_SHIP_MANAGING_POS = clazz.getMethod("getShipManagingPos", Level.class, BlockPos.class);
                } catch (NoSuchMethodException ignored) {
                    // Scan for any static (Level, BlockPos)
                    for (Method mm : clazz.getDeclaredMethods()) {
                        if (!java.lang.reflect.Modifier.isStatic(mm.getModifiers())) continue;
                        if (mm.getParameterCount() != 2) continue;
                        if (mm.getParameterTypes()[0] == Level.class && mm.getParameterTypes()[1] == BlockPos.class) {
                            mm.setAccessible(true);
                            VS_GET_SHIP_MANAGING_POS = mm;
                            break;
                        }
                    }
                }
            }
            return (VS_GET_SHIP_MANAGING_POS == null) ? null : VS_GET_SHIP_MANAGING_POS.invoke(null, level, pos);
        }

        private static String tryMethods(Object obj, String... names) {
            for (String n : names) {
                try {
                    Method m = obj.getClass().getMethod(n);
                    m.setAccessible(true);
                    Object out = m.invoke(obj);
                    if (out != null) return out.toString();
                } catch (Throwable ignored) {}
            }
            return null;
        }

        private static String tryField(Object obj, String field) {
            try {
                java.lang.reflect.Field f = obj.getClass().getDeclaredField(field);
                f.setAccessible(true);
                Object out = f.get(obj);
                return out == null ? null : out.toString();
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static Object tryMethodObj(Object obj, String name) {
            try {
                Method m = obj.getClass().getMethod(name);
                m.setAccessible(true);
                return m.invoke(obj);
            } catch (Throwable ignored) {
                return null;
            }
        }

        private static boolean looksLikeVec3(Object o) {
            double x = extractCoord(o, "x");
            double y = extractCoord(o, "y");
            double z = extractCoord(o, "z");
            return !(Double.isNaN(x) || Double.isNaN(y) || Double.isNaN(z));
        }

        private static double extractCoord(Object posObj, String axis) {
            try {
                Method m = posObj.getClass().getMethod("get" + axis.toUpperCase(Locale.ROOT));
                Object v = m.invoke(posObj);
                if (v instanceof Number num) return num.doubleValue();
            } catch (Throwable ignored) {}

            try {
                Method m = posObj.getClass().getMethod(axis);
                Object v = m.invoke(posObj);
                if (v instanceof Number num) return num.doubleValue();
            } catch (Throwable ignored) {}

            try {
                Field f = posObj.getClass().getField(axis);
                Object v = f.get(posObj);
                if (v instanceof Number num) return num.doubleValue();
            } catch (Throwable ignored) {}

            return Double.NaN;
        }

        // Removed: getLoadedShipsClient() and all-ship iteration (major FPS win)
    }
}
