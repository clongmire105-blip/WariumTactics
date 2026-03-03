package com.grenadeMod.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Right-click a WariumVS rotor shaft with a configure tool to open a gravity GUI.
 */
@Mod.EventBusSubscriber(modid = "wariumtactics", value = Dist.CLIENT)
public class GravityConfigFeature {

    private static final ResourceLocation ROTOR_SHAFT_ID = new ResourceLocation("valkyrien_warium", "rotor_shaft");

    private static final ResourceLocation CONFIG_TOOL_1 = new ResourceLocation("valkyrien_warium", "multi_configure_tool");
    private static final ResourceLocation CONFIG_TOOL_2 = new ResourceLocation("valkyrien_warium", "tool_configurer");
    private static final ResourceLocation CONFIG_TOOL_3 = new ResourceLocation("valkyrien_warium", "control_shifter");

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock e) {
        Level level = e.getLevel();
        if (level == null || !level.isClientSide) return;

        if (!ModList.get().isLoaded("valkyrienskies")) return;
        if (!ModList.get().isLoaded("valkyrien_warium")) return;

        BlockPos pos = e.getPos();
        if (pos == null) return;

        var block = ForgeRegistries.BLOCKS.getValue(ROTOR_SHAFT_ID);
        if (block == null) return;
        if (!level.getBlockState(pos).is(block)) return;

        Player player = e.getEntity();
        if (player == null) return;

        ItemStack held = player.getItemInHand(e.getHand());
        if (!isConfigureTool(held)) return;

        e.setCancellationResult(InteractionResult.SUCCESS);
        e.setCanceled(true);
        GravityConfigClient.open(pos);
    }

    static boolean isHoldingConfigureTool(Player player) {
        if (player == null) return false;
        return isConfigureTool(player.getItemInHand(InteractionHand.MAIN_HAND))
                || isConfigureTool(player.getItemInHand(InteractionHand.OFF_HAND));
    }

    private static boolean isConfigureTool(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        Item item = stack.getItem();
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(item);
        if (id == null) return false;
        return id.equals(CONFIG_TOOL_1) || id.equals(CONFIG_TOOL_2) || id.equals(CONFIG_TOOL_3);
    }
}
