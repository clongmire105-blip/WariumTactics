package com.grenadeMod;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

public class FlashbangShellEntity extends FlashbangEntity {
    public FlashbangShellEntity(EntityType<? extends FlashbangShellEntity> entityType, Level level) {
        super(entityType, level);
    }

    public FlashbangShellEntity(Level level, LivingEntity shooter) {
        super(ModEntities.FLASHBANG_SHELL_ENTITY.get(), shooter, level);
    }

    public FlashbangShellEntity(Level level, double x, double y, double z) {
        super(ModEntities.FLASHBANG_SHELL_ENTITY.get(), x, y, z, level);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.FLASHBANG_SHELL.get();
    }

    @Override
    protected void onHit(HitResult hitResult) {
        // Explode on impact like impact_grenade_projectile
        if (!this.level().isClientSide) {
            detonate(15.0, 187);
        }
    }

    @Override
    protected float getGravity() {
        return 0.05F;
    }

    protected float getDrag() {
        return 0.99F;
    }
}
