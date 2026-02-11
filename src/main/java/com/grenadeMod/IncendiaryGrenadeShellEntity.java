package com.grenadeMod;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.Level.ExplosionInteraction;
import net.minecraft.world.phys.HitResult;
import com.grenadeMod.procedures.WariumTacticsIncendiaryGrenadeHitProcedure;


public class IncendiaryGrenadeShellEntity extends ThrowableItemProjectile {

    // 50% smaller than a typical 3.0F-style blast
    private static final float EXPLOSION_STRENGTH = 1.5F;

    public IncendiaryGrenadeShellEntity(EntityType<? extends IncendiaryGrenadeShellEntity> type, Level level) {
        super(type, level);
    }

    public IncendiaryGrenadeShellEntity(Level level, LivingEntity shooter) {
        super(ModEntities.INCENDIARY_GRENADE_SHELL_ENTITY.get(), shooter, level);
    }

    public IncendiaryGrenadeShellEntity(Level level, double x, double y, double z) {
        super(ModEntities.INCENDIARY_GRENADE_SHELL_ENTITY.get(), x, y, z, level);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.INCENDIARY_GRENADE_SHELL.get();
    }

    @Override
    protected void onHit(net.minecraft.world.phys.HitResult hitResult) {
        super.onHit(hitResult);

        if (this.level().isClientSide) return;

        // Use Warium-equivalent incendiary explosion, but smaller and immediate
        WariumTacticsIncendiaryGrenadeHitProcedure.execute(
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
