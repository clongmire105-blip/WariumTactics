package com.grenadeMod.mixin;

import net.mcreator.crustychunks.entity.RocketEntity;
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
 * Heavy-strike impact override for Warium's RocketEntity.
 *
 * We avoid depending on wariumapi at runtime (optional mod). Instead we mix into
 * RocketEntity's hit handlers directly and replace the default explosion when
 * the rocket is marked as our heavy-strike variant.
 */
@Mixin(value = RocketEntity.class, remap = false)
public abstract class RocketEntityHeavyImpactMixin {

    private static final String NBT_FLAG = "WT_HeavyStrike";

    @Inject(
            method = "m_5790_(Lnet/minecraft/world/phys/EntityHitResult;)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void wariumtactics$onHitEntity(EntityHitResult hit, CallbackInfo ci) {
        RocketEntity self = (RocketEntity) (Object) this;
        Level level = self.level();
        if (level.isClientSide) return;

        if (!self.getPersistentData().getBoolean(NBT_FLAG)) return;

        Vec3 pos = hit.getLocation();
        explodeHeavy(level, pos);

        self.discard();
        ci.cancel();
    }

    @Inject(
            method = "m_8060_(Lnet/minecraft/world/phys/BlockHitResult;)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private void wariumtactics$onHitBlock(BlockHitResult hit, CallbackInfo ci) {
        RocketEntity self = (RocketEntity) (Object) this;
        Level level = self.level();
        if (level.isClientSide) return;

        if (!self.getPersistentData().getBoolean(NBT_FLAG)) return;

        Vec3 pos = hit.getLocation();
        explodeHeavy(level, pos);

        self.discard();
        ci.cancel();
    }

    private static void explodeHeavy(Level level, Vec3 hit) {
        // Two-layer blast: one that breaks blocks and one "visual" blast without block damage.
        level.explode(null, hit.x, hit.y, hit.z, 8.0f, ExplosionInteraction.TNT);
        level.explode(null, hit.x, hit.y, hit.z, 12.0f, ExplosionInteraction.NONE);
    }
}
