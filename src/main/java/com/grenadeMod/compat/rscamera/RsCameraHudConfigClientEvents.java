package com.grenadeMod.compat.rscamera;

import com.grenadeMod.grenadeMod;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Client-side: right-click RS camera block with control_shifter or multi_configure_tool to open
 * the camera HUD color/toggle UI.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public class RsCameraHudConfigClientEvents {

    private static final ResourceLocation CONTROL_SHIFTER_ID = new ResourceLocation("valkyrien_warium", "control_shifter");
    private static final ResourceLocation MULTI_CONFIGURE_ID = new ResourceLocation("valkyrien_warium", "multi_configure_tool");

    // Debounce: prevents immediately reopening the screen when the player is holding right-click.
    private static long lastCloseGameTime = -9999L;

    private static boolean isConfigTool(ItemStack stack) {
        ResourceLocation key = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return key != null && (key.equals(CONTROL_SHIFTER_ID) || key.equals(MULTI_CONFIGURE_ID));
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock e) {
        Level level = e.getLevel();
        if (!level.isClientSide) return;

        if (!isConfigTool(e.getItemStack())) return;

        BlockPos pos = e.getPos();
        var bs = level.getBlockState(pos);
        if (!(bs.getBlock() instanceof RsCameraBlock)) return;

        // Cancel base interaction and open UI
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.SUCCESS);

        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            long now = mc.level.getGameTime();
            if (now - lastCloseGameTime < 5) return;
        }

        if (mc.screen == null) {
            mc.setScreen(new RsCameraHudConfigScreen(pos));
        }
    }

    public static void markClosed() {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.level != null) {
            lastCloseGameTime = mc.level.getGameTime();
        }
    }
}
