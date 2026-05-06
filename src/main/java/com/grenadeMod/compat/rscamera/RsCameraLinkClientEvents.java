package com.grenadeMod.compat.rscamera;

import com.grenadeMod.compat.ModNetworking;
import com.grenadeMod.grenadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Client-side hook to make RS camera -> control node linking reliable on VS ships.
 * We send an explicit C2S packet when the player clicks an RS camera block with a linker tool.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public class RsCameraLinkClientEvents {

    private static final ResourceLocation LINKER_ID = new ResourceLocation("valkyrien_warium", "linker");
    private static final ResourceLocation MULTI_LINKER_ID = new ResourceLocation("valkyrien_warium", "multi_linker_tool");

    private static boolean isLinker(ItemStack stack) {
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key != null && (key.equals(LINKER_ID) || key.equals(MULTI_LINKER_ID));
    }

    private static BlockPos readSelectedControlPos(ItemStack held) {
        CompoundTag it = held.getTag();
        if (it == null || !it.contains("SelectedX") || !it.contains("SelectedY") || !it.contains("SelectedZ")) return null;
        return BlockPos.containing(it.getDouble("SelectedX"), it.getDouble("SelectedY"), it.getDouble("SelectedZ"));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock e) {
        if (e.getHand() != InteractionHand.MAIN_HAND) return;
        Level level = e.getLevel();
        if (!level.isClientSide) return;

        ItemStack held = e.getItemStack();
        if (!isLinker(held)) return;

        BlockPos cameraPos = e.getPos();
        if (!(level.getBlockState(cameraPos).getBlock() instanceof RsCameraBlock)) return;

        BlockPos control = readSelectedControlPos(held);
        if (control == null) return;

        // Send explicit server packet (ship-safe).
        ModNetworking.INSTANCE.sendToServer(new RsCameraLinkC2SPacket(control, cameraPos));
    }
}
