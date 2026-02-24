package com.grenadeMod.mixin;

import net.mcreator.crustychunks.entity.RocketEntity;
import net.mcreator.crustychunks.procedures.LargeExplosionProcedure;
import net.minecraft.world.level.Level;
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
 * IMPORTANT: This mixin must be listed in mixins.wariumtactics.json or it will not run.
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
        explodeLargeRocket(level, pos);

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
        explodeLargeRocket(level, pos);

        self.discard();
        ci.cancel();
    }

    /** Use the same explosion chain CrustyChunks uses for the large_rocket entity. */
    private static void explodeLargeRocket(Level level, Vec3 hit) {
        // LargeExplosionProcedure.execute(LevelAccessor, x, y, z)
        LargeExplosionProcedure.execute(level, hit.x, hit.y, hit.z);
    }
}
