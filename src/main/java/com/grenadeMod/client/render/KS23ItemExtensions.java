package com.grenadeMod.client.render;

import com.grenadeMod.KS23AnimatedItem;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

public class KS23ItemExtensions implements IClientItemExtensions {
    private final BlockEntityWithoutLevelRenderer renderer = new KS23AnimatedItemRenderer();

    @Override
    public BlockEntityWithoutLevelRenderer getCustomRenderer() {
        return renderer;
    }
}
