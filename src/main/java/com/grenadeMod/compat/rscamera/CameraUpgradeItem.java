package com.grenadeMod.compat.rscamera;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** A camera-only upgrade with a concise explanation in inventories and the upgrade menu. */
public class CameraUpgradeItem extends Item {
    private final String tooltip;

    public CameraUpgradeItem(Properties properties, String tooltip) {
        super(properties);
        this.tooltip = tooltip;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltipComponents, TooltipFlag flag) {
        tooltipComponents.add(Component.literal(tooltip).withStyle(ChatFormatting.GRAY));
    }
}
