package com.grenadeMod.procedures;

import net.mcreator.crustychunks.CrustyChunksMod;
import net.mcreator.crustychunks.entity.ToxicCloudDetectorEntity;
import net.mcreator.crustychunks.init.CrustyChunksModEntities;
import net.mcreator.crustychunks.init.CrustyChunksModParticleTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.registries.ForgeRegistries;

public class WariumTacticsGasGrenadeHitProcedure {

    private static final int EMITTER_COUNT = 10;
    private static final float EMITTER_SPEED = 2.5F;

    public static void execute(LevelAccessor world, double x, double y, double z, Entity entity) {
        if (entity == null) return;

        // Immediate puff (server-side particles)
        if (world instanceof ServerLevel server) {
            server.sendParticles(
                    CrustyChunksModParticleTypes.GAS_CLOUD.get(),
                    x, y + 1.0D, z,
                    25,
                    0.5D, 0.5D, 0.5D,
                    0.02D
            );
        }

        // Delay like Warium smoke grenade
        CrustyChunksMod.queueServerWork(20, () -> {
            if (!(world instanceof ServerLevel serverLevel)) return;

            // Use one RNG for this detonation
            RandomSource rng = RandomSource.create();

            for (int i = 0; i < EMITTER_COUNT; i++) {
                Projectile emitter = new ToxicCloudDetectorEntity(
                        CrustyChunksModEntities.TOXIC_CLOUD_DETECTOR.get(),
                        serverLevel
                );

                // Spawn position: motion-scaled offsets similar to Warium's smoke logic
                double r = Mth.nextDouble(rng, 1.5D, 2.5D);
                double px = x + entity.getDeltaMovement().x * r;
                double py = y + entity.getDeltaMovement().y * r + 2.0D;
                double pz = z - entity.getDeltaMovement().z * r;

                emitter.setPos(px, py, pz);

                // Spread: outward drift with a consistent upward bias (more smoke-like)
                double vx = Mth.nextDouble(rng, -1.0D, 1.0D);
                double vy = Mth.nextDouble(rng, 0.25D, 1.0D); // upward bias
                double vz = Mth.nextDouble(rng, -1.0D, 1.0D);

                emitter.shoot(vx, vy, vz, EMITTER_SPEED, 0.0F);
                serverLevel.addFreshEntity(emitter);
            }

            // Same detonation sound hook
            playSound(world, x, y, z, "crusty_chunks:smallexplosion", 3.0F, 1.6F);
        });
    }

    private static void playSound(LevelAccessor world, double x, double y, double z, String soundId, float volume, float pitch) {
        if (!(world instanceof Level level)) return;

        ResourceLocation rl = ResourceLocation.tryParse(soundId);
        if (rl == null) return;

        SoundEvent se = ForgeRegistries.SOUND_EVENTS.getValue(rl);
        if (se == null) return;

        BlockPos pos = BlockPos.containing(x, y, z);

        if (!level.isClientSide()) {
            level.playSound(null, pos, se, SoundSource.BLOCKS, volume, pitch);
        } else {
            level.playLocalSound(x, y, z, se, SoundSource.BLOCKS, volume, pitch, false);
        }
    }
}
