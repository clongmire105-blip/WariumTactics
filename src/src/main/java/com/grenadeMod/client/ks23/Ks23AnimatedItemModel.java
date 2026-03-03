package com.grenadeMod.client.ks23;

import com.grenadeMod.compat.ks23.Ks23AnimatedItem;
import com.grenadeMod.grenadeMod;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

public class Ks23AnimatedItemModel extends GeoModel<Ks23AnimatedItem> {

    @Override
    public ResourceLocation getModelResource(Ks23AnimatedItem animatable) {
        return new ResourceLocation(grenadeMod.MODID, "geo/ks23.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(Ks23AnimatedItem animatable) {
        return new ResourceLocation(grenadeMod.MODID, "textures/item/ks23.png");
    }

    @Override
    public ResourceLocation getAnimationResource(Ks23AnimatedItem animatable) {
        return new ResourceLocation(grenadeMod.MODID, "animations/ks23.animation.json");
    }
}
