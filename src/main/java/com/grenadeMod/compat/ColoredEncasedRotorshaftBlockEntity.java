package com.grenadeMod.compat;

import com.grenadeMod.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class ColoredEncasedRotorshaftBlockEntity extends BlockEntity {
    public ColoredEncasedRotorshaftBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.COLORED_ENCASED_ROTORSHAFT_BE.get(), pos, state);
    }
}
