package com.grenadeMod.client.render;

import com.grenadeMod.compat.asval.AsValAnimatedItem;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class AsValAnimatedItemModel extends GeoModel<AsValAnimatedItem> {
    @Override
    public ResourceLocation getModelResource(AsValAnimatedItem animatable) {
        return new ResourceLocation("wariumtactics", "geo/as_val.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(AsValAnimatedItem animatable) {
        return new ResourceLocation("wariumtactics", "textures/item/as_val.png");
    }

    @Override
    public ResourceLocation getAnimationResource(AsValAnimatedItem animatable) {
        return new ResourceLocation("wariumtactics", "animations/as_val.animation.json");
    }
}
