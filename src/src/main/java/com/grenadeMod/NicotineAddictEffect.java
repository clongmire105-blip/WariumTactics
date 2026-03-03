package com.grenadeMod;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

public class NicotineAddictEffect extends MobEffect {
    public NicotineAddictEffect() {
        super(MobEffectCategory.HARMFUL, 0x3b2a1a);
    }

    @Override
    public void applyEffectTick(LivingEntity entity, int amplifier) {
        if (!entity.level().isClientSide && entity instanceof Player player) {
            // 25% chance
            if (entity.getRandom().nextFloat() < 0.25F) {
                // Apply weakness, mining fatigue and slowness for 5 minutes (6000 ticks)
                player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 6000, 0));
                player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 6000, 0));
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 6000, 0));
            }
        }
    }

    @Override
    public boolean isDurationEffectTick(int duration, int amplifier) {
        // Trigger every 10 minutes (12000 ticks). 
        // If applied for 72000 ticks (1 hour), it will trigger at 60000, 48000, 36000, 24000, 12000.
        // We skip 72000 to avoid immediate trigger on application.
        return duration > 0 && duration < 72000 && duration % 12000 == 0;
    }
}
