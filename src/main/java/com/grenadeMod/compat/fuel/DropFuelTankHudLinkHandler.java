package com.grenadeMod.compat.fuel;

import com.grenadeMod.ModBlocks;
import com.grenadeMod.grenadeMod;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Allows linking a Drop Fuel Tank to a vehicle control node using Valkyrien Warium linker tools.
 * This link is used for HUD display only. Fuel transfer still uses the fuel hose link.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID)
public class DropFuelTankHudLinkHandler {

    private static final ResourceLocation LINKER_ID = new ResourceLocation("valkyrien_warium", "linker");
    private static final ResourceLocation MULTI_LINKER_ID = new ResourceLocation("valkyrien_warium", "multi_linker_tool");
    private static final String KEY_SELECTED_X = "SelectedX";
    private static final String KEY_SELECTED_Y = "SelectedY";
    private static final String KEY_SELECTED_Z = "SelectedZ";

    private static boolean isLinkerTool(ItemStack stack) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return id != null && (id.equals(LINKER_ID) || id.equals(MULTI_LINKER_ID));
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        if (level.isClientSide) return;

        Player player = event.getEntity();
        ItemStack held = player.getItemInHand(event.getHand());
        if (!isLinkerTool(held)) return;

        CompoundTag tag = held.getTag();
        if (tag == null) return;
        if (!tag.contains(KEY_SELECTED_X) || !tag.contains(KEY_SELECTED_Y) || !tag.contains(KEY_SELECTED_Z)) return;

        BlockPos tankPos = event.getPos();
        BlockState tankState = level.getBlockState(tankPos);
        if (tankState.getBlock() != ModBlocks.DROP_FUEL_TANK.get()) return;

        BlockEntity be = level.getBlockEntity(tankPos);
        if (!(be instanceof DropFuelTankBlockEntity tankBe)) return;

        BlockPos controlPos = BlockPos.containing(
                tag.getDouble(KEY_SELECTED_X),
                tag.getDouble(KEY_SELECTED_Y),
                tag.getDouble(KEY_SELECTED_Z)
        );

        CompoundTag pd = tankBe.getPersistentData();
        boolean alreadyLinked = pd.contains("HudControlPos") && BlockPos.of(pd.getLong("HudControlPos")).equals(controlPos);

        pd.putLong("HudControlPos", controlPos.asLong());
        pd.putDouble("HudControlX", controlPos.getX());
        pd.putDouble("HudControlY", controlPos.getY());
        pd.putDouble("HudControlZ", controlPos.getZ());
        tankBe.setChanged();

        DropFuelTankHudLinkSavedData.get((ServerLevel) level).link(controlPos, tankPos);

        level.sendBlockUpdated(tankPos, tankState, tankState, 3);

        if (!alreadyLinked) {
            player.displayClientMessage(Component.literal("Linked Successfully!").withStyle(ChatFormatting.GOLD), true);
        }

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }
}
