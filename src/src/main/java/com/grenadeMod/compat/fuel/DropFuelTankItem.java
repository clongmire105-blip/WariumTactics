package com.grenadeMod.compat.fuel;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.templates.FluidTank;

import javax.annotation.Nullable;
import java.util.List;

public class DropFuelTankItem extends BlockItem {

    public DropFuelTankItem(Block block, Item.Properties props) {
        super(block, props);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        CompoundTag beTag = stack.getTagElement("BlockEntityTag");
        if (beTag != null && beTag.contains("fluidTank", CompoundTag.TAG_COMPOUND)) {
            // Best-effort: read only amount + fluid registry name.
            FluidTank tmp = new FluidTank(DropFuelTankBlockEntity.CAPACITY_MB);
            tmp.readFromNBT(beTag.getCompound("fluidTank"));
            FluidStack fs = tmp.getFluid();
            if (!fs.isEmpty()) {
                tooltip.add(Component.literal("Fuel: " + fs.getAmount() + "mB"));
                tooltip.add(Component.literal("Type: " + fs.getDisplayName().getString()));
            } else {
                tooltip.add(Component.literal("Fuel: 0mB"));
            }
        }
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
