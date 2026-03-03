package com.grenadeMod.compat.rscamera;

import com.grenadeMod.compat.ModNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Camera control keycard.
 *
 * - Right-click RS Camera block to link.
 * - While seated, right-click in the air to toggle remote camera view.
 */
public class CameraControlCardItem extends Item {

    private static final String TAG_LINKED_POS = "RsCamPos";
    private static final String TAG_LINKED_DIM = "RsCamDim";

    public CameraControlCardItem(Properties props) {
        super(props);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    public static void linkToCamera(ItemStack stack, Level level, BlockPos pos) {
        if (stack == null || pos == null || level == null) return;
        CompoundTag tag = stack.getOrCreateTag();
        tag.putLong(TAG_LINKED_POS, pos.asLong());
        ResourceLocation dimId = level.dimension().location();
        tag.putString(TAG_LINKED_DIM, dimId.toString());
    }

    public static BlockPos getLinkedPos(ItemStack stack) {
        if (stack == null || !stack.hasTag()) return null;
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(TAG_LINKED_POS)) return null;
        return BlockPos.of(tag.getLong(TAG_LINKED_POS));
    }

    public static ResourceLocation getLinkedDim(ItemStack stack) {
        if (stack == null || !stack.hasTag()) return null;
        CompoundTag tag = stack.getTag();
        if (tag == null) return null;
        String s = tag.getString(TAG_LINKED_DIM);
        if (s == null || s.isEmpty()) return null;
        return ResourceLocation.tryParse(s);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            // server authoritative; just let swing
            return InteractionResultHolder.success(stack);
        }

        if (!(player instanceof ServerPlayer sp)) {
            return InteractionResultHolder.pass(stack);
        }

        // Must be seated / riding something.
        if (!sp.isPassenger()) {
            sp.displayClientMessage(net.minecraft.network.chat.Component.literal("You must be seated to use the camera."), true);
            return InteractionResultHolder.pass(stack);
        }

        // Toggle off if already viewing.
        if (RsCameraViewState.isViewing(sp)) {
            RsCameraViewState.stopViewing(sp);
            return InteractionResultHolder.success(stack);
        }

        BlockPos linkPos = getLinkedPos(stack);
        ResourceLocation linkDim = getLinkedDim(stack);
        if (linkPos == null || linkDim == null) {
            sp.displayClientMessage(net.minecraft.network.chat.Component.literal("This card is not linked to a camera."), true);
            return InteractionResultHolder.pass(stack);
        }

        ResourceKey<Level> dimKey = ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, linkDim);
        ServerLevel targetLevel = sp.server.getLevel(dimKey);
        if (targetLevel == null) {
            sp.displayClientMessage(net.minecraft.network.chat.Component.literal("Linked camera dimension is not available."), true);
            return InteractionResultHolder.pass(stack);
        }

        // Rendering remote dimensions is not supported (the client stays in the player's current level).
        if (!sp.level().dimension().equals(dimKey)) {
            sp.displayClientMessage(net.minecraft.network.chat.Component.literal("Camera must be in the same dimension."), true);
            return InteractionResultHolder.pass(stack);
        }

        // Verify block still exists.
        if (!(targetLevel.getBlockState(linkPos).getBlock() instanceof RsCameraBlock)) {
            sp.displayClientMessage(net.minecraft.network.chat.Component.literal("Linked camera block is missing."), true);
            return InteractionResultHolder.pass(stack);
        }

        // Snapshot the current vehicle; we keep the player mounted.
        Entity vehicle = sp.getVehicle();
        if (vehicle == null) {
            sp.displayClientMessage(net.minecraft.network.chat.Component.literal("You must be seated to use the camera."), true);
            return InteractionResultHolder.pass(stack);
        }

        RsCameraViewState.startViewing(sp, vehicle, dimKey, linkPos);
        return InteractionResultHolder.success(stack);
    }
}
