package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import net.minecraft.world.phys.AABB;
import java.util.function.Supplier;

/**
 * Radar transponder (IFF) system:
 * - Configure a transponder code on a VS-Warium radar block using the WariumVS configure tool.
 * - When locked onto a target ship, compare local vs target transponder codes.
 */
public final class RadarTransponderFeature {

    private RadarTransponderFeature() {}

    // ------------------------------------------------------------
    // Supported radar blocks (WariumVS)
    // ------------------------------------------------------------
    public static final ResourceLocation VS_WARIUM_SMALL_RADAR = new ResourceLocation("valkyrien_warium", "small_radar");
    public static final ResourceLocation VS_WARIUM_MODULAR_CORE = new ResourceLocation("valkyrien_warium", "modular_radar_core");

    // ------------------------------------------------------------
    // Configure tool (WariumVS)
    // ------------------------------------------------------------
    private static final ResourceLocation CONFIG_TOOL_1 = new ResourceLocation("valkyrien_warium", "multi_configure_tool");
    private static final ResourceLocation CONFIG_TOOL_2 = new ResourceLocation("valkyrien_warium", "tool_configurer");

    // ------------------------------------------------------------
    // Seat entity class name (MCreator)
    // ------------------------------------------------------------
    private static final String SEAT_CLASS = "net.mcreator.valkyrienwarium.entity.SeatEntityEntity";

    // ------------------------------------------------------------
    // BlockEntity persistent data key
    // ------------------------------------------------------------
    public static final String NBT_TRANSPONDER_CODE = "wariumtactics_transponder_code";

    /**
     * Server-side cache: shipId -> transponder code.
     *
     * Why this exists:
     * The radar lock target coordinate (DATA_TargetX/Y/Z) is often not near the target ship's radar block.
     * Scanning blocks around the target point therefore becomes distance/placement dependent.
     *
     * Instead, we resolve the target *ship* from the lock coordinate using VS intersection queries,
     * then read the transponder code from this cache (populated when a radar block on that ship is configured).
     */
    private static final ConcurrentMap<Long, String> SHIP_TRANSPONDER = new ConcurrentHashMap<>();

    // ------------------------------------------------------------
    // Menu registration
    // ------------------------------------------------------------
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, grenadeMod.MODID);

    public static final RegistryObject<MenuType<TransponderMenu>> TRANSPONDER_MENU =
            MENUS.register("radar_transponder_menu", () -> IForgeMenuType.create(TransponderMenu::fromNetwork));

    public static void init(IEventBus modBus) {
        MENUS.register(modBus);
    }

    public static final class TransponderMenu extends AbstractContainerMenu {
        public final BlockPos radarPos;

        public TransponderMenu(int id, Inventory inv, BlockPos radarPos) {
            super(TRANSPONDER_MENU.get(), id);
            this.radarPos = radarPos;
        }

        public static TransponderMenu fromNetwork(int id, Inventory inv, FriendlyByteBuf buf) {
            return new TransponderMenu(id, inv, buf.readBlockPos());
        }

        @Override public boolean stillValid(Player player) { return true; }
        @Override public ItemStack quickMoveStack(Player player, int idx) { return ItemStack.EMPTY; }
    }

    // ------------------------------------------------------------
    // Networking
    // ------------------------------------------------------------
    private static final String PROTOCOL = "1";
    public static final SimpleChannel NET = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(grenadeMod.MODID, "radar_transponder"),
            () -> PROTOCOL,
            PROTOCOL::equals,
            PROTOCOL::equals
    );

    private static boolean packetsRegistered = false;

    public static void registerPacketsOnce() {
        if (packetsRegistered) return;
        packetsRegistered = true;

        int id = 0;
        NET.messageBuilder(ReqCodeC2S.class, id++)
                .encoder(ReqCodeC2S::encode).decoder(ReqCodeC2S::decode)
                .consumerMainThread(ReqCodeC2S::handle).add();

        NET.messageBuilder(SetCodeC2S.class, id++)
                .encoder(SetCodeC2S::encode).decoder(SetCodeC2S::decode)
                .consumerMainThread(SetCodeC2S::handle).add();

        NET.messageBuilder(CodeS2C.class, id++)
                .encoder(CodeS2C::encode).decoder(CodeS2C::decode)
                .consumerMainThread(CodeS2C::handleClient).add();

        NET.messageBuilder(CheckIffC2S.class, id++)
                .encoder(CheckIffC2S::encode).decoder(CheckIffC2S::decode)
                .consumerMainThread(CheckIffC2S::handle).add();

        NET.messageBuilder(IffResultS2C.class, id++)
                .encoder(IffResultS2C::encode).decoder(IffResultS2C::decode)
                .consumerMainThread(IffResultS2C::handleClient).add();
    }

    // ------------------------------------------------------------
    // Client bridge (common code server-safe)
    // ------------------------------------------------------------
    public static final class ClientBridge {
        private static CodeSink codeSink;
        private static IffSink iffSink;

        @FunctionalInterface
        public interface CodeSink { void onCode(BlockPos radarPos, String code); }

        @FunctionalInterface
        public interface IffSink { void onIffResult(boolean friendly); }

        public static void installCode(CodeSink sink) { codeSink = sink; }
        public static void installIff(IffSink sink) { iffSink = sink; }

        public static void publishCode(BlockPos pos, String code) {
            if (codeSink != null) codeSink.onCode(pos, code);
        }

        public static void publishIff(boolean friendly) {
            if (iffSink != null) iffSink.onIffResult(friendly);
        }
    }

    // ------------------------------------------------------------
    // Forge events
    // ------------------------------------------------------------
    @Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class ForgeEvents {

        @SubscribeEvent
        public static void onCommonSetup(FMLCommonSetupEvent e) {
            e.enqueueWork(RadarTransponderFeature::registerPacketsOnce);
        }

        /**
         * Open transponder GUI when right-clicking a WariumVS radar block with the configure tool.
         */
        @SubscribeEvent
        public static void onRightClick(PlayerInteractEvent.RightClickBlock e) {
            Level level = e.getLevel();
            if (level.isClientSide) return;
            if (e.getHand() != InteractionHand.MAIN_HAND) return;

            Player player = e.getEntity();
            if (player.isShiftKeyDown()) return;

            ItemStack held = player.getMainHandItem();
            if (!isConfigureTool(held)) return;

            BlockPos pos = e.getPos();
            Block block = level.getBlockState(pos).getBlock();
            ResourceLocation key = ForgeRegistries.BLOCKS.getKey(block);
            if (key == null) return;
            if (!key.equals(VS_WARIUM_SMALL_RADAR) && !key.equals(VS_WARIUM_MODULAR_CORE)) return;

            BlockEntity be = level.getBlockEntity(pos);
            if (be == null) return;

            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.SUCCESS);

            var provider = new SimpleMenuProvider(
                    (windowId, inv, p) -> new TransponderMenu(windowId, inv, pos),
                    Component.literal("Transponder")
            );
            NetworkHooks.openScreen((ServerPlayer) player, provider, buf -> buf.writeBlockPos(pos));
        }
    }

    private static boolean isConfigureTool(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        Item item = stack.getItem();
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(item);
        return Objects.equals(id, CONFIG_TOOL_1) || Objects.equals(id, CONFIG_TOOL_2);
    }

    // ------------------------------------------------------------
    // Packets
    // ------------------------------------------------------------
    public record ReqCodeC2S(BlockPos radarPos) {
        static void encode(ReqCodeC2S msg, FriendlyByteBuf buf) { buf.writeBlockPos(msg.radarPos); }
        static ReqCodeC2S decode(FriendlyByteBuf buf) { return new ReqCodeC2S(buf.readBlockPos()); }
        static void handle(ReqCodeC2S msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer sp = ctx.get().getSender();
                if (sp == null) return;

                String code = "";
                BlockEntity be = sp.level().getBlockEntity(msg.radarPos);
                if (be != null) {
                    CompoundTag pt = be.getPersistentData();
                    code = pt.getString(NBT_TRANSPONDER_CODE);
                }
                NET.send(PacketDistributor.PLAYER.with(() -> sp), new CodeS2C(msg.radarPos, code));
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public record SetCodeC2S(BlockPos radarPos, String code) {
        static void encode(SetCodeC2S msg, FriendlyByteBuf buf) {
            buf.writeBlockPos(msg.radarPos);
            buf.writeUtf(msg.code == null ? "" : msg.code, 64);
        }

        static SetCodeC2S decode(FriendlyByteBuf buf) {
            return new SetCodeC2S(buf.readBlockPos(), buf.readUtf(64));
        }

        static void handle(SetCodeC2S msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer sp = ctx.get().getSender();
                if (sp == null) return;

                BlockEntity be = sp.level().getBlockEntity(msg.radarPos);
                if (be == null) return;
                CompoundTag pt = be.getPersistentData();

                String sanitized = sanitizeCode(msg.code);
                if (sanitized.isEmpty()) {
                    pt.remove(NBT_TRANSPONDER_CODE);
                } else {
                    pt.putString(NBT_TRANSPONDER_CODE, sanitized);
                }

                be.setChanged();

                // ALSO: update ship-wide cache so IFF works regardless of where on the ship the radar lock point is.
                // If we can resolve the ship that owns this radar block, store/remove its code in the cache.
                Long shipId = tryResolveShipId(sp.level(), msg.radarPos);
                if (shipId != null) {
                    if (sanitized.isEmpty()) {
                        SHIP_TRANSPONDER.remove(shipId);
                    } else {
                        SHIP_TRANSPONDER.put(shipId, sanitized);
                    }
                }

                // Push back to the player so their GUI shows the saved value.
                NET.send(PacketDistributor.PLAYER.with(() -> sp), new CodeS2C(msg.radarPos, sanitized));
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public record CodeS2C(BlockPos radarPos, String code) {
        static void encode(CodeS2C msg, FriendlyByteBuf buf) {
            buf.writeBlockPos(msg.radarPos);
            buf.writeUtf(msg.code == null ? "" : msg.code, 64);
        }

        static CodeS2C decode(FriendlyByteBuf buf) {
            return new CodeS2C(buf.readBlockPos(), buf.readUtf(64));
        }

        static void handleClient(CodeS2C msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> ClientBridge.publishCode(msg.radarPos, msg.code));
            ctx.get().setPacketHandled(true);
        }
    }

    /**
     * Client asks: "Am I friendly with the ship at targetPos?".
     *
     * localKeyPos is whatever the client can cheaply provide (seat ControlX/Y/Z key).
     * We resolve the local radar block by searching around localKeyPos for linked radar blocks.
     */
    public record CheckIffC2S(BlockPos localKeyPos, BlockPos targetPos) {
        static void encode(CheckIffC2S msg, FriendlyByteBuf buf) {
            buf.writeBlockPos(msg.localKeyPos);
            buf.writeBlockPos(msg.targetPos);
        }

        static CheckIffC2S decode(FriendlyByteBuf buf) {
            return new CheckIffC2S(buf.readBlockPos(), buf.readBlockPos());
        }

        static void handle(CheckIffC2S msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer sp = ctx.get().getSender();
                if (sp == null) return;

                Level level = sp.level();

                // Local transponder: prefer ship cache (distance independent), fallback to small scan.
                String local = null;
                Long localShipId = tryResolveShipId(level, msg.localKeyPos);
                if (localShipId != null) {
                    local = SHIP_TRANSPONDER.get(localShipId);
                }
                if (local == null || local.isBlank()) {
                    local = findRadarCodeNear(level, msg.localKeyPos, 16);
                }
                if (local == null || local.isBlank()) {
                    NET.send(PacketDistributor.PLAYER.with(() -> sp), new IffResultS2C(false));
                    return;
                }

                // Target transponder: resolve target ship from lock coordinate and look up code in cache.
                // This is not bound by distance between the lock point and the ship's radar block.
                String target = null;
                Long targetShipId = tryResolveShipId(level, msg.targetPos);
                if (targetShipId != null) {
                    target = SHIP_TRANSPONDER.get(targetShipId);
                }

                // Optional fallback for edge cases: if cache isn't populated (e.g., legacy worlds), do a bounded scan.
                if (target == null || target.isBlank()) {
                    target = findRadarCodeNear(level, msg.targetPos, 48);
                }

                boolean friendly = target != null && !target.isBlank() && local.equalsIgnoreCase(target);

                NET.send(PacketDistributor.PLAYER.with(() -> sp), new IffResultS2C(friendly));
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public record IffResultS2C(boolean friendly) {
        static void encode(IffResultS2C msg, FriendlyByteBuf buf) { buf.writeBoolean(msg.friendly); }
        static IffResultS2C decode(FriendlyByteBuf buf) { return new IffResultS2C(buf.readBoolean()); }
        static void handleClient(IffResultS2C msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> ClientBridge.publishIff(msg.friendly));
            ctx.get().setPacketHandled(true);
        }
    }

    // ------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------
    private static String sanitizeCode(String in) {
        if (in == null) return "";
        // Keep it simple: upper-case, trim, allow [A-Z0-9-] only
        String s = in.trim().toUpperCase();
        if (s.length() > 32) s = s.substring(0, 32);
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '-') {
                out.append(c);
            }
        }
        return out.toString();
    }

    /**
     * Search for a WariumVS radar block within a radius and return the first non-empty transponder code.
     * This is intentionally conservative: it only runs 1x/sec per player while locked.
     */
    private static String findRadarCodeNear(Level level, BlockPos around, int radius) {
        if (level == null || around == null) return null;

        int r = Math.max(1, radius);
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();

        for (int dy = -r; dy <= r; dy++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    mp.set(around.getX() + dx, around.getY() + dy, around.getZ() + dz);
                    Block block = level.getBlockState(mp).getBlock();
                    ResourceLocation id = ForgeRegistries.BLOCKS.getKey(block);
                    if (id == null) continue;
                    if (!id.equals(VS_WARIUM_SMALL_RADAR) && !id.equals(VS_WARIUM_MODULAR_CORE)) continue;

                    BlockEntity be = level.getBlockEntity(mp);
                    if (be == null) continue;
                    String code = be.getPersistentData().getString(NBT_TRANSPONDER_CODE);
                    if (code != null && !code.isBlank()) {
                        return sanitizeCode(code);
                    }
                }
            }
        }

        return null;
    }

    // ------------------------------------------------------------
    // Valkyrien Skies (VS) ship resolution via reflection (server-safe)
    // ------------------------------------------------------------
    private static java.lang.reflect.Method VS_GET_SHIP_MANAGING_POS;
    private static java.lang.reflect.Method VS_GET_SHIPS_INTERSECTING;

    /**
     * Try to resolve the VS ship id that "owns" a world position.
     * Uses getShipManagingPos fast-path, then falls back to an AABB intersection query.
     */
    private static Long tryResolveShipId(Level level, BlockPos worldPos) {
        try {
            if (level == null || worldPos == null) return null;

            Object ship = tryGetShipManagingPos(level, worldPos);
            if (ship == null) {
                ship = tryFindShipByIntersectingAabb(level, worldPos);
            }
            if (ship == null) return null;

            // Ship id is typically available via getId(). Use reflection so we don't hard-depend on VS types.
            try {
                java.lang.reflect.Method m = ship.getClass().getMethod("getId");
                Object id = m.invoke(ship);
                if (id instanceof Number n) return n.longValue();
            } catch (Throwable ignored) {}

            // Fallback: try common method names.
            for (String name : new String[]{"getShipId", "getId", "id"}) {
                try {
                    java.lang.reflect.Method m = ship.getClass().getMethod(name);
                    Object id = m.invoke(ship);
                    if (id instanceof Number n) return n.longValue();
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {
            // keep null
        }
        return null;
    }

    private static Object tryGetShipManagingPos(Level level, BlockPos worldPos) {
        try {
            if (VS_GET_SHIP_MANAGING_POS == null) {
                Class<?> clazz = Class.forName("org.valkyrienskies.mod.common.VSGameUtilsKt");
                // getShipManagingPos(Level, BlockPos)
                VS_GET_SHIP_MANAGING_POS = clazz.getMethod("getShipManagingPos", Level.class, BlockPos.class);
                VS_GET_SHIP_MANAGING_POS.setAccessible(true);
            }
            return VS_GET_SHIP_MANAGING_POS.invoke(null, level, worldPos);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object tryFindShipByIntersectingAabb(Level level, BlockPos worldPos) {
        try {
            if (VS_GET_SHIPS_INTERSECTING == null) {
                Class<?> clazz = Class.forName("org.valkyrienskies.mod.common.VSGameUtilsKt");
                VS_GET_SHIPS_INTERSECTING = clazz.getMethod("getShipsIntersecting", Level.class, AABB.class);
                VS_GET_SHIPS_INTERSECTING.setAccessible(true);
            }

            double cx = worldPos.getX() + 0.5;
            double cy = worldPos.getY() + 0.5;
            double cz = worldPos.getZ() + 0.5;

            double r = 1.5;
            for (int i = 0; i < 6; i++) {
                AABB box = new AABB(cx - r, cy - r, cz - r, cx + r, cy + r, cz + r);
                Object iterable = VS_GET_SHIPS_INTERSECTING.invoke(null, level, box);
                if (iterable instanceof Iterable<?> it) {
                    for (Object ship : it) {
                        if (ship != null) return ship;
                    }
                }
                r *= 2.0;
            }
        } catch (Throwable ignored) {
            // keep null
        }
        return null;
    }
}
