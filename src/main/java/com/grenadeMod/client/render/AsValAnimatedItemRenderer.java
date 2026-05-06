package com.grenadeMod.client.render;

import com.grenadeMod.compat.asval.AsValAnimatedItem;
import software.bernie.geckolib.renderer.GeoItemRenderer;

public class AsValAnimatedItemRenderer extends GeoItemRenderer<AsValAnimatedItem> {
    public AsValAnimatedItemRenderer() {
        super(new AsValAnimatedItemModel());
    }
}
