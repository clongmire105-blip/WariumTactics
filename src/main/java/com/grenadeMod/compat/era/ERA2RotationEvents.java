package com.grenadeMod.compat.era;

import com.grenadeMod.grenadeMod;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Lets players rotate Warium's actual two-tile ERA around the face it is mounted to.
 *
 * Sneak + right-click crusty_chunks:era_2 with an empty hand to cycle:
 * bottom -> right -> top -> left.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ERA2RotationEvents {
    private static final ResourceLocation ERA_2_ID = new ResourceLocation("crusty_chunks", "era_2");

    private ERA2RotationEvents() {
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (!event.getEntity().isShiftKeyDown()) return;

        ItemStack held = event.getEntity().getMainHandItem();
        if (!held.isEmpty()) return;

        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);

        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(state.getBlock());
        if (!ERA_2_ID.equals(id)) return;
        if (!state.hasProperty(RotatableEra2Properties.FACE_ROTATION)) return;

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));

        if (level.isClientSide) return;

        ERA2FaceRotation next = state.getValue(RotatableEra2Properties.FACE_ROTATION).next();
        level.setBlock(pos, state.setValue(RotatableEra2Properties.FACE_ROTATION, next), 3);

        if (event.getEntity() instanceof ServerPlayer player) {
            player.displayClientMessage(
                    Component.literal("ERA rotation: " + next.getSerializedName()).withStyle(ChatFormatting.GOLD),
                    true
            );
        }
    }
}
