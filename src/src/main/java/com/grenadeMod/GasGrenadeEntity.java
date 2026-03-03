package com.grenadeMod;

import com.grenadeMod.procedures.WariumTacticsGasGrenadeHitProcedure;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

public class GasGrenadeEntity extends ThrowableItemProjectile {

    public GasGrenadeEntity(EntityType<? extends GasGrenadeEntity> entityType, Level level) {
        super(entityType, level);
    }

    public GasGrenadeEntity(Level level, LivingEntity shooter) {
        super(ModEntities.GAS_GRENADE_ENTITY.get(), shooter, level);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.GAS_GRENADE.get();
    }

    @Override
    protected void onHit(HitResult hitResult) {
        super.onHit(hitResult);

        if (this.level().isClientSide) return;

        // Behave like Warium smoke grenade: impact triggers a delayed "cloud emitter" routine.
        // But the emitters are Warium's poison gas system (ToxicCloudDetectorEntity), matching gas bomb/artillery.
        WariumTacticsGasGrenadeHitProcedure.execute(
                this.level(),
                this.getX(), this.getY(), this.getZ(),
                this
        );

        this.discard();
    }

    @Override
    protected float getGravity() {
        return 0.05F;
    }
}
