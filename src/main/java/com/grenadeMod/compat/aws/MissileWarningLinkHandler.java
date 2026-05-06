package com.grenadeMod.compat.aws;

import com.grenadeMod.grenadeMod;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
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

/** Makes valkyrien_warium:advanced_warning_system linkable to a vehicle control node for HUD display. */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID)
public final class MissileWarningLinkHandler {
    private MissileWarningLinkHandler() {}

    private static final ResourceLocation LINKER_ID = new ResourceLocation("valkyrien_warium", "linker");
    private static final ResourceLocation MULTI_LINKER_ID = new ResourceLocation("valkyrien_warium", "multi_linker_tool");
    private static final ResourceLocation ADVANCED_WARNING_SYSTEM = new ResourceLocation("valkyrien_warium", "advanced_warning_system");

    private static final String KEY_SELECTED_X = "SelectedX";
    private static final String KEY_SELECTED_Y = "SelectedY";
    private static final String KEY_SELECTED_Z = "SelectedZ";

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;

        Level level = event.getLevel();
        if (level.isClientSide) return;

        ItemStack held = event.getItemStack();
        if (!isLinkerTool(held)) return;

        CompoundTag itemTag = held.getTag();
        if (itemTag == null || !itemTag.contains(KEY_SELECTED_X) || !itemTag.contains(KEY_SELECTED_Y) || !itemTag.contains(KEY_SELECTED_Z)) {
            return;
        }

        BlockPos warningPos = event.getPos();
        BlockState state = level.getBlockState(warningPos);
        ResourceLocation blockId = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        if (!ADVANCED_WARNING_SYSTEM.equals(blockId)) return;

        if (!(level instanceof ServerLevel serverLevel)) return;

        BlockEntity be = level.getBlockEntity(warningPos);
        if (be == null) return;

        BlockPos controlPos = BlockPos.containing(
                itemTag.getDouble(KEY_SELECTED_X),
                itemTag.getDouble(KEY_SELECTED_Y),
                itemTag.getDouble(KEY_SELECTED_Z)
        );

        CompoundTag pd = be.getPersistentData();
        boolean alreadyLinked = pd.contains("HudControlPos") && BlockPos.of(pd.getLong("HudControlPos")).equals(controlPos);
        pd.putLong("HudControlPos", controlPos.asLong());
        pd.putDouble("HudControlX", controlPos.getX());
        pd.putDouble("HudControlY", controlPos.getY());
        pd.putDouble("HudControlZ", controlPos.getZ());
        be.setChanged();

        MissileWarningLinkSavedData.get(serverLevel).link(controlPos, warningPos);
        level.sendBlockUpdated(warningPos, state, state, 3);

        Player player = event.getEntity();
        if (!alreadyLinked) {
            player.displayClientMessage(Component.literal("Linked Successfully!").withStyle(ChatFormatting.GOLD), true);
        }

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    private static boolean isLinkerTool(ItemStack stack) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return LINKER_ID.equals(id) || MULTI_LINKER_ID.equals(id);
    }
}
