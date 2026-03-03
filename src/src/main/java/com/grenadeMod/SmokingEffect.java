package com.grenadeMod;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

public class SmokingEffect extends MobEffect {
    public SmokingEffect() {
        super(MobEffectCategory.BENEFICIAL, 0x707070);
    }

    @Override
    public void applyEffectTick(LivingEntity entity, int amplifier) {
        if (!entity.level().isClientSide && entity instanceof Player player) {
            int duration = player.getEffect(this).getDuration();
            int elapsed = 1200 - duration; // 1 minute = 1200 ticks

            // Regeneration every 15 seconds (300 ticks) for 5 seconds (100 ticks)
            // Intervals: 0-100, 300-400, 600-700, 900-1000
            if (elapsed % 300 < 100) {
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 20, 0, false, false, false));
            }

            // Slow hunger: We can just give a small amount of saturation or reduce exhaustion
            player.getFoodData().addExhaustion(-0.01F);
        }
    }

    @Override
    public java.util.List<net.minecraft.world.item.ItemStack> getCurativeItems() {
        return java.util.Collections.emptyList();
    }

    @Override
    public boolean isDurationEffectTick(int duration, int amplifier) {
        // Apply every tick to handle regeneration timing and hunger accurately
        return true;
    }
}
