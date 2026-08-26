package com.grenadeMod.mixin;

import net.mcreator.crustychunks.init.CrustyChunksModItems;
import net.mcreator.crustychunks.procedures.AutocannonDrumReloadProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = AutocannonDrumReloadProcedure.class, remap = false)
public abstract class AutocannonDrumReloadMismatchMixin {
    @Inject(method = "execute", at = @At("HEAD"), remap = false)
    private static void wariumtactics$showMismatchedAmmo(
            LevelAccessor world,
            double x,
            double y,
            double z,
            Entity entity,
            CallbackInfo ci) {
        if (world.isClientSide() || !(entity instanceof Player player)) return;

        BlockEntity blockEntity = world.getBlockEntity(BlockPos.containing(x, y, z));
        if (blockEntity == null) return;

        String storedType = blockEntity.getPersistentData().getString("AmmoType");
        if (storedType.isEmpty() || "Null".equals(storedType)) return;

        String heldType = ammoType(player.getMainHandItem());
        if (heldType == null) {
            heldType = ammoType(player.getOffhandItem());
        }
        if (heldType != null && !storedType.equals(heldType)) {
            player.displayClientMessage(Component.literal("Different ammunition type loaded"), true);
        }
    }

    private static String ammoType(ItemStack stack) {
        Item item = stack.getItem();
        if (item == CrustyChunksModItems.HUGE_BULLET.get()) return "Small";
        if (item == CrustyChunksModItems.HUGE_HE_BULLET.get()) return "SmallHE";
        if (item == CrustyChunksModItems.SMALL_SHELL.get()) return "Large";
        if (item == CrustyChunksModItems.SMALL_FLAK_SHELL.get()) return "LargePF";
        if (item == CrustyChunksModItems.SMALL_AP_SHELL.get()) return "LargeAP";
        return null;
    }
}
