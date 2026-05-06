package com.grenadeMod.compat.fuel;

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
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID)
public class FuelTankLinkHandler {

    private static final ResourceLocation LINKER_ID = new ResourceLocation("valkyrien_warium", "linker");
    private static final ResourceLocation MULTI_LINKER_ID = new ResourceLocation("valkyrien_warium", "multi_linker_tool");
    private static final String KEY_SELECTED_X = "SelectedX";
    private static final String KEY_SELECTED_Y = "SelectedY";
    private static final String KEY_SELECTED_Z = "SelectedZ";

    private static boolean isLinkerTool(ItemStack stack) {
        ResourceLocation id = ForgeRegistries.ITEMS.getKey(stack.getItem());
        return id != null && (id.equals(LINKER_ID) || id.equals(MULTI_LINKER_ID));
    }

    private static boolean isCrustyChunksFuelTank(Level level, BlockPos pos, BlockEntity be) {
        if (be == null) return false;

        ResourceLocation blockId = ForgeRegistries.BLOCKS.getKey(level.getBlockState(pos).getBlock());
        if (blockId == null || !"crusty_chunks".equals(blockId.getNamespace())) return false;

        boolean hasFluid = be.getCapability(ForgeCapabilities.FLUID_HANDLER).isPresent();
        if (!hasFluid) return false;

        String path = blockId.getPath().toLowerCase();
        return path.contains("fuel") && path.contains("tank");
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
        BlockEntity be = level.getBlockEntity(tankPos);
        if (!isCrustyChunksFuelTank(level, tankPos, be)) return;

        BlockPos controlPos = BlockPos.containing(
                tag.getDouble(KEY_SELECTED_X),
                tag.getDouble(KEY_SELECTED_Y),
                tag.getDouble(KEY_SELECTED_Z)
        );

        CompoundTag beTag = be.getPersistentData();
        boolean alreadyLinked = false;
        if (beTag.contains("ControlPos")) {
            alreadyLinked = BlockPos.of(beTag.getLong("ControlPos")).equals(controlPos);
        } else if (beTag.contains("ControlX") && beTag.contains("ControlY") && beTag.contains("ControlZ")) {
            alreadyLinked = ((int) Math.floor(beTag.getDouble("ControlX")) == controlPos.getX())
                    && ((int) Math.floor(beTag.getDouble("ControlY")) == controlPos.getY())
                    && ((int) Math.floor(beTag.getDouble("ControlZ")) == controlPos.getZ());
        }

        beTag.putDouble("ControlX", controlPos.getX());
        beTag.putDouble("ControlY", controlPos.getY());
        beTag.putDouble("ControlZ", controlPos.getZ());
        beTag.putLong("ControlPos", controlPos.asLong());
        be.setChanged();

        FuelTankLinkSavedData.get((ServerLevel) level).linkTank(controlPos, tankPos);

        BlockState state = level.getBlockState(tankPos);
        level.sendBlockUpdated(tankPos, state, state, 3);

        if (!alreadyLinked) {
            player.displayClientMessage(Component.literal("Linked Successfully!").withStyle(ChatFormatting.GOLD), true);
        }

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }
}
