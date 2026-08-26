package com.grenadeMod.compat.rscamera;

import com.grenadeMod.grenadeMod;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Iterator;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Allows linking RS camera blocks to Valkyrien Warium vehicle control nodes using the
 * standard linker tools (valkyrien_warium:linker and valkyrien_warium:multi_linker_tool).
 *
 * Implementation mirrors WeaponLinkHandler: we read SelectedX/Y/Z from the linker tool after
 * Valkyrien Warium sets it, then store our own mapping in SavedData while leaving
 * the standard linker feedback under WariumVS ownership.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID)
public class RsCameraLinkHandler {

    private static final ResourceLocation LINKER_ID = new ResourceLocation("valkyrien_warium", "linker");
    private static final ResourceLocation MULTI_LINKER_ID = new ResourceLocation("valkyrien_warium", "multi_linker_tool");

    private static boolean isItem(ItemStack stack, ResourceLocation id) {
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key != null && key.equals(id);
    }

    private static BlockPos readSelectedControlPos(ItemStack held) {
        CompoundTag it = held.getTag();
        if (it == null || !it.contains("SelectedX") || !it.contains("SelectedY") || !it.contains("SelectedZ")) return null;
        return BlockPos.containing(it.getDouble("SelectedX"), it.getDouble("SelectedY"), it.getDouble("SelectedZ"));
    }

    private record PendingLink(ResourceLocation dim, long fireTick, BlockPos controlPos, BlockPos cameraPos, java.util.UUID playerId) {}

    /** queue a 1-tick-later link so native WariumVS linker logic can run first */
    private static final Queue<PendingLink> PENDING = new ConcurrentLinkedQueue<>();

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock e) {
        if (e.getHand() != InteractionHand.MAIN_HAND) return;

        Level level = e.getLevel();
        if (level.isClientSide) return;

        Player player = e.getEntity();
        ItemStack held = e.getItemStack();
        BlockPos pos = e.getPos();

        boolean usingLinker = isItem(held, LINKER_ID) || isItem(held, MULTI_LINKER_ID);
        if (!usingLinker) return;

        // Only link RS camera blocks.
        if (!(level.getBlockState(pos).getBlock() instanceof RsCameraBlock)) return;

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

            // Ensure target still exists.
            if (!(level.getBlockState(p.cameraPos).getBlock() instanceof RsCameraBlock)) {
                it.remove();
                continue;
            }

            RsCameraLinkSavedData links = RsCameraLinkSavedData.get(level);
            boolean wasAlreadyLinked = links.getLinkedCameras(p.controlPos).contains(p.cameraPos);
            links.linkCamera(p.controlPos, p.cameraPos);

            // Also write the link onto the camera block entity so clients can resolve it
            // without consulting server-only SavedData.
            try {
                var be = level.getBlockEntity(p.cameraPos);
                if (be instanceof RsCameraBlockEntity rbe) {
                    rbe.setLinkedControlPos(p.controlPos);
                    rbe.setChanged();
                    level.sendBlockUpdated(p.cameraPos, level.getBlockState(p.cameraPos), level.getBlockState(p.cameraPos), 3);
                }
            } catch (Throwable ignored) {
            }

            it.remove();
        }
    }
}
