package com.grenadeMod.compat.illumination;

import com.grenadeMod.ModEntities;
import com.grenadeMod.ModItems;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

public class IlluminationFlareProjectileEntity extends AbstractIlluminationProjectileEntity {
    public IlluminationFlareProjectileEntity(EntityType<? extends IlluminationFlareProjectileEntity> type, Level level) {
        super(type, level);
        this.setInvisible(true);
    }

    public IlluminationFlareProjectileEntity(Level level, LivingEntity owner) {
        super(ModEntities.ILLUMINATION_FLARE_PROJECTILE.get(), owner, level);
        this.setInvisible(true);
    }

    public IlluminationFlareProjectileEntity(Level level, double x, double y, double z) {
        super(ModEntities.ILLUMINATION_FLARE_PROJECTILE.get(), x, y, z, level);
        this.setInvisible(true);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.ILLUMINATION_FLARE_CHARGE.get();
    }

    @Override protected int minOpenTicks() { return 25; }
    @Override protected int maxForcedOpenTicks() { return 55; }
    @Override protected int openLifetimeTicks() { return 420; }
    @Override protected int lightRadius() { return 30; }
    @Override protected int lightSampleStep() { return 8; }
    @Override protected double descentSpeed() { return 0.025D; }
    @Override protected float gravityBeforeOpen() { return 0.035F; }

    @Override
    protected boolean useNativeFlareVisualBeforeOpening() {
        return true;
    }
}
