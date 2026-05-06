package com.grenadeMod.compat.rscamera;

import com.grenadeMod.compat.ModNetworking;
import com.grenadeMod.compat.weapon.WeaponHudService;
import com.grenadeMod.grenadeMod;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Client-side hook to make crusty_chunks:cable linking ship-safe.
 *
 * Flow:
 *  - Right-click RS camera block with cable => send select packet (Position 1)
 *  - Right-click a whitelisted weapon block with cable => send link packet (Position 2)
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public class RsCameraAimCableClientEvents {

    private static final ResourceLocation CABLE_ID = new ResourceLocation("crusty_chunks", "cable");

    // Debounce to avoid double-firing on held right-click / duplicate interaction packets.
    private static long rs$lastSendGameTime = -9999;
    private static BlockPos rs$lastSendPos = null;
    private static int rs$lastSendKind = 0;

    private static boolean rs$debounce(Level level, BlockPos pos, int kind) {
        if (level == null || pos == null) return false;
        long gt = level.getGameTime();
        if (gt - rs$lastSendGameTime <= 2 && kind == rs$lastSendKind && pos.equals(rs$lastSendPos)) {
            return true;
        }
        rs$lastSendGameTime = gt;
        rs$lastSendPos = pos.immutable();
        rs$lastSendKind = kind;
        return false;
    }

    private static boolean isCable(ItemStack stack) {
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key != null && key.equals(CABLE_ID);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock e) {
        if (e.getHand() != InteractionHand.MAIN_HAND) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) return;

        ItemStack held = e.getItemStack();
        if (!isCable(held)) return;

        Level level = e.getLevel();
        if (level == null) return;

        BlockPos pos = e.getPos();
        BlockState state = level.getBlockState(pos);
        if (state == null) return;

        // Camera selection
        if (state.getBlock() instanceof RsCameraBlock) {
            if (rs$debounce(level, pos, 1)) return;
            ModNetworking.INSTANCE.sendToServer(new RsCameraAimSelectC2SPacket(pos));
            e.setCanceled(true);
            e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            return;
        }

        // Weapon selection (position 2)
        ResourceLocation bid = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        if (bid != null && WeaponHudService.hasAbbrev(bid)) {
            if (rs$debounce(level, pos, 2)) return;
            ModNetworking.INSTANCE.sendToServer(new RsCameraAimLinkC2SPacket(pos));
            e.setCanceled(true);
            e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        }
    }
}
