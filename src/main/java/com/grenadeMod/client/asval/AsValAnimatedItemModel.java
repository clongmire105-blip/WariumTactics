package com.grenadeMod.client.asval;

import com.grenadeMod.compat.asval.AsValAnimatedItem;
import com.grenadeMod.grenadeMod;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class AsValAnimatedItemModel extends GeoModel<AsValAnimatedItem> {
    @Override
    public ResourceLocation getModelResource(AsValAnimatedItem animatable) {
        return new ResourceLocation(grenadeMod.MODID, "geo/as_val.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(AsValAnimatedItem animatable) {
        return new ResourceLocation(grenadeMod.MODID, "textures/item/as_val.png");
    }

    @Override
    public ResourceLocation getAnimationResource(AsValAnimatedItem animatable) {
        return new ResourceLocation(grenadeMod.MODID, "animations/as_val.animation.json");
    }
}
