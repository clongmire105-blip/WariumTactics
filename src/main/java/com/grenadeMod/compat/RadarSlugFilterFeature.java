package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.event.TickEvent;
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
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.minecraft.server.level.ServerLevel;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

public final class RadarSlugFilterFeature {

    private RadarSlugFilterFeature() {}

    // ------------------------------------------------------------
    // CrustyChunks radar blocks (registry IDs)
    // ------------------------------------------------------------
    private static final ResourceLocation SMALL_RADAR = new ResourceLocation("crusty_chunks", "small_radar");
    private static final ResourceLocation MODULAR_CORE = new ResourceLocation("crusty_chunks", "modular_radar_core");
    private static final ResourceLocation LARGE_RADAR = new ResourceLocation("crusty_chunks", "large_radar");

    private static final ResourceLocation VS_WARIUM_SMALL_RADAR = new ResourceLocation("valkyrien_warium", "small_radar");
    private static final ResourceLocation VS_WARIUM_MODULAR_CORE = new ResourceLocation("valkyrien_warium", "modular_radar_core");

    // ------------------------------------------------------------
    // Warium seat entity class + tags
    // ------------------------------------------------------------
    private static final String SEAT_CLASS = "net.mcreator.valkyrienwarium.entity.SeatEntityEntity";
    private static final String TAG_CONTROL_X = "ControlX";
    private static final String TAG_CONTROL_Y = "ControlY";
    private static final String TAG_CONTROL_Z = "ControlZ";

    // ------------------------------------------------------------
    // Friendly slug allowlist storage
    // ------------------------------------------------------------
    // IMPORTANT: list is keyed by VEHICLE CONTROL NODE position (ControlX/Y/Z), not by radar block pos.
    // This makes HUD lookups deterministic and fast (seat already knows control node), and avoids
    // needing to “find the radar” client-side.
    private static final String DATA_KEY = "wariumtactics_radar_friendly_slugs";

    // ------------------------------------------------------------
    // Menu registration
    // ------------------------------------------------------------
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, grenadeMod.MODID);

    public static final RegistryObject<MenuType<RadarMenu>> RADAR_MENU =
            MENUS.register("radar_slug_filter_menu",
                    () -> IForgeMenuType.create(RadarMenu::fromNetwork));

    public static void init(IEventBus modBus) {
        MENUS.register(modBus);
    }

    // ------------------------------------------------------------
    // Networking
    // ------------------------------------------------------------
    private static final String PROTOCOL = "1";
    public static final SimpleChannel NET = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(grenadeMod.MODID, "radar_slug_filter"),
            () -> PROTOCOL,
            PROTOCOL::equals,
            PROTOCOL::equals
    );

    private static boolean packetsRegistered = false;

    public static void registerPacketsOnce() {
        if (packetsRegistered) return;
        packetsRegistered = true;

        int id = 0;
        NET.messageBuilder(ReqListC2S.class, id++)
                .encoder(ReqListC2S::encode).decoder(ReqListC2S::decode)
                .consumerMainThread(ReqListC2S::handle).add();

        NET.messageBuilder(AddSlugC2S.class, id++)
                .encoder(AddSlugC2S::encode).decoder(AddSlugC2S::decode)
                .consumerMainThread(AddSlugC2S::handle).add();

        NET.messageBuilder(RemoveSlugC2S.class, id++)
                .encoder(RemoveSlugC2S::encode).decoder(RemoveSlugC2S::decode)
                .consumerMainThread(RemoveSlugC2S::handle).add();

        NET.messageBuilder(SlugListS2C.class, id++)
                .encoder(SlugListS2C::encode).decoder(SlugListS2C::decode)
                .consumerMainThread(SlugListS2C::handleClient).add();

        NET.messageBuilder(ReqShipsC2S.class, id++)
                .encoder(ReqShipsC2S::encode).decoder(ReqShipsC2S::decode)
                .consumerMainThread(ReqShipsC2S::handle).add();

        NET.messageBuilder(ShipListS2C.class, id++)
                .encoder(ShipListS2C::encode).decoder(ShipListS2C::decode)
                .consumerMainThread(ShipListS2C::handleClient).add();
    }

    // ------------------------------------------------------------
    // Client bridge (keeps common code server-safe)
    // ------------------------------------------------------------
    public static final class ClientBridge {
        private static Sink sink;
        private static ShipSink shipSink;

        @FunctionalInterface
        public interface Sink {
            void onSlugList(BlockPos radarPos, List<String> slugs);
        }

        @FunctionalInterface
        public interface ShipSink {
            void onShipList(List<String> shipSlugs);
        }

        public static void install(Sink s) {
            sink = s;
        }

        public static void installShips(ShipSink s) {
            shipSink = s;
        }

        public static void publish(BlockPos radarPos, List<String> slugs) {
            if (sink != null) sink.onSlugList(radarPos, slugs);
        }

        public static void publishShips(List<String> shipSlugs) {
            if (shipSink != null) shipSink.onShipList(shipSlugs);
        }
    }

    // ------------------------------------------------------------
    // Client cache used by HUD overlay (radarPos -> slugs)
    // Updated by S2C handler via ClientBridge on the client
    // ------------------------------------------------------------
    public static final class ClientCache {
        private static final Map<BlockPos, Set<String>> MAP = new ConcurrentHashMap<>();

        public static void put(BlockPos radarPos, List<String> slugs) {
            if (radarPos == null) return;
            Set<String> set = new HashSet<>();
            for (String s : slugs) {
                String n = normalize(s);
                if (!n.isEmpty()) set.add(n);
            }
            MAP.put(radarPos.immutable(), set);
        }

        

        public static boolean has(BlockPos radarPos) {
            return radarPos != null && MAP.containsKey(radarPos);
        }

        public static boolean contains(BlockPos radarPos, String slug) {
            if (radarPos == null) return false;
            Set<String> set = MAP.get(radarPos);
            if (set == null || set.isEmpty()) return false;
            return set.contains(normalize(slug));
        }

        public static boolean anyContains(String slug) {
            String norm = normalize(slug);
            for (Set<String> slugs : MAP.values()) {
                if (slugs.contains(norm)) return true;
            }
            return false;
        }
    }

    // ------------------------------------------------------------
    // Menu class (no slots)
    // ------------------------------------------------------------
    public static final class RadarMenu extends AbstractContainerMenu {
        public final BlockPos radarPos;

        public RadarMenu(int id, Inventory inv, BlockPos radarPos) {
            super(RADAR_MENU.get(), id);
            this.radarPos = radarPos;
        }

        public static RadarMenu fromNetwork(int id, Inventory inv, FriendlyByteBuf buf) {
            return new RadarMenu(id, inv, buf.readBlockPos());
        }

        @Override public boolean stillValid(Player player) { return true; }
        @Override public ItemStack quickMoveStack(Player player, int idx) { return ItemStack.EMPTY; }
    }

    // ------------------------------------------------------------
    // FORGE events: right-click open + packet registration + optional enforcement
    // ------------------------------------------------------------
    @Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class ForgeEvents {

        @SubscribeEvent
        public static void onCommonSetup(FMLCommonSetupEvent e) {
            e.enqueueWork(RadarSlugFilterFeature::registerPacketsOnce);
        }

        @SubscribeEvent
        public static void onRightClick(PlayerInteractEvent.RightClickBlock e) {
            Level level = e.getLevel();
            if (level.isClientSide) return;
            if (e.getHand() != InteractionHand.MAIN_HAND) return;

            Player player = e.getEntity();
            if (player.isShiftKeyDown()) return;

            // Do not steal screwdriver/configurer clicks from the transponder menu.
            if (RadarTransponderFeature.isConfigureTool(player.getMainHandItem())) return;

            BlockPos pos = e.getPos();
            Block block = level.getBlockState(pos).getBlock();
            ResourceLocation key = ForgeRegistries.BLOCKS.getKey(block);
            if (key == null) return;

            if (!key.equals(SMALL_RADAR) && !key.equals(MODULAR_CORE) && !key.equals(LARGE_RADAR) &&
                !key.equals(VS_WARIUM_SMALL_RADAR) && !key.equals(VS_WARIUM_MODULAR_CORE)) return;

            BlockEntity be = level.getBlockEntity(pos);
            if (be == null) return;

            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.SUCCESS);

            var provider = new SimpleMenuProvider(
                    (windowId, inv, p) -> new RadarMenu(windowId, inv, pos),
                    Component.literal("Radar Slug List")
            );

            NetworkHooks.openScreen((ServerPlayer) player, provider, buf -> buf.writeBlockPos(pos));
        }


        @SubscribeEvent
        public static void onPlayerTick(TickEvent.PlayerTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            Player player = e.player;
            Level level = player.level();
            if (level.isClientSide) return;

            Entity seat = player.getVehicle();
            if (seat == null) return;
            if (!seat.getClass().getName().equals(SEAT_CLASS)) return;

            BlockPos radarPos = readRadarPosFromSeat(seat);
            if (radarPos == null) return;

            BlockEntity radarBe = level.getBlockEntity(radarPos);
            if (radarBe == null) return;

            Integer targets = readSeatInt(seat, "DATA_Targets");
            Integer selected = readSeatInt(seat, "DATA_SelectedTarget");
            if (targets == null || selected == null || targets <= 0 || selected <= 0) return;

            Integer tx = readSeatInt(seat, "DATA_TargetX");
            Integer ty = readSeatInt(seat, "DATA_TargetY");
            Integer tz = readSeatInt(seat, "DATA_TargetZ");
            if (tx == null || ty == null || tz == null) return;

            BlockPos targetPos = new BlockPos(tx, ty, tz);

            String slug = tryGetShipSlugManagingPos(level, targetPos);
            if (slug == null || slug.isBlank()) return;


        }
    }

    // ------------------------------------------------------------
    // Packets (Java 17 records)
    // ------------------------------------------------------------
    public record ReqListC2S(BlockPos pos) {
        static void encode(ReqListC2S msg, FriendlyByteBuf buf) { buf.writeBlockPos(msg.pos); }
        static ReqListC2S decode(FriendlyByteBuf buf) { return new ReqListC2S(buf.readBlockPos()); }
        static void handle(ReqListC2S msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer sp = ctx.get().getSender();
                if (sp == null) return;

                BlockPos key = resolveControlKey(sp.level(), msg.pos);
                List<String> slugs = new ArrayList<>(RadarFriendlySavedData.get(sp.serverLevel()).get(key));
                NET.send(PacketDistributor.PLAYER.with(() -> sp), new SlugListS2C(key, slugs));
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public record AddSlugC2S(BlockPos pos, String slug) {
        static void encode(AddSlugC2S msg, FriendlyByteBuf buf) {
            buf.writeBlockPos(msg.pos);
            buf.writeUtf(msg.slug, 64);
        }
        static AddSlugC2S decode(FriendlyByteBuf buf) {
            return new AddSlugC2S(buf.readBlockPos(), buf.readUtf(64));
        }
        static void handle(AddSlugC2S msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer sp = ctx.get().getSender();
                if (sp == null) return;

                BlockPos key = resolveControlKey(sp.level(), msg.pos);
                RadarFriendlySavedData data = RadarFriendlySavedData.get(sp.serverLevel());
                data.add(key, msg.slug);

                List<String> slugs = new ArrayList<>(data.get(key));
                NET.send(PacketDistributor.PLAYER.with(() -> sp), new SlugListS2C(key, slugs));
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public record RemoveSlugC2S(BlockPos pos, String slug) {
        static void encode(RemoveSlugC2S msg, FriendlyByteBuf buf) {
            buf.writeBlockPos(msg.pos);
            buf.writeUtf(msg.slug, 64);
        }
        static RemoveSlugC2S decode(FriendlyByteBuf buf) {
            return new RemoveSlugC2S(buf.readBlockPos(), buf.readUtf(64));
        }
        static void handle(RemoveSlugC2S msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer sp = ctx.get().getSender();
                if (sp == null) return;

                BlockPos key = resolveControlKey(sp.level(), msg.pos);
                RadarFriendlySavedData data = RadarFriendlySavedData.get(sp.serverLevel());
                data.remove(key, msg.slug);

                List<String> slugs = new ArrayList<>(data.get(key));
                NET.send(PacketDistributor.PLAYER.with(() -> sp), new SlugListS2C(key, slugs));
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public record SlugListS2C(BlockPos pos, List<String> slugs) {
        static void encode(SlugListS2C msg, FriendlyByteBuf buf) {
            buf.writeBlockPos(msg.pos);
            buf.writeVarInt(msg.slugs.size());
            for (String s : msg.slugs) buf.writeUtf(s, 64);
        }
        static SlugListS2C decode(FriendlyByteBuf buf) {
            BlockPos p = buf.readBlockPos();
            int n = buf.readVarInt();
            List<String> list = new ArrayList<>(n);
            for (int i = 0; i < n; i++) list.add(buf.readUtf(64));
            return new SlugListS2C(p, list);
        }
        static void handleClient(SlugListS2C msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                // Update GUI via bridge
                ClientBridge.publish(msg.pos, msg.slugs);
                // Update HUD cache
                ClientCache.put(msg.pos, msg.slugs);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public record ReqShipsC2S() {
        static void encode(ReqShipsC2S msg, FriendlyByteBuf buf) {}
        static ReqShipsC2S decode(FriendlyByteBuf buf) { return new ReqShipsC2S(); }
        static void handle(ReqShipsC2S msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer sp = ctx.get().getSender();
                if (sp == null) return;
                
                List<String> shipSlugs = new ArrayList<>();
                if (ModList.get().isLoaded("valkyrienskies")) {
                    Iterable<?> ships = ValkyrienSkiesHelper.getLoadedShips(sp.level());
                    for (Object ship : ships) {
                        String name = ValkyrienSkiesHelper.getShipName(ship);
                        if (name != null && !name.isEmpty()) {
                            shipSlugs.add(name);
                        }
                    }
                }
                NET.send(PacketDistributor.PLAYER.with(() -> sp), new ShipListS2C(shipSlugs));
            });
            ctx.get().setPacketHandled(true);
        }
    }

    public record ShipListS2C(List<String> shipSlugs) {
        static void encode(ShipListS2C msg, FriendlyByteBuf buf) {
            buf.writeVarInt(msg.shipSlugs.size());
            for (String s : msg.shipSlugs) buf.writeUtf(s, 64);
        }
        static ShipListS2C decode(FriendlyByteBuf buf) {
            int n = buf.readVarInt();
            List<String> list = new ArrayList<>(n);
            for (int i = 0; i < n; i++) list.add(buf.readUtf(64));
            return new ShipListS2C(list);
        }
        static void handleClient(ShipListS2C msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ClientBridge.publishShips(msg.shipSlugs);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    // ------------------------------------------------------------
    // Server-side persistent storage keyed by CONTROL NODE position
    // ------------------------------------------------------------
    public static final class RadarFriendlySavedData extends net.minecraft.world.level.saveddata.SavedData {
        private final Map<Long, Set<String>> map = new HashMap<>();

        public static RadarFriendlySavedData get(ServerPlayer sp) {
            return get(sp.serverLevel());
        }

        public static RadarFriendlySavedData get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(
                    RadarFriendlySavedData::load,
                    RadarFriendlySavedData::new,
                    DATA_KEY
            );
        }


        public Set<String> get(BlockPos key) {
            return map.getOrDefault(key.asLong(), Collections.emptySet());
        }

        public void add(BlockPos key, String slugRaw) {
            String slug = normalize(slugRaw);
            if (slug.isEmpty()) return;
            map.computeIfAbsent(key.asLong(), k -> new HashSet<>()).add(slug);
            setDirty();
        }

        public void remove(BlockPos key, String slugRaw) {
            String slug = normalize(slugRaw);
            if (slug.isEmpty()) return;
            Set<String> set = map.get(key.asLong());
            if (set == null) return;
            set.remove(slug);
            if (set.isEmpty()) map.remove(key.asLong());
            setDirty();
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            ListTag entries = new ListTag();
            for (Map.Entry<Long, Set<String>> e : map.entrySet()) {
                CompoundTag ent = new CompoundTag();
                ent.putLong("K", e.getKey());
                ListTag list = new ListTag();
                for (String s : e.getValue()) list.add(StringTag.valueOf(s));
                ent.put("L", list);
                entries.add(ent);
            }
            tag.put("E", entries);
            return tag;
        }

        public static RadarFriendlySavedData load(CompoundTag tag) {
            RadarFriendlySavedData d = new RadarFriendlySavedData();
            if (!tag.contains("E", Tag.TAG_LIST)) return d;
            ListTag entries = tag.getList("E", Tag.TAG_COMPOUND);
            for (int i = 0; i < entries.size(); i++) {
                CompoundTag ent = entries.getCompound(i);
                long k = ent.getLong("K");
                ListTag list = ent.getList("L", Tag.TAG_STRING);
                Set<String> set = new HashSet<>();
                for (int j = 0; j < list.size(); j++) {
                    String s = normalize(list.getString(j));
                    if (!s.isEmpty()) set.add(s);
                }
                if (!set.isEmpty()) d.map.put(k, set);
            }
            return d;
        }
    }

    /**
     * Resolve the CONTROL NODE position key.
     *
     * - If the provided pos is a radar block and it has ControlX/Y/Z in its BE data, we return that control position.
     * - Otherwise we treat the provided pos as already being the control key.
     */
    private static BlockPos resolveControlKey(Level level, BlockPos posOrRadar) {
        BlockEntity be = level.getBlockEntity(posOrRadar);
        if (be != null) {
            ResourceLocation id = ForgeRegistries.BLOCKS.getKey(be.getBlockState().getBlock());
            if (id != null && (
                    id.equals(SMALL_RADAR) || id.equals(MODULAR_CORE) || id.equals(LARGE_RADAR)
                            || id.equals(VS_WARIUM_SMALL_RADAR) || id.equals(VS_WARIUM_MODULAR_CORE)
            )) {
                CompoundTag pt = be.getPersistentData();
                if (pt.contains(TAG_CONTROL_X) && pt.contains(TAG_CONTROL_Y) && pt.contains(TAG_CONTROL_Z)) {
                    int x = (int) Math.floor(pt.getDouble(TAG_CONTROL_X));
                    int y = (int) Math.floor(pt.getDouble(TAG_CONTROL_Y));
                    int z = (int) Math.floor(pt.getDouble(TAG_CONTROL_Z));
                    return new BlockPos(x, y, z);
                }
            }
        }
        return posOrRadar;
    }

    private static String normalize(String s) {
        if (s == null) return "";
        String t = s.trim();
        if (t.isEmpty()) return "";

        // Handle Kotlin data-class style toString like "ShipSlug(slug=my_ship)"
        int idx = t.indexOf("slug=");
        if (idx >= 0) {
            int start = idx + "slug=".length();
            int end = t.indexOf(')', start);
            if (end < 0) end = t.length();
            String extracted = t.substring(start, end).trim();
            if (!extracted.isEmpty()) {
                return extracted.toLowerCase(java.util.Locale.ROOT);
            }
        }

        // Generic cleanup for UI strings like:
        //   "my_ship (id=12)"  -> "my_ship"
        //   "my_ship [12]"     -> "my_ship"
        //   "my_ship extra"    -> "my_ship"
        // We only keep the first token and strip bracket/paren suffixes.
        String lower = t.toLowerCase(java.util.Locale.ROOT);
        int cut = lower.length();
        int sp = lower.indexOf(' ');
        if (sp > 0) cut = Math.min(cut, sp);
        int par = lower.indexOf('(');
        if (par > 0) cut = Math.min(cut, par);
        int br = lower.indexOf('[');
        if (br > 0) cut = Math.min(cut, br);
        lower = lower.substring(0, cut).trim();
        return lower;
    }


    // ------------------------------------------------------------
    // Seat data read/write (reflection)
    // ------------------------------------------------------------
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

    @SuppressWarnings("unchecked")
    private static void setSeatInt(Entity seat, String field, int value) {
        try {
            Class<?> cls = Class.forName(SEAT_CLASS);
            Object acc = cls.getField(field).get(null);
            seat.getEntityData().set((EntityDataAccessor<Integer>) acc, value);
        } catch (Throwable ignored) {}
    }

    private static BlockPos readRadarPosFromSeat(Entity seat) {
        try {
            CompoundTag pt = seat.getPersistentData();
            if (!pt.contains(TAG_CONTROL_X)) return null;

            int x = (int) Math.floor(pt.getDouble(TAG_CONTROL_X));
            int y = (int) Math.floor(pt.getDouble(TAG_CONTROL_Y));
            int z = (int) Math.floor(pt.getDouble(TAG_CONTROL_Z));
            return new BlockPos(x, y, z);
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------
    // VS ship slug lookup (server-side for enforcement only)
    // If you do not use enforcement, this can stay as-is.
    // ------------------------------------------------------------
    private static Method vsGetShipManagingPos;
    private static Method shipGetSlug;

    private static String tryGetShipSlugManagingPos(Level level, BlockPos pos) {
        try {
            Object ship = getShipManagingPos(level, pos);
            if (ship == null) return null;

            // Try various methods to get the slug/name/ID
            String slug = tryMethods(ship, "getSlug", "slug", "getName", "getShipName", "getId");
            if (slug != null) return slug;

            // If all else fails, try to get the Slug field directly if it exists as a property
            try {
                Method getMetadata = ship.getClass().getMethod("getMetadata");
                getMetadata.setAccessible(true);
                Object metadata = getMetadata.invoke(ship);
                if (metadata != null) {
                    return tryMethods(metadata, "getSlug", "slug", "getName");
                }
            } catch (Throwable ignored) {}

            return null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static String tryMethods(Object obj, String... names) {
        for (String name : names) {
            try {
                Method m = obj.getClass().getMethod(name);
                m.setAccessible(true);
                Object res = m.invoke(obj);
                if (res != null) return res.toString();
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private static Object getShipManagingPos(Level level, BlockPos pos) throws Exception {
        if (vsGetShipManagingPos == null) {
            Class<?> clazz = Class.forName("org.valkyrienskies.mod.common.VSGameUtilsKt");

            // Try common names; otherwise scan for static (Level, BlockPos)
            Method m = findStaticMethod(clazz, new Class<?>[]{Level.class, BlockPos.class},
                    "getShipManagingPos", "getShipManagingPosOrNull", "getShipManagingPosNullable");

            if (m == null) {
                for (Method mm : clazz.getDeclaredMethods()) {
                    if (!java.lang.reflect.Modifier.isStatic(mm.getModifiers())) continue;
                    if (mm.getParameterCount() != 2) continue;
                    if (mm.getParameterTypes()[0] == Level.class && mm.getParameterTypes()[1] == BlockPos.class) {
                        mm.setAccessible(true);
                        m = mm;
                        break;
                    }
                }
            }
            vsGetShipManagingPos = m;
        }

        return (vsGetShipManagingPos == null) ? null : vsGetShipManagingPos.invoke(null, level, pos);
    }

    private static Method findNoArgMethod(Class<?> c, String... names) {
        for (String n : names) {
            try { return c.getMethod(n); } catch (NoSuchMethodException ignored) {}
        }
        return null;
    }

    private static Method findStaticMethod(Class<?> c, Class<?>[] params, String... names) {
        for (String n : names) {
            try {
                Method m = c.getDeclaredMethod(n, params);
                if (java.lang.reflect.Modifier.isStatic(m.getModifiers())) {
                    m.setAccessible(true);
                    return m;
                }
            } catch (NoSuchMethodException ignored) {}
        }
        return null;
    }

    private static final java.util.Map<BlockPos, Long> LAST_REQ_MS = new java.util.HashMap<>();

    private static void requestListIfNeeded(BlockPos radarPos) {
        // If we already have it, do nothing
        if (RadarSlugFilterFeature.ClientCache.has(radarPos)) return;

        long now = System.currentTimeMillis();
        long last = LAST_REQ_MS.getOrDefault(radarPos, 0L);

        // Rate limit: at most once every 2 seconds per radarPos
        if (now - last < 2000L) return;
        LAST_REQ_MS.put(radarPos, now);

        // Ask server for the list for this radar position
        RadarSlugFilterFeature.NET.sendToServer(new RadarSlugFilterFeature.ReqListC2S(radarPos));
    }


}
