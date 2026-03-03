package com.grenadeMod;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import com.grenadeMod.procedures.WariumTacticsGasGrenadeHitProcedure;

public class GasGrenadeShellEntity extends ThrowableItemProjectile {

    public GasGrenadeShellEntity(EntityType<? extends GasGrenadeShellEntity> type, Level level) {
        super(type, level);
    }

    public GasGrenadeShellEntity(Level level, LivingEntity shooter) {
        super(ModEntities.GAS_GRENADE_SHELL_ENTITY.get(), shooter, level);
    }

    public GasGrenadeShellEntity(Level level, double x, double y, double z) {
        super(ModEntities.GAS_GRENADE_SHELL_ENTITY.get(), x, y, z, level);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.GAS_GRENADE_SHELL.get();
    }

    @Override
    protected void onHit(HitResult hitResult) {
        super.onHit(hitResult);

        if (this.level().isClientSide) return;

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
