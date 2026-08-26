package com.grenadeMod.compat.illumination;

import com.grenadeMod.ModEntities;
import com.grenadeMod.ModItems;
import net.mcreator.crustychunks.init.CrustyChunksModParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

public class IlluminationMortarShellEntity extends AbstractIlluminationProjectileEntity {
    public IlluminationMortarShellEntity(EntityType<? extends IlluminationMortarShellEntity> type, Level level) {
        super(type, level);
    }

    public IlluminationMortarShellEntity(Level level, LivingEntity owner) {
        super(ModEntities.ILLUMINATION_MORTAR_SHELL_PROJECTILE.get(), owner, level);
    }

    public IlluminationMortarShellEntity(Level level, double x, double y, double z) {
        super(ModEntities.ILLUMINATION_MORTAR_SHELL_PROJECTILE.get(), x, y, z, level);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.ILLUMINATION_MORTAR_SHELL.get();
    }

    @Override protected int minOpenTicks() { return 45; }
    @Override protected int maxForcedOpenTicks() { return 90; }
    @Override protected int openLifetimeTicks() { return 650; }
    @Override protected int lightRadius() { return 30; }
    @Override protected int lightSampleStep() { return 8; }
    @Override protected double descentSpeed() { return 0.020D; }
    @Override protected float gravityBeforeOpen() { return 0.05F; }

    @Override
    protected void spawnFlightTrail(ServerLevel level) {
        level.sendParticles(CrustyChunksModParticleTypes.BULLET_TRAIL.get(),
                this.getX(), this.getY(), this.getZ(), 2,
                0.02D, 0.02D, 0.02D, 0.0D);
    }
}
