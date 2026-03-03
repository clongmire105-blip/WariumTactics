package com.grenadeMod;

import net.minecraft.world.effect.MobEffect;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModMobEffects {
    public static final DeferredRegister<MobEffect> MOB_EFFECTS =
            DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, grenadeMod.MODID);

    public static final RegistryObject<MobEffect> SMOKING = MOB_EFFECTS.register("smoking",
            () -> new SmokingEffect() {
                @Override
                public java.util.List<net.minecraft.world.item.ItemStack> getCurativeItems() {
                    return java.util.Collections.emptyList();
                }
            }.addAttributeModifier(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED, "7107DE5E-7CE8-4030-940E-514C1F160890", 0.0, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION));

    public static final RegistryObject<MobEffect> NICOTINE_ADDICT = MOB_EFFECTS.register("nicotine_addict",
            () -> new NicotineAddictEffect());

    public static void register(IEventBus eventBus) {
        MOB_EFFECTS.register(eventBus);
    }
}
