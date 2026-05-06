package com.grenadeMod.compat.rscamera;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

import java.util.UUID;

/**
 * Remote camera entity used as the client's camera entity while viewing an RS Camera.
 *
 * NOTES:
 * - This entity is non-physical.
 * - We hard-snap on network interpolation (lerpTo) to avoid camera jitter.
 * - The server can keep this entity anchored to an RS Camera block position (optionally on a VS ship).
 */
public class RsRemoteCameraEntity extends Entity {

    private BlockPos anchorPos = null;
    private UUID owner = null;

    public RsRemoteCameraEntity(EntityType<? extends RsRemoteCameraEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    // -----------------
    // Anchor / owner
    // -----------------

    public void setAnchor(BlockPos pos) {
        this.anchorPos = (pos == null) ? null : pos.immutable();
    }

    public BlockPos getAnchor() {
        return this.anchorPos;
    }

    public void setOwner(UUID owner) {
        this.owner = owner;
    }

    public UUID getOwner() {
        return this.owner;
    }

    /**
     * Apply view angles (yaw/pitch) to this camera entity and also update previous angles
     * so the renderer doesn't "snap back" via interpolation.
     */
    public void applyViewAngles(float yawDeg, float pitchDeg) {
        this.setYRot(yawDeg);
        this.setXRot(pitchDeg);
        this.yRotO = yawDeg;
        this.xRotO = pitchDeg;
    }

    @Override
    protected void defineSynchedData() {
        // no synced data required
    }

        @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag == null) return;
        if (tag.contains("AnchorPos")) {
            this.anchorPos = BlockPos.of(tag.getLong("AnchorPos"));
        }
        if (tag.hasUUID("Owner")) {
            this.owner = tag.getUUID("Owner");
        }
    }
    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (tag == null) return;
        if (this.anchorPos != null) {
            tag.putLong("AnchorPos", this.anchorPos.asLong());
        }
        if (this.owner != null) {
            tag.putUUID("Owner", this.owner);
        }
    }
@Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        // Always allow rendering, even if far (we force-spawn to the viewer).
        return true;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    /**
     * Called client-side to interpolate movement/rotation from network updates.
     * We hard-snap POSITION to avoid delayed updates when out of tracking range,
     * but we intentionally ignore rotation coming from the server.
     *
     * Reason: the client is authoritative for view angles (mouse look). If we
     * apply server yaw/pitch here, any network delay will cause snap-back/jitter.
     */
    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
        // Always snap the camera POSITION.
        this.setPos(x, y, z);
        this.setOldPosAndRot();
    }
}
