package com.grenadeMod.mixin;

import com.grenadeMod.compat.weapon.WariumGrenadePhysics;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractArrow.class)
public abstract class WariumGrenadeAbstractArrowPhysicsMixin {
    @Shadow
    protected boolean inGround;

    @Shadow
    protected int inGroundTime;

    @Inject(method = "onHitBlock", at = @At("HEAD"), cancellable = true)
    private void wariumtactics$bounceWariumGrenade(BlockHitResult hit, CallbackInfo ci) {
        AbstractArrow self = (AbstractArrow) (Object) this;
        if (WariumGrenadePhysics.bounceOnBlock(self, hit)) {
            wariumtactics$keepMoving(self);
            ci.cancel();
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void wariumtactics$rollWariumGrenade(CallbackInfo ci) {
        AbstractArrow self = (AbstractArrow) (Object) this;
        if (WariumGrenadePhysics.applyRollingFriction(self)) {
            wariumtactics$keepMoving(self);
        }
    }

    private void wariumtactics$keepMoving(AbstractArrow self) {
        this.inGround = false;
        this.inGroundTime = 0;
        self.shakeTime = 0;
    }
}
