package com.grenadeMod.client.render;

import com.grenadeMod.KS23AnimatedItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class KS23AnimatedItemModel extends GeoModel<KS23AnimatedItem> {

    @Override
    public ResourceLocation getModelResource(KS23AnimatedItem animatable) {
        return new ResourceLocation("wariumtactics", "geo/ks23.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(KS23AnimatedItem animatable) {
        return new ResourceLocation("wariumtactics", "textures/item/ks23.png");
    }

    @Override
    public ResourceLocation getAnimationResource(KS23AnimatedItem animatable) {
        return new ResourceLocation("wariumtactics", "animations/ks23.animation.json");
    }
}
