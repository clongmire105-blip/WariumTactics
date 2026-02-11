package com.grenadeMod.compat.tvmissile;

import com.grenadeMod.ModEntities;
import com.grenadeMod.compat.ModNetworking;
import com.grenadeMod.compat.camera.SetCameraViewS2CPacket;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.network.NetworkHooks;

import java.util.UUID;

public class TvMissileEntity extends ThrowableItemProjectile {
    private static final String TAG_OWNER = "Owner";
    private static final String TAG_FOV = "Fov";
    private static final String TAG_AGE = "AgeTicks";

    private UUID owner;
    private float fov = 70f;
    private int ageTicks = 0;

    // Tunables (BF-ish feel)
    private static final int MAX_LIFETIME_TICKS = 200; // 10s
    private static final float MAX_SPEED = 2.5f;       // blocks/tick
    private static final float ACCEL = 0.08f;          // blocks/tick^2
    private static final float STEER_LERP = 0.18f;     // higher = snappier
    private static final float TURN_PITCH_CLAMP = 80f;

    public TvMissileEntity(EntityType<? extends TvMissileEntity> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    public TvMissileEntity(Level level, LivingEntity owner) {
        super(ModEntities.TV_MISSILE_ENTITY.get(), owner, level);
        this.setNoGravity(true);
        this.owner = owner.getUUID();
    }

    @Override
    protected Item getDefaultItem() {
        return Items.STICK; // placeholder visual
    }

    public UUID getOwnerUuid() {
        return owner;
    }

    public void setOwner(ServerPlayer player) {
        this.owner = player.getUUID();
    }

    public float getMissileFov() {
        return fov;
    }

    public void setMissileFov(float f) {
        fov = Math.max(30f, Math.min(90f, f));
    }

    public void applyLook(float yaw, float pitch) {
        pitch = Math.max(-TURN_PITCH_CLAMP, Math.min(TURN_PITCH_CLAMP, pitch));
        // Don't force yRotO/xRotO here; allow vanilla render interpolation between ticks.
        setYRot(yaw);
        setXRot(pitch);
    }

    @Override
    public void tick() {
        super.tick();
        ageTicks++;

        if (!level().isClientSide) {
            // Forward propulsion with steering toward look vector
            var dir = this.getLookAngle().normalize();
            var vel = this.getDeltaMovement();
            double speed = vel.length();

            double targetSpeed = Math.min(MAX_SPEED, speed + ACCEL);
            var desired = dir.scale(targetSpeed);

            // Blend current velocity toward desired direction (steering feel)
            var blended = vel.scale(1.0 - STEER_LERP).add(desired.scale(STEER_LERP));
            setDeltaMovement(blended);

            // Simple smoke trail
            if (level() instanceof ServerLevel sl && (ageTicks % 2 == 0)) {
                sl.sendParticles(ParticleTypes.SMOKE, getX(), getY(), getZ(), 1, 0.02, 0.02, 0.02, 0.0);
            }

            // Collision check
            HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() != HitResult.Type.MISS) {
                onHit(hit);
            }

            if (ageTicks > MAX_LIFETIME_TICKS) {
                detonate();
            }
        }
    }

    @Override
    protected void onHit(HitResult hitResult) {
        super.onHit(hitResult);
        if (!level().isClientSide) {
            detonate();
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult hitResult) {
        super.onHitEntity(hitResult);
        Entity e = hitResult.getEntity();
        if (!level().isClientSide) {
            e.hurt(damageSources().explosion(this, this.getOwner()), 12.0f);
            detonate();
        }
    }

    public void detonate() {
        if (level().isClientSide) return;
        // Explosion parameters: tune as desired
        level().explode(this, getX(), getY(), getZ(), 3.5f, Level.ExplosionInteraction.TNT);
        discard();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (owner != null) tag.putUUID(TAG_OWNER, owner);
        tag.putFloat(TAG_FOV, fov);
        tag.putInt(TAG_AGE, ageTicks);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID(TAG_OWNER)) owner = tag.getUUID(TAG_OWNER);
        if (tag.contains(TAG_FOV)) fov = tag.getFloat(TAG_FOV);
        if (tag.contains(TAG_AGE)) ageTicks = tag.getInt(TAG_AGE);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
