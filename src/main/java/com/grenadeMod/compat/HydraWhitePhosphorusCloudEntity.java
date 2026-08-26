package com.grenadeMod.compat;

import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import javax.annotation.Nullable;
import java.util.UUID;

public class HydraWhitePhosphorusCloudEntity extends Entity {
    public static final int MAX_LIFETIME_TICKS = 200;
    private static final String LIFE_TAG = "Life";
    private static final String OWNER_UUID_TAG = "OwnerUUID";
    private static final String EFFECT_RADIUS_TAG = "EffectRadius";
    private static final String SMALL_VISUALS_TAG = "SmallVisuals";
    private static final String PARTICLE_COUNT_TAG = "ParticleCount";
    private static final String SMOKE_XZ_SPREAD_TAG = "SmokeXZSpread";
    private static final String SMOKE_Y_SPREAD_TAG = "SmokeYSpread";
    private static final String SMOKE_SPEED_TAG = "SmokeSpeed";

    private static final int CLOUD_FIRE_SECONDS = 4;
    private static final int CLOUD_WP_BURN_TICKS = 80;

    private static final double ROCKET_EFFECT_RADIUS = 7.0D;
    private static final double PHOSPHORUS_EFFECT_RADIUS = 3.0D;

    private static final int ROCKET_SMOKE_COUNT = 42;
    private static final double ROCKET_SMOKE_XZ_SPREAD = 1.35D;
    private static final double ROCKET_SMOKE_Y_SPREAD = 0.35D;
    private static final double ROCKET_SMOKE_SPEED = 0.008D;

    private static final int PHOSPHORUS_SMOKE_COUNT = 24;
    private static final double PHOSPHORUS_SMOKE_XZ_SPREAD = 0.85D;
    private static final double PHOSPHORUS_SMOKE_Y_SPREAD = 0.20D;
    private static final double PHOSPHORUS_SMOKE_SPEED = 0.006D;

    private int life;
    @Nullable
    private UUID ownerUuid;
    private double effectRadius = ROCKET_EFFECT_RADIUS;
    private boolean smallVisuals;
    private int particleCount = ROCKET_SMOKE_COUNT;
    private double smokeXzSpread = ROCKET_SMOKE_XZ_SPREAD;
    private double smokeYSpread = ROCKET_SMOKE_Y_SPREAD;
    private double smokeSpeed = ROCKET_SMOKE_SPEED;

    public HydraWhitePhosphorusCloudEntity(EntityType<? extends HydraWhitePhosphorusCloudEntity> entityType, Level level) {
        super(entityType, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setInvisible(true);
    }

    public static HydraWhitePhosphorusCloudEntity spawnFromRocket(ServerLevel level, Vec3 pos, @Nullable Entity owner) {
        return spawn(level, pos, owner, ROCKET_EFFECT_RADIUS, false, ROCKET_SMOKE_COUNT,
                ROCKET_SMOKE_XZ_SPREAD, ROCKET_SMOKE_Y_SPREAD, ROCKET_SMOKE_SPEED);
    }

    public static HydraWhitePhosphorusCloudEntity spawnFromPhosphorus(ServerLevel level, Vec3 pos, @Nullable Entity owner) {
        return spawn(level, pos, owner, PHOSPHORUS_EFFECT_RADIUS, true, PHOSPHORUS_SMOKE_COUNT,
                PHOSPHORUS_SMOKE_XZ_SPREAD, PHOSPHORUS_SMOKE_Y_SPREAD, PHOSPHORUS_SMOKE_SPEED);
    }

    private static HydraWhitePhosphorusCloudEntity spawn(ServerLevel level, Vec3 pos, @Nullable Entity owner,
                                                          double effectRadius, boolean smallVisuals, int particleCount,
                                                          double smokeXzSpread, double smokeYSpread, double smokeSpeed) {
        HydraWhitePhosphorusCloudEntity cloud = new HydraWhitePhosphorusCloudEntity(HydraRocketContent.HYDRA_WP_CLOUD.get(), level);
        cloud.setPos(pos.x, pos.y, pos.z);
        cloud.setDeltaMovement(Vec3.ZERO);
        cloud.effectRadius = effectRadius;
        cloud.smallVisuals = smallVisuals;
        cloud.particleCount = particleCount;
        cloud.smokeXzSpread = smokeXzSpread;
        cloud.smokeYSpread = smokeYSpread;
        cloud.smokeSpeed = smokeSpeed;
        if (owner != null) {
            cloud.ownerUuid = owner.getUUID();
        }
        level.addFreshEntity(cloud);
        cloud.spawnInitialSmoke(level);
        return cloud;
    }

    private void spawnInitialSmoke(ServerLevel level) {
        SimpleParticleType particleType = this.smallVisuals
                ? HydraRocketContent.HYDRA_WP_SMOKE_SCREEN_SMALL.get()
                : HydraRocketContent.HYDRA_WP_SMOKE_SCREEN.get();
        level.sendParticles(
                particleType,
                this.getX(),
                this.getY() + 0.12D,
                this.getZ(),
                this.particleCount,
                this.smokeXzSpread,
                this.smokeYSpread,
                this.smokeXzSpread,
                this.smokeSpeed
        );
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.life = tag.getInt(LIFE_TAG);
        if (tag.hasUUID(OWNER_UUID_TAG)) {
            this.ownerUuid = tag.getUUID(OWNER_UUID_TAG);
        }
        if (tag.contains(EFFECT_RADIUS_TAG)) {
            this.effectRadius = tag.getDouble(EFFECT_RADIUS_TAG);
        }
        this.smallVisuals = tag.getBoolean(SMALL_VISUALS_TAG);
        if (tag.contains(PARTICLE_COUNT_TAG)) {
            this.particleCount = tag.getInt(PARTICLE_COUNT_TAG);
        }
        if (tag.contains(SMOKE_XZ_SPREAD_TAG)) {
            this.smokeXzSpread = tag.getDouble(SMOKE_XZ_SPREAD_TAG);
        }
        if (tag.contains(SMOKE_Y_SPREAD_TAG)) {
            this.smokeYSpread = tag.getDouble(SMOKE_Y_SPREAD_TAG);
        }
        if (tag.contains(SMOKE_SPEED_TAG)) {
            this.smokeSpeed = tag.getDouble(SMOKE_SPEED_TAG);
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt(LIFE_TAG, this.life);
        if (this.ownerUuid != null) {
            tag.putUUID(OWNER_UUID_TAG, this.ownerUuid);
        }
        tag.putDouble(EFFECT_RADIUS_TAG, this.effectRadius);
        tag.putBoolean(SMALL_VISUALS_TAG, this.smallVisuals);
        tag.putInt(PARTICLE_COUNT_TAG, this.particleCount);
        tag.putDouble(SMOKE_XZ_SPREAD_TAG, this.smokeXzSpread);
        tag.putDouble(SMOKE_Y_SPREAD_TAG, this.smokeYSpread);
        tag.putDouble(SMOKE_SPEED_TAG, this.smokeSpeed);
    }

    @Override
    public void tick() {
        super.tick();
        this.noPhysics = true;
        this.setNoGravity(true);
        this.setInvisible(true);
        this.setDeltaMovement(Vec3.ZERO);

        if (this.level().isClientSide) {
            return;
        }

        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        // Burn effects last well beyond this cadence; refreshing every five ticks
        // avoids a living-entity AABB scan for every active cloud on every tick.
        if (this.life % 5 == 0) {
            applyCloudBurn(serverLevel);
        }

        this.life++;
        if (this.life >= MAX_LIFETIME_TICKS) {
            this.discard();
        }
    }

    private void applyCloudBurn(ServerLevel level) {
        AABB area = this.getBoundingBox().inflate(this.effectRadius);
        double radiusSqr = this.effectRadius * this.effectRadius;
        for (LivingEntity living : level.getEntitiesOfClass(LivingEntity.class, area)) {
            if (living.isRemoved() || !living.isAlive()) {
                continue;
            }
            if (this.ownerUuid != null && this.ownerUuid.equals(living.getUUID())) {
                continue;
            }
            if (living.distanceToSqr(this.position()) > radiusSqr) {
                continue;
            }
            HydraWhitePhosphorusPayload.markWhitePhosphorusBurn(living, CLOUD_WP_BURN_TICKS);
            living.setSecondsOnFire(CLOUD_FIRE_SECONDS);
        }
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }
}
