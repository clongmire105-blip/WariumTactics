package com.grenadeMod.mixin;

import net.mcreator.crustychunks.entity.StrikeSpearProjectileEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.Level.ExplosionInteraction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Overrides Strike Spear detonation when the missile is marked as our heavy variant.
 *
 * IMPORTANT: We do NOT depend on any external "Warium API" jar at runtime.
 * This is a direct mixin into Warium's StrikeSpearProjectileEntity.
 */
// StrikeSpearProjectileEntity comes from Warium and ships with obfuscated method names.
// Disable remapping and target the real names directly.
@Mixin(value = StrikeSpearProjectileEntity.class, remap = false)
public abstract class StrikeSpearHeavyImpactMixin {

    private static final String NBT_FLAG = "WT_HeavyStrike";

    // onHitEntity(EntityHitResult) is named m_5790_(Lnet/minecraft/world/phys/EntityHitResult;)V in the shipped Warium jar.
    @Inject(method = "m_5790_(Lnet/minecraft/world/phys/EntityHitResult;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void wt_onHitEntity(EntityHitResult hit, CallbackInfo ci) {
        if (tryHeavyDetonate(hit.getLocation())) {
            ci.cancel();
        }
    }

    // onHitBlock(BlockHitResult) is named m_8060_(Lnet/minecraft/world/phys/BlockHitResult;)V in the shipped Warium jar.
    @Inject(method = "m_8060_(Lnet/minecraft/world/phys/BlockHitResult;)V", at = @At("HEAD"), cancellable = true, remap = false)
    private void wt_onHitBlock(BlockHitResult hit, CallbackInfo ci) {
        if (tryHeavyDetonate(hit.getLocation())) {
            ci.cancel();
        }
    }

    private boolean tryHeavyDetonate(Vec3 hitPos) {
        StrikeSpearProjectileEntity self = (StrikeSpearProjectileEntity) (Object) this;
        if (!self.getPersistentData().getBoolean(NBT_FLAG)) {
            return false;
        }

        Level level = self.level();
        if (level.isClientSide) {
            return true; // client: suppress client-side effects; server will handle
        }

        // Heavier detonation than stock strike spear.
        level.explode(null, hitPos.x, hitPos.y, hitPos.z, 8.0f, ExplosionInteraction.TNT);
        level.explode(null, hitPos.x, hitPos.y, hitPos.z, 12.0f, ExplosionInteraction.NONE);

        self.discard();
        return true;
    }
}
