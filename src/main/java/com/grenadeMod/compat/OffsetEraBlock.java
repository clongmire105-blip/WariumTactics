package com.grenadeMod.compat;

import net.mcreator.crustychunks.block.OffsetERA4Block;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * Colored entry point for Warium's staged offset-ERA sequence. The stage is
 * stored on the colored block so Warium can deplete it without replacing the
 * selected armor color with its native green block.
 */
public class OffsetEraBlock extends OffsetERA4Block {
    public static final IntegerProperty ERA_STAGE = IntegerProperty.create("era_stage", 1, 4);

    public OffsetEraBlock() {
        super();
        registerDefaultState(defaultBlockState().setValue(ERA_STAGE, 4));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block,
            net.minecraft.world.level.block.state.BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(ERA_STAGE);
    }
}
