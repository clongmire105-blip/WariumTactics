package com.grenadeMod;

import com.grenadeMod.compat.ModNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

public class FlashbangEntity extends ThrowableItemProjectile {
    private int fuse = -1;
    private boolean hasBounced = false;

    public FlashbangEntity(EntityType<? extends FlashbangEntity> entityType, Level level) {
        super(entityType, level);
    }

    protected FlashbangEntity(EntityType<? extends FlashbangEntity> type, LivingEntity shooter, Level level) {
        super(type, shooter, level);
    }

    protected FlashbangEntity(EntityType<? extends FlashbangEntity> type, double x, double y, double z, Level level) {
        super(type, x, y, z, level);
    }

    public FlashbangEntity(Level level, LivingEntity shooter) {
        this(ModEntities.FLASHBANG_ENTITY.get(), shooter, level);
    }

    public FlashbangEntity(Level level, double x, double y, double z) {
        this(ModEntities.FLASHBANG_ENTITY.get(), x, y, z, level);
    }

    @Override
    protected Item getDefaultItem() {
        return ModItems.FLASHBANG.get();
    }

    @Override
    protected void onHit(HitResult hitResult) {
        super.onHit(hitResult);
        if (!this.level().isClientSide) {
            if (fuse == -1) {
                fuse = 30; // 1.5 seconds (30 ticks)
            }
            if (hitResult.getType() == HitResult.Type.BLOCK) {
                if (!hasBounced) {
                    hasBounced = true;
                    Vec3 delta = this.getDeltaMovement();
                    // Simple bounce: reverse the direction that hit the block
                    BlockHitResult blockHit = (BlockHitResult) hitResult;
                    switch (blockHit.getDirection().getAxis()) {
                        case X -> this.setDeltaMovement(delta.x * -0.5, delta.y * 0.5, delta.z * 0.5);
                        case Y -> this.setDeltaMovement(delta.x * 0.5, delta.y * -0.5, delta.z * 0.5);
                        case Z -> this.setDeltaMovement(delta.x * 0.5, delta.y * 0.5, delta.z * -0.5);
                    }
                } else {
                    // Stop the entity after it has already bounced once
                    this.setDeltaMovement(Vec3.ZERO);
                }
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide) {
            if (fuse > 0) {
                fuse--;
                if (fuse == 0) {
                    detonate();
                }
            }
        }
    }

    protected void detonate() {
        this.detonate(10, 150);
    }

    protected void detonate(double radius, int baseDuration) {
        this.level().playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 1.0F, 1.0F);
        if (this.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.FLASH, this.getX(), this.getY(), this.getZ(), 10, 0.2, 0.2, 0.2, 0.0);
            serverLevel.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY(), this.getZ(), 1, 0, 0, 0, 0);

            List<ServerPlayer> players = serverLevel.getPlayers(p -> p.distanceToSqr(this) <= radius * radius);
            for (ServerPlayer player : players) {
                double distance = player.distanceTo(this);
                if (distance <= radius) {
                    if (hasLineOfSight(player)) {
                        float strength = (float) (1.0 - (distance / radius));
                        int duration = (int) (baseDuration * strength);
                        if (duration > 0) {
                            ModNetworking.INSTANCE.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> player), new ModNetworking.FlashbangEffectPacket(duration, strength));
                        }
                    }
                }
            }
        }
        this.discard();
    }

    private boolean hasLineOfSight(ServerPlayer player) {
        Vec3 start = new Vec3(this.getX(), this.getY(), this.getZ());
        Vec3 end = new Vec3(player.getX(), player.getEyeY(), player.getZ());
        return this.level().clip(new ClipContext(start, end, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }
}
