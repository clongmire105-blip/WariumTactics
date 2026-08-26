package com.grenadeMod.compat.rscamera;

import com.grenadeMod.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Camera control keycard.
 *
 * Tallyho-style behavior:
 * - Right-click RS Camera block to link (spawns the camera entity immediately and stores its UUID).
 * - While seated, right-click in the air to toggle remote camera view (reuses the stored entity).
 */
public class CameraControlCardItem extends Item {

    private static final String TAG_LINKED_POS = "RsCamPos";
    private static final String TAG_LINKED_DIM = "RsCamDim";
    // --- Camera mount offsets (tweak these to taste) ---
    // All offsets are relative to Vec3.atCenterOf(camPos).
    // TOP: camera eye above the block center.
    private static final double EYE_TOP_Y = 0.90D;
    // BOTTOM: camera eye below the block center.
    private static final double EYE_BOTTOM_Y = -0.90D;
    // FRONT: camera eye pushed forward along block facing, plus a small vertical offset.
    private static final double EYE_FRONT_OUT = 0.90D;
    private static final double EYE_FRONT_Y = 0.00D;

    public CameraControlCardItem(Properties props) {
        super(props);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    /** Link the card to an RS camera block and spawn the persistent camera entity (Tallyho-style). */
    public static void linkToCamera(ItemStack stack, ServerLevel level, BlockPos pos, ServerPlayer owner) {
        if (stack == null || pos == null || level == null) return;

        CompoundTag tag = stack.getOrCreateTag();
        tag.putLong(TAG_LINKED_POS, pos.asLong());
        tag.putString(TAG_LINKED_DIM, level.dimension().location().toString());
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
            // Server authoritative; just let swing.
            return InteractionResultHolder.success(stack);
        }

        if (!(player instanceof ServerPlayer sp)) {
            return InteractionResultHolder.pass(stack);
        }

        // Toggle off first. A seat desync must never prevent the player from escaping camera view.
        if (RsCameraViewState.isViewing(sp)) {
            RsCameraViewState.stopViewing(sp);
            return InteractionResultHolder.success(stack);
        }

        // Starting a view still requires the player to be seated / riding something.
        if (!sp.isPassenger()) {
            sp.displayClientMessage(net.minecraft.network.chat.Component.literal("You must be seated to use the camera."), true);
            return InteractionResultHolder.pass(stack);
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

        // Ensure the camera block owns a persistent camera entity (one per camera block).
        RsRemoteCameraEntity camEnt = RsCameraEntityManager.ensure(targetLevel, linkPos, sp);
        if (camEnt == null) {
            sp.displayClientMessage(net.minecraft.network.chat.Component.literal("Failed to ensure camera entity."), true);
            return InteractionResultHolder.pass(stack);
        }

        RsCameraViewState.startViewing(sp, vehicle, dimKey, linkPos, camEnt);
        return InteractionResultHolder.success(stack);
    }
}
