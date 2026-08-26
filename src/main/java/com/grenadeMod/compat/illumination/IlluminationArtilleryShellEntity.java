package com.grenadeMod.compat.illumination;

import com.grenadeMod.ModEntities;
import com.grenadeMod.ModItems;
import net.mcreator.crustychunks.init.CrustyChunksModParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

public class IlluminationArtilleryShellEntity extends AbstractIlluminationProjectileEntity {
    public IlluminationArtilleryShellEntity(EntityType<? extends IlluminationArtilleryShellEntity> type, Level level) {
        super(type, level);
    }

    public IlluminationArtilleryShellEntity(Level level, LivingEntity owner) {
        super(ModEntities.ILLUMINATION_ARTILLERY_SHELL_PROJECTILE.get(), owner, level);
    }

    public IlluminationArtilleryShellEntity(Level level, double x, double y, double z) {
        super(ModEntities.ILLUMINATION_ARTILLERY_SHELL_PROJECTILE.get(), x, y, z, level);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.ILLUMINATION_ARTILLERY_SHELL.get();
    }

    @Override protected int minOpenTicks() { return 60; }
    @Override protected int maxForcedOpenTicks() { return 120; }
    @Override protected int openLifetimeTicks() { return 750; }
    @Override protected int lightRadius() { return 70; }
    @Override protected int lightSampleStep() { return 12; }
    @Override protected double descentSpeed() { return 0.018D; }
    @Override protected float gravityBeforeOpen() { return 0.05F; }

    @Override
    protected void spawnFlightTrail(ServerLevel level) {
        level.sendParticles(CrustyChunksModParticleTypes.TRACER.get(),
                this.getX(), this.getY(), this.getZ(), 1,
                0.0D, 0.0D, 0.0D, 0.0D);
        level.sendParticles(CrustyChunksModParticleTypes.CAMP_SMOKE.get(),
                this.getX(), this.getY(), this.getZ(), 1,
                0.02D, 0.02D, 0.02D, 0.0D);
    }
}
