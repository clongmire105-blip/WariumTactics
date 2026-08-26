package com.grenadeMod.compat.weapon;

import com.grenadeMod.grenadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Iterator;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID)
public class WeaponLinkHandler {

    private static final ResourceLocation LINKER_ID = new ResourceLocation("valkyrien_warium", "linker");
    private static final ResourceLocation MULTI_LINKER_ID = new ResourceLocation("valkyrien_warium", "multi_linker_tool");
    private static final ResourceLocation ROTATOR_ID = new ResourceLocation("valkyrien_warium", "rotator");
    private static final ResourceLocation VERTICAL_ROTATOR_ID = new ResourceLocation("valkyrien_warium", "vertical_rotator");
    private static final ResourceLocation CONTROL_SEAT_ID = new ResourceLocation("valkyrien_warium", "control_seat");

    private static final Set<String> MISSILE_HARDPOINT_PATHS = Set.of(
            "empty_missile_hardpoint",
            "strike_spear_missile_hardpoint",
            "radar_spear_missile_hardpoint",
            "fire_spear_missile_hardpoint",
            "seeker_spear_missile_hardpoint"
    );

    private static boolean isItem(ItemStack stack, ResourceLocation id) {
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key != null && key.equals(id);
    }

    private static ResourceLocation blockId(Level level, BlockPos pos) {
        return ForgeRegistries.BLOCKS.getKey(level.getBlockState(pos).getBlock());
    }

    @SuppressWarnings("unused")
    private static boolean isMissileHardpoint(Level level, BlockPos pos) {
        ResourceLocation id = blockId(level, pos);
        return id != null
                && "crusty_chunks".equals(id.getNamespace())
                && MISSILE_HARDPOINT_PATHS.contains(id.getPath());
    }

    private static boolean isWhitelistedWeapon(Level level, BlockPos pos) {
        ResourceLocation id = blockId(level, pos);
        return id != null && WeaponHudService.hasAbbrev(id);
    }

    private static boolean isRotator(Level level, BlockPos pos) {
        ResourceLocation id = blockId(level, pos);
        return ROTATOR_ID.equals(id) || VERTICAL_ROTATOR_ID.equals(id);
    }

    private static boolean isControlSeat(Level level, BlockPos pos) {
        return CONTROL_SEAT_ID.equals(blockId(level, pos));
    }

    private static boolean isHudLinkTarget(Level level, BlockPos pos) {
        return isWhitelistedWeapon(level, pos) || isRotator(level, pos) || isControlSeat(level, pos);
    }

    private static BlockPos readSelectedControlPos(ItemStack held) {
        CompoundTag it = held.getTag();
        if (it == null || !it.contains("SelectedX") || !it.contains("SelectedY") || !it.contains("SelectedZ")) return null;
        return BlockPos.containing(it.getDouble("SelectedX"), it.getDouble("SelectedY"), it.getDouble("SelectedZ"));
    }

    /**
     * We intentionally do NOT write to Warium / WariumVS weapon state.
     * We only READ the weapon's configured channel ("Channel" / "WeaponChannel") and store
     * our HUD link mapping in SavedData.
     */
    private static int readNativeChannel(CompoundTag tag) {
        int ch = 0;
        try {
            if (tag.contains("Channel")) ch = (int) Math.floor(tag.getDouble("Channel"));
            else if (tag.contains("WeaponChannel")) ch = (int) Math.floor(tag.getDouble("WeaponChannel"));
        } catch (Throwable ignored) { }
        if (ch < 0) return 0;
        if (ch > 9) return 9;
        return ch;
    }

    private record PendingLink(ResourceLocation dim, long fireTick, BlockPos controlPos, BlockPos targetPos, java.util.UUID playerId) {}

    /**
     * We do NOT cancel the interaction. We just queue a 1-tick-later sync so that
     * native Valkyrien Warium / WariumVS logic (if any) can complete first.
     */
    private static final Queue<PendingLink> PENDING = new ConcurrentLinkedQueue<>();

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock e) {
        if (e.getHand() != InteractionHand.MAIN_HAND) return;

        Level level = e.getLevel();
        if (level.isClientSide) return;

        Player player = e.getEntity();
        ItemStack held = e.getItemStack();
        BlockPos pos = e.getPos();

        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return;

        if (!isHudLinkTarget(level, pos)) return;

        boolean usingLinker = isItem(held, LINKER_ID) || isItem(held, MULTI_LINKER_ID);
        if (!usingLinker) return;

        // Only queue if the linker has a selected control node.
        BlockPos control = readSelectedControlPos(held);
        if (control == null) return;

        if (!(level instanceof ServerLevel sl)) return;
        PENDING.add(new PendingLink(sl.dimension().location(), sl.getGameTime() + 1, control, pos, player.getUUID()));
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        var server = net.minecraftforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;

        Iterator<PendingLink> it = PENDING.iterator();
        while (it.hasNext()) {
            PendingLink p = it.next();

            ServerLevel level = server.getLevel(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, p.dim));
            if (level == null) continue;
            if (level.getGameTime() < p.fireTick) continue;

            if (!isHudLinkTarget(level, p.targetPos)) {
                it.remove();
                continue;
            }

            BlockEntity be = level.getBlockEntity(p.targetPos);
            if (be == null) {
                it.remove();
                continue;
            }

            WeaponHudLinkSavedData links = WeaponHudLinkSavedData.get(level);
            if (isRotator(level, p.targetPos)) {
                links.linkRotator(p.controlPos, p.targetPos);
            } else if (isControlSeat(level, p.targetPos)) {
                links.linkSeat(p.controlPos, p.targetPos);
            } else {
                // Read (only) the weapon's configured channel.
                int channel = readNativeChannel(be.getPersistentData());
                links.linkWeapon(p.controlPos, channel, p.targetPos);
            }

            // WariumVS already owns the linker action-bar feedback for this
            // interaction. Do not add a delayed second message over the native one.

            it.remove();
        }
    }
}
