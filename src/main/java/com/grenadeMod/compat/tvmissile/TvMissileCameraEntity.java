package com.grenadeMod.compat.tvmissile;

import com.grenadeMod.ModEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkHooks;

public class TvMissileCameraEntity extends Entity {
    // Forward camera distance from the missile origin. Raise this if exhaust/rocket model obstructs the view;
    // lower it if the camera starts to feel amplified/jittery during hard turns.
    public static final double NOSE_CAMERA_OFFSET = 2.35D;
    public static final double NOSE_CAMERA_Y_OFFSET = 0.07D;

    private static final EntityDataAccessor<Integer> MISSILE_ID =
            SynchedEntityData.defineId(TvMissileCameraEntity.class, EntityDataSerializers.INT);

    public TvMissileCameraEntity(EntityType<? extends TvMissileCameraEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.noCulling = true;
    }

    public TvMissileCameraEntity(Level level, Entity missile) {
        this(ModEntities.TV_MISSILE_CAMERA.get(), level);
        this.setLinkedMissileId(missile == null ? -1 : missile.getId());
        if (missile != null) {
            this.snapToOrdnance(missile);
        }
    }

    public void setLinkedMissileId(int id) {
        this.entityData.set(MISSILE_ID, id);
    }

    public int getLinkedMissileId() {
        return this.entityData.get(MISSILE_ID);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(MISSILE_ID, -1);
    }

    @Override
    public void tick() {
        super.tick();
        this.noPhysics = true;
        // The active TV client owns its displayed camera pose in
        // TvMissileClientEvents. Mutating the same camera here caused the bomb's
        // raw entity attitude and the smoothed TV boresight to overwrite each
        // other every tick/render frame. Keep this entity server-authoritative;
        // the client event mounts the view at the tracked ordnance nose.
        if (this.level().isClientSide) return;

        Entity missile = this.getLinkedMissile();
        if (missile instanceof TvGuidedOrdnanceEntity && missile.isAlive()) {
            this.snapToOrdnance(missile);
        } else {
            this.discard();
        }
    }

    public Entity getLinkedMissile() {
        int id = this.getLinkedMissileId();
        return id >= 0 ? this.level().getEntity(id) : null;
    }

    @Override
    public boolean broadcastToPlayer(ServerPlayer player) {
        Entity missile = this.getLinkedMissile();
        if (player != null && missile instanceof TvGuidedOrdnanceEntity tvOrdnance
                && tvOrdnance.getControllerUuid().map(player.getUUID()::equals).orElse(false)) {
            return true;
        }
        return super.broadcastToPlayer(player);
    }

    public void snapToOrdnance(Entity missile) {
        if (missile == null) return;

        // Missiles should generally boresight along their velocity vector, but glide bombs
        // fly like an elytra: the nose attitude and the velocity vector can intentionally
        // differ. Use the bomb attitude for TV bomb cameras so the view follows the bomb nose
        // instead of lagging behind the velocity path.
        net.minecraft.world.phys.Vec3 look;
        if (missile instanceof TvOrdinanceBombEntity) {
            look = net.minecraft.world.phys.Vec3.directionFromRotation(missile.getXRot(), missile.getYRot());
        } else {
            look = missile.getDeltaMovement();
            if (look.lengthSqr() < 1.0E-6D) {
                look = missile.getLookAngle();
            }
            if (look.lengthSqr() < 1.0E-6D) {
                look = net.minecraft.world.phys.Vec3.directionFromRotation(missile.getXRot(), missile.getYRot());
            }
        }

        if (look.lengthSqr() < 1.0E-6D) {
            look = new net.minecraft.world.phys.Vec3(0.0D, 0.0D, 1.0D);
        }
        look = look.normalize();
        double noseOffset = NOSE_CAMERA_OFFSET;
        this.setPos(missile.getX() + look.x * noseOffset, missile.getY() + NOSE_CAMERA_Y_OFFSET + look.y * noseOffset, missile.getZ() + look.z * noseOffset);
        this.setYRot(missile.getYRot());
        this.setXRot(missile.getXRot());
        this.yRotO = this.getYRot();
        this.xRotO = this.getXRot();
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        this.setLinkedMissileId(tag.getInt("MissileId"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("MissileId", this.getLinkedMissileId());
    }

    @Override
    public boolean shouldRender(double x, double y, double z) {
        return false;
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
