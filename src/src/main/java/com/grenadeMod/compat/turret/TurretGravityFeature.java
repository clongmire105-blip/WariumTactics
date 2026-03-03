package com.grenadeMod.compat.turret;

import com.grenadeMod.grenadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.common.extensions.IForgeMenuType;

import java.lang.reflect.Method;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Right-click WariumVS rotator shaft blocks with a config tool to open a GUI that edits per-ship gravity.
 *
 * IMPORTANT: This class must compile even when WariumVS isn't a compile dependency.
 * Therefore, we use reflection to call WariumVS ship gravity helpers.
 */
public final class TurretGravityFeature {

    private TurretGravityFeature() {}

    // ------------------------------------------------------------
    // IDs
    // ------------------------------------------------------------
    public static final ResourceLocation ROTATOR_SHAFT = ResourceLocation.fromNamespaceAndPath("valkyrien_warium", "rotator_shaft");
    public static final ResourceLocation ROTOR_SHAFT_OLD = ResourceLocation.fromNamespaceAndPath("valkyrien_warium", "rotorshaft");
    public static final ResourceLocation ENCASED_ROTOR_SHAFT = ResourceLocation.fromNamespaceAndPath("valkyrien_warium", "encased_rotorshaft");

    private static final ResourceLocation CONFIG_TOOL_1 = ResourceLocation.fromNamespaceAndPath("valkyrien_warium", "multi_configure_tool");
    private static final ResourceLocation CONFIG_TOOL_2 = ResourceLocation.fromNamespaceAndPath("valkyrien_warium", "tool_configurer");
    private static final ResourceLocation CONTROL_SHIFTER = ResourceLocation.fromNamespaceAndPath("valkyrien_warium", "control_shifter");

    // ------------------------------------------------------------
    // Menu registration
    // ------------------------------------------------------------
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, grenadeMod.MODID);

    public static final RegistryObject<MenuType<GravityMenu>> GRAVITY_MENU =
            MENUS.register("turret_gravity_menu", () -> IForgeMenuType.create(GravityMenu::fromNetwork));

    public static void init(IEventBus modBus) {
        MENUS.register(modBus);
        // Must be registered on BOTH sides before any screen sends packets.
        registerPacketsOnce();
    }

    public static final class GravityMenu extends AbstractContainerMenu {
        public final BlockPos shaftPos;
        private int gravityMilli = 1000; // default 1.0

        // sync gravity to client
        private final DataSlot gravitySlot = DataSlot.standalone();

        public GravityMenu(int id, Inventory inv, BlockPos shaftPos) {
            super(GRAVITY_MENU.get(), id);
            this.shaftPos = shaftPos;

            if (!inv.player.level().isClientSide) {
                // server: compute current gravity for ship that contains this shaft
                double g = getShipGravity(inv.player.level(), shaftPos);
                this.gravityMilli = clampMilli(g);
                gravitySlot.set(this.gravityMilli);
            }

            addDataSlot(gravitySlot);
        }

        public static GravityMenu fromNetwork(int id, Inventory inv, FriendlyByteBuf buf) {
            return new GravityMenu(id, inv, buf.readBlockPos());
        }

        public double getGravity() {
            int m = gravitySlot.get();
            return m / 1000.0;
        }

        @Override public boolean stillValid(Player player) { return true; }
        @Override public ItemStack quickMoveStack(Player player, int idx) { return ItemStack.EMPTY; }

        private static int clampMilli(double g) {
            if (Double.isNaN(g) || Double.isInfinite(g)) g = 1.0;
            // allow 0..2 gravity scale (0 = no gravity, 1 = vanilla, >1 stronger)
            g = Math.max(0.0, Math.min(2.0, g));
            return (int)Math.round(g * 1000.0);
        }
    }

    // ------------------------------------------------------------
    // Networking (we use a local channel like your radar features)
    // ------------------------------------------------------------
    private static final String PROTO = "1";
    public static final SimpleChannel NET = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(grenadeMod.MODID, "turret_gravity"),
            () -> PROTO, PROTO::equals, PROTO::equals
    );

    private static boolean registered = false;
    public static void registerPacketsOnce() {
        if (registered) return;
        registered = true;
        int id = 0;
        NET.registerMessage(id++, SetGravityC2S.class, SetGravityC2S::encode, SetGravityC2S::decode, SetGravityC2S::handle);
    }

    public record SetGravityC2S(BlockPos shaftPos, double gravity) {
        static void encode(SetGravityC2S msg, FriendlyByteBuf buf) {
            buf.writeBlockPos(msg.shaftPos);
            buf.writeDouble(msg.gravity);
        }
        static SetGravityC2S decode(FriendlyByteBuf buf) {
            return new SetGravityC2S(buf.readBlockPos(), buf.readDouble());
        }
        static void handle(SetGravityC2S msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer sp = ctx.get().getSender();
                if (sp == null) return;
                Level level = sp.level();
                if (level.isClientSide) return;

                // Only allow while holding an allowed tool.
                if (!isOpenTool(sp)) return;

                // Verify block is still a shaft
                Block block = level.getBlockState(msg.shaftPos).getBlock();
                ResourceLocation key = ForgeRegistries.BLOCKS.getKey(block);
                if (key == null) return;
                if (!isShaftBlock(key)) return;

                // Apply gravity via WariumVS helper (reflection)
                setShipGravity(level, msg.shaftPos, msg.gravity);
            });
            ctx.get().setPacketHandled(true);
        }
    }

    // ------------------------------------------------------------
    // Forge events
    // ------------------------------------------------------------
    @Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class ForgeEvents {

        @SubscribeEvent
        public static void onCommonSetup(FMLCommonSetupEvent e) {
            e.enqueueWork(TurretGravityFeature::registerPacketsOnce);
        }

        @SubscribeEvent
        public static void onRightClick(PlayerInteractEvent.RightClickBlock e) {
            Level level = e.getLevel();
            if (level.isClientSide) return;
            if (e.getHand() != InteractionHand.MAIN_HAND) return;

            Player player = e.getEntity();
            if (player.isShiftKeyDown()) return;
            if (!(player instanceof ServerPlayer sp)) return;

            if (!isOpenTool(player)) return;

            BlockPos pos = e.getPos();
            Block block = level.getBlockState(pos).getBlock();
            ResourceLocation key = ForgeRegistries.BLOCKS.getKey(block);
            if (key == null) return;
            if (!isShaftBlock(key)) return;

            BlockEntity be = level.getBlockEntity(pos);
            if (be == null) return;

            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.SUCCESS);

            var provider = new SimpleMenuProvider(
                    (windowId, inv, p) -> new GravityMenu(windowId, inv, pos),
                    Component.literal("Turret Gravity")
            );
            NetworkHooks.openScreen(sp, provider, buf -> buf.writeBlockPos(pos));
        }
    }

    private static boolean isShaftBlock(ResourceLocation id) {
        return Objects.equals(id, ROTATOR_SHAFT) || Objects.equals(id, ROTOR_SHAFT_OLD) || Objects.equals(id, ENCASED_ROTOR_SHAFT);
    }

    private static boolean isOpenTool(Player player) {
        return isTool(player.getMainHandItem()) || isTool(player.getOffhandItem());
    }

    private static boolean isTool(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        Item item = stack.getItem();
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(item);
        return Objects.equals(id, CONFIG_TOOL_1) || Objects.equals(id, CONFIG_TOOL_2) || Objects.equals(id, CONTROL_SHIFTER);
    }

    // ------------------------------------------------------------
    // WariumVS gravity (reflection)
    // ------------------------------------------------------------

    /**
     * Reads the WariumVS per-ship gravity for the ship that contains {@code pos}.
     * Falls back to 1.0 if unavailable.
     */
    private static double getShipGravity(Level level, BlockPos pos) {
        try {
            // net.mcreator.valkyrienwarium.ships.GravityInducedShips.get(LevelAccessor, BlockPos)
            Class<?> gis = Class.forName("net.mcreator.valkyrienwarium.ships.GravityInducedShips");
            Method get = gis.getMethod("get", net.minecraft.world.level.LevelAccessor.class, BlockPos.class);
            Object inst = get.invoke(null, level, pos);
            if (inst == null) return 1.0;
            Method getGravity = inst.getClass().getMethod("getGravity");
            Object g = getGravity.invoke(inst);
            if (g instanceof Number n) return n.doubleValue();
            return 1.0;
        } catch (Throwable t) {
            return 1.0;
        }
    }

    /**
     * Sets the WariumVS per-ship gravity for the ship that contains {@code pos}.
     */
    private static void setShipGravity(Level level, BlockPos pos, double gravity) {
        try {
            double g = gravity;
            if (Double.isNaN(g) || Double.isInfinite(g)) g = 1.0;
            g = Math.max(0.0, Math.min(2.0, g));

            Class<?> gis = Class.forName("net.mcreator.valkyrienwarium.ships.GravityInducedShips");
            Method get = gis.getMethod("get", net.minecraft.world.level.LevelAccessor.class, BlockPos.class);
            Object inst = get.invoke(null, level, pos);
            if (inst == null) return;

            Method setGravity = inst.getClass().getMethod("setGravity", Number.class);
            setGravity.invoke(inst, g);
        } catch (Throwable ignored) {
        }
    }
}
