package com.grenadeMod.mixin;

import com.grenadeMod.compat.C4Tracker;
import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.CombatTracker;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CombatTracker.class)
public abstract class C4DeathMessageMixin {
    @Shadow @Final private LivingEntity mob;

    @Inject(method = "getDeathMessage", at = @At("HEAD"), cancellable = true)
    private void wariumtactics$c4BombDeathMessage(CallbackInfoReturnable<Component> cir) {
        if (mob.getPersistentData().getBoolean(C4Tracker.C4_BOMB_DEATH_TAG)) {
            cir.setReturnValue(Component.translatable("death.attack.wariumtactics.c4_bomb", mob.getDisplayName()));
        }
    }
}
