package com.grenadeMod.mixin;

import com.grenadeMod.compat.weapon.BattleCannonMuzzleBrakeParticles;
import net.mcreator.crustychunks.CrustyChunksMod;
import net.mcreator.crustychunks.init.CrustyChunksModParticleTypes;
import net.mcreator.crustychunks.procedures.CannonMuzzleFlashProducerTickProcedure;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CannonMuzzleFlashProducerTickProcedure.class, remap = false)
public abstract class CannonMuzzleFlashProducerTickProcedureMixin {

    private static final String BRAKE_ACTIVE_TAG = "WariumTacticsMuzzleBrakeActive";
    private static final String BRAKE_BURST_DONE_TAG = "WariumTacticsMuzzleBrakeBurstDone";
    private static final String BRAKE_DISCARD_QUEUED_TAG = "WariumTacticsMuzzleBrakeDiscardQueued";

    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wariumtactics$replaceBrakeMuzzleDust(LevelAccessor level,
                                                             double x,
                                                             double y,
                                                             double z,
                                                             Entity entity,
                                                             CallbackInfo ci) {
        if (entity == null) {
            return;
        }

        CompoundTag data = entity.getPersistentData();
        boolean brakeActive = data.getBoolean(BRAKE_ACTIVE_TAG);
        if (!brakeActive) {
            if (!BattleCannonMuzzleBrakeParticles.hasRedirectTarget(level, x, y, z)) {
                return;
            }
            data.putBoolean(BRAKE_ACTIVE_TAG, true);
        }

        entity.noPhysics = true;
        entity.setNoGravity(true);

        if (!data.getBoolean(BRAKE_BURST_DONE_TAG)) {
            Vec3 motion = entity.getDeltaMovement();
            BattleCannonMuzzleBrakeParticles.redirectBurst(level, CrustyChunksModParticleTypes.PUFF.get(), x, y, z, motion, 25);
            data.putBoolean(BRAKE_BURST_DONE_TAG, true);
        }

        if (!data.getBoolean(BRAKE_DISCARD_QUEUED_TAG)) {
            data.putBoolean(BRAKE_DISCARD_QUEUED_TAG, true);
            CrustyChunksMod.queueServerWork(2, () -> {
                if (!entity.level().isClientSide()) {
                    entity.discard();
                }
            });
        }

        ci.cancel();
    }

    @Redirect(
            method = "execute",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/LevelAccessor;m_7106_(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"),
            require = 0,
            remap = false
    )
    private static void wariumtactics$redirectMuzzleBrakeDust(LevelAccessor level,
                                                              ParticleOptions particle,
                                                              double x,
                                                              double y,
                                                              double z,
                                                              double velocityX,
                                                              double velocityY,
                                                              double velocityZ) {
        if (!BattleCannonMuzzleBrakeParticles.redirectParticle(level, particle, x, y, z, velocityX, velocityY, velocityZ)) {
            level.addParticle(particle, x, y, z, velocityX, velocityY, velocityZ);
        }
    }
}
