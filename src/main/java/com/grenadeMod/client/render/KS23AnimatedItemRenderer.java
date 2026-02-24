package com.grenadeMod.client.render;

import com.grenadeMod.KS23AnimatedItem;
import software.bernie.geckolib.renderer.GeoItemRenderer;

public class KS23AnimatedItemRenderer extends GeoItemRenderer<KS23AnimatedItem> {
    public KS23AnimatedItemRenderer() {
        super(new KS23AnimatedItemModel());
    }
}
