package com.grenadeMod.compat.illumination;

import net.mcreator.crustychunks.init.CrustyChunksModSounds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity.RemovalReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Flight stage for star mortar and artillery shells.
 *
 * Once a shell opens it is replaced by one native Warium flare. The native flare
 * owns its smoke, glare, particles, and lifetime; the illumination manager only
 * follows that flare to place the temporary light samples. Keeping one entity is
 * important because a visual companion flare causes two flare procedures to run
 * against the same location and produces the visible flicker reported in-game.
 */
public abstract class AbstractIlluminationProjectileEntity extends ThrowableItemProjectile {
    private static final EntityDataAccessor<Boolean> DATA_OPENED =
            SynchedEntityData.defineId(AbstractIlluminationProjectileEntity.class, EntityDataSerializers.BOOLEAN);

    private int ageTicks;

    protected AbstractIlluminationProjectileEntity(EntityType<? extends AbstractIlluminationProjectileEntity> type, Level level) {
        super(type, level);
    }

    protected AbstractIlluminationProjectileEntity(EntityType<? extends AbstractIlluminationProjectileEntity> type, LivingEntity owner, Level level) {
        super(type, owner, level);
    }

    protected AbstractIlluminationProjectileEntity(EntityType<? extends AbstractIlluminationProjectileEntity> type, double x, double y, double z, Level level) {
        super(type, x, y, z, level);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_OPENED, false);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.isRemoved()) {
            return;
        }

        if (isOpened()) {
            return;
        }

        ageTicks++;
        if (!this.level().isClientSide && this.level() instanceof ServerLevel serverLevel) {
            spawnFlightTrail(serverLevel);
        }

        if (ageTicks >= minOpenTicks() && (ageTicks >= maxForcedOpenTicks() || this.getDeltaMovement().y <= 0.0D)) {
            openPayload();
        }
    }

    @Override
    protected void onHit(HitResult result) {
        if (!isOpened()) {
            openPayload();
        }
    }

    public boolean isOpened() {
        return this.entityData.get(DATA_OPENED);
    }

    /** Compatibility for optional client light integrations. */
    public boolean isActiveIllumination() {
        return isOpened() && !this.isRemoved();
    }

    /** Compatibility accessors for optional dynamic-light integrations. */
    public int clientLightRadius() {
        return lightRadius();
    }

    public int clientLightStep() {
        return lightSampleStep();
    }

    protected void openPayload() {
        if (isOpened()) {
            return;
        }

        this.entityData.set(DATA_OPENED, true);
        this.setInvisible(true);
        this.noPhysics = true;
        this.setNoGravity(true);

        if (this.level().isClientSide) {
            return;
        }
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            this.discard();
            return;
        }

        IlluminationOrdnanceCompat.spawnIlluminationFlare(
                serverLevel,
                this.getOwner(),
                this.position(),
                Vec3.ZERO,
                lightRadius(),
                lightSampleStep(),
                true
        );
        serverLevel.playSound(null, this.blockPosition(), CrustyChunksModSounds.SPARKS.get(),
                SoundSource.NEUTRAL, openSoundVolume(), 1.0F);
        this.discard();
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!this.level().isClientSide) {
            IlluminationServerLightManager.clearPayload(this.level(), this.getUUID());
        }
        super.remove(reason);
    }

    @Override
    protected float getGravity() {
        return gravityBeforeOpen();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Opened", isOpened());
        tag.putInt("AgeTicks", ageTicks);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        this.ageTicks = tag.getInt("AgeTicks");
        // Convert any legacy opened payload on the next server tick into its one
        // native flare instead of restoring the old companion-entity bridge.
        if (tag.getBoolean("Opened")) {
            this.ageTicks = Math.max(this.ageTicks, maxForcedOpenTicks());
        }
        this.entityData.set(DATA_OPENED, false);
    }

    protected void spawnFlightTrail(ServerLevel level) {
    }

    protected abstract int minOpenTicks();

    protected abstract int maxForcedOpenTicks();

    /** Native flares now own the actual illumination lifetime. */
    protected abstract int openLifetimeTicks();

    protected abstract int lightRadius();

    protected abstract int lightSampleStep();

    protected abstract double descentSpeed();

    protected float openSoundVolume() {
        return 1.5F;
    }

    /** Retained for old saved custom flare entities; new launches skip them. */
    protected boolean useNativeFlareVisualBeforeOpening() {
        return false;
    }

    protected abstract float gravityBeforeOpen();
}
