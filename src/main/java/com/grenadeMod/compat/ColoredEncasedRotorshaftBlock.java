package com.grenadeMod.compat;

import net.mcreator.valkyrienwarium.block.EncasedRotorshaftBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class ColoredEncasedRotorshaftBlock extends EncasedRotorshaftBlock {
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ColoredEncasedRotorshaftBlockEntity(pos, state);
    }
}
