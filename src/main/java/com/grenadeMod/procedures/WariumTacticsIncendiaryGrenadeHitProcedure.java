package com.grenadeMod.procedures;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Copy of Warium's IncendiaryGrenadeHitProcedure, but:
 * - NO queueServerWork(20, ...) delay (detonates immediately)
 * - Calls our smaller gasoline explosion procedure
 */
public class WariumTacticsIncendiaryGrenadeHitProcedure {

    public static void execute(LevelAccessor world, double x, double y, double z, Entity entity) {
        if (entity == null) return;

        // Base Warium calls GasolineExplosionProcedure.execute(...) THREE times with randomized offsets based on motion.
        // We do the same, but call our smaller version.
        // Warium uses random range [1.5, 2.5] and applies: x += motion.x * rand; y += motion.y * rand; z -= motion.z * rand;
        for (int i = 0; i < 3; i++) {
            double r = Mth.nextDouble(RandomSource.create(), 1.5D, 2.5D);

            double ex = x + entity.getDeltaMovement().x * r;
            double ey = y + entity.getDeltaMovement().y * r;
            double ez = z - entity.getDeltaMovement().z * r;

            WariumTacticsGasolineExplosionProcedure.execute(world, ex, ey, ez);
        }

        // Base Warium plays these two sounds at the impact location:
        playSound(world, x, y, z, "crusty_chunks:smallexplosion", 10.0F, 1.0F);
        playSound(world, x, y, z, "crusty_chunks:explosionsmallfar", 40.0F, 1.0F);
    }

    private static void playSound(LevelAccessor world, double x, double y, double z, String soundId, float volume, float pitch) {
        if (!(world instanceof Level level)) return;

        ResourceLocation rl = ResourceLocation.tryParse(soundId);
        if (rl == null) return;

        SoundEvent se = ForgeRegistries.SOUND_EVENTS.getValue(rl);
        if (se == null) return;

        BlockPos pos = BlockPos.containing(x, y, z);

        // This matches the server/client branch Warium uses
        if (!level.isClientSide()) {
            level.playSound(null, pos, se, SoundSource.NEUTRAL, volume, pitch);
        } else {
            level.playLocalSound(x, y, z, se, SoundSource.NEUTRAL, volume, pitch, false);
        }
    }
}
