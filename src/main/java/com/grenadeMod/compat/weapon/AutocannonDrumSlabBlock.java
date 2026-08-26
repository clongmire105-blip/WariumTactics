package com.grenadeMod.compat.weapon;

import com.grenadeMod.compat.AutocannonDrumAmmoPool;
import net.mcreator.crustychunks.init.CrustyChunksModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Half-height Warium autocannon drum. Ammunition is stored under Warium's
 * native ForgeData keys, while loading is handled here so a partial reload
 * never consumes rounds that do not fit.
 */
public class AutocannonDrumSlabBlock extends DirectionalSlabBlock implements EntityBlock {

    public AutocannonDrumSlabBlock() {
        super(BlockBehaviour.Properties.of()
                .sound(SoundType.METAL)
                .strength(1.0F, 10.0F)
                .noOcclusion()
                .requiresCorrectToolForDrops());
    }

    @Override
    public InteractionResult use(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }

        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity == null) {
            return InteractionResult.PASS;
        }

        ItemStack held = player.getMainHandItem();
        AmmoEntry entry = ammoEntry(held.getItem());
        String storedType = blockEntity.getPersistentData().getString(AutocannonDrumAmmoPool.TAG_AMMO_TYPE);
        int storedAmmo = Math.max(0, (int) Math.floor(
                blockEntity.getPersistentData().getDouble(AutocannonDrumAmmoPool.TAG_AMMO)));

        if (entry == null) {
            if (held.isEmpty() && storedAmmo > 0 && !level.isClientSide) {
                Item unloadItem = itemForAmmoType(storedType);
                if (unloadItem != null) {
                    ItemEntity dropped = new ItemEntity(
                            level,
                            pos.getX() + 0.5D,
                            pos.getY() + 0.75D,
                            pos.getZ() + 0.5D,
                            new ItemStack(unloadItem));
                    dropped.setDefaultPickUpDelay();
                    level.addFreshEntity(dropped);
                    writeAmmo(level, pos, state, blockEntity, storedType, storedAmmo - 1);
                    showAmmo(player, storedType, storedAmmo - 1,
                            AutocannonDrumAmmoPool.slabCapacityForAmmoType(storedType, state));
                    playReloadSound(level, pos);
                    return InteractionResult.SUCCESS;
                }
            }
            return InteractionResult.PASS;
        }

        if (!storedType.isEmpty() && !"Null".equals(storedType) && !storedType.equals(entry.ammoType())) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.literal("Different ammunition type loaded"), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        int capacity = AutocannonDrumAmmoPool.slabCapacityForAmmoType(entry.ammoType(), state);
        int accepted = Math.min(held.getCount(), Math.max(0, capacity - storedAmmo));
        if (accepted <= 0) {
            if (!level.isClientSide) {
                showAmmo(player, entry.ammoType(), storedAmmo, capacity);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        if (!level.isClientSide) {
            if (!player.getAbilities().instabuild) {
                held.shrink(accepted);
            }
            int updatedAmmo = storedAmmo + accepted;
            writeAmmo(level, pos, state, blockEntity, entry.ammoType(), updatedAmmo);
            showAmmo(player, entry.ammoType(), updatedAmmo, capacity);
            playReloadSound(level, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static void writeAmmo(
            Level level,
            BlockPos pos,
            BlockState state,
            BlockEntity blockEntity,
            String ammoType,
            int ammo) {
        int clamped = Math.max(0, ammo);
        blockEntity.getPersistentData().putDouble(AutocannonDrumAmmoPool.TAG_AMMO, clamped);
        blockEntity.getPersistentData().putString(
                AutocannonDrumAmmoPool.TAG_AMMO_TYPE,
                clamped == 0 ? "Null" : ammoType);
        blockEntity.setChanged();
        level.sendBlockUpdated(pos, state, state, 3);
    }

    private static void showAmmo(Player player, String ammoType, int ammo, int capacity) {
        // Warium uses a type header with gold count/capacity and a dark divider.
        Component message = Component.literal(ammoType + " ").withStyle(ChatFormatting.DARK_RED)
                .append(Component.literal(Integer.toString(ammo)).withStyle(ChatFormatting.GOLD))
                .append(Component.literal("/").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal(Integer.toString(capacity)).withStyle(ChatFormatting.GOLD));
        player.displayClientMessage(message, true);
    }

    private static void playReloadSound(Level level, BlockPos pos) {
        level.playSound(null, pos, SoundEvents.LANTERN_PLACE, SoundSource.NEUTRAL, 3.0F, 2.0F);
    }

    private static AmmoEntry ammoEntry(Item item) {
        if (item == CrustyChunksModItems.HUGE_BULLET.get()) {
            return new AmmoEntry("Small");
        }
        if (item == CrustyChunksModItems.HUGE_HE_BULLET.get()) {
            return new AmmoEntry("SmallHE");
        }
        if (item == CrustyChunksModItems.SMALL_SHELL.get()) {
            return new AmmoEntry("Large");
        }
        if (item == CrustyChunksModItems.SMALL_FLAK_SHELL.get()) {
            return new AmmoEntry("LargePF");
        }
        if (item == CrustyChunksModItems.SMALL_AP_SHELL.get()) {
            return new AmmoEntry("LargeAP");
        }
        return null;
    }

    private static Item itemForAmmoType(String ammoType) {
        return switch (ammoType) {
            case "Small" -> CrustyChunksModItems.HUGE_BULLET.get();
            case "SmallHE" -> CrustyChunksModItems.HUGE_HE_BULLET.get();
            case "Large" -> CrustyChunksModItems.SMALL_SHELL.get();
            case "LargePF" -> CrustyChunksModItems.SMALL_FLAK_SHELL.get();
            case "LargeAP" -> CrustyChunksModItems.SMALL_AP_SHELL.get();
            default -> null;
        };
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AutocannonDrumSlabBlockEntity(pos, state);
    }

    private record AmmoEntry(String ammoType) {}
}
