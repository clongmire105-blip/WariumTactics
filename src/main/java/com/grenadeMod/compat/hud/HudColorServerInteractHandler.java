package com.grenadeMod.compat.hud;

import com.grenadeMod.grenadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Server-side cancel to prevent base control-node interactions when the user is in HUD-color config mode.
 * Actual color application happens via {@link SetHudColorC2SPacket}.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID)
public class HudColorServerInteractHandler {

    private static final ResourceLocation CONTROL_SHIFTER_ID = new ResourceLocation("valkyrien_warium", "control_shifter");
    private static final ResourceLocation MULTI_CONFIGURE_ID = new ResourceLocation("valkyrien_warium", "multi_configure_tool");
    private static final ResourceLocation CONTROL_NODE_BLOCK_ID = new ResourceLocation("valkyrien_warium", "vehicle_control_node");

    private static boolean isItem(ItemStack stack, ResourceLocation id) {
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key != null && key.equals(id);
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock e) {
        Level level = e.getLevel();
        if (level.isClientSide) return;

        Player player = e.getEntity();
        ItemStack held = player.getItemInHand(e.getHand());
        if (!isItem(held, CONTROL_SHIFTER_ID) && !isItem(held, MULTI_CONFIGURE_ID)) return;

        BlockPos pos = e.getPos();
        ResourceLocation blockId = ForgeRegistries.BLOCKS.getKey(level.getBlockState(pos).getBlock());
        if (blockId == null || !blockId.equals(CONTROL_NODE_BLOCK_ID)) return;

        // This interaction is reserved for HUD-color config.
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.SUCCESS);
    }
}
