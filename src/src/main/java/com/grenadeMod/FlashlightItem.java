package com.grenadeMod;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class FlashlightItem extends Item {
    public FlashlightItem(Properties properties) {
        super(properties);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!level.isClientSide && entity instanceof Player player) {
            boolean inHand = player.getMainHandItem() == stack || player.getOffhandItem() == stack;
            if (inHand) {
                FlashlightHandler.updateFlashlight(player);
            }
        }
    }
}
