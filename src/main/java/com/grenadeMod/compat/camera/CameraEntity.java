package com.grenadeMod.compat.camera;

import com.grenadeMod.compat.ValkyrienSkiesHelper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.network.NetworkHooks;

import java.util.UUID;

public class CameraEntity extends Entity {
    private static final String TAG_OWNER = "Owner";
    private static final String TAG_FOV = "CamFov";

    private UUID owner;
    private float camFov = 70.0f;

    // If true, the client's view is locked to (lockedYaw, lockedPitch) and does not follow mouse.
    private static final EntityDataAccessor<Boolean> DATA_LOCKED = SynchedEntityData.defineId(CameraEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> DATA_LOCKED_YAW = SynchedEntityData.defineId(CameraEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_LOCKED_PITCH = SynchedEntityData.defineId(CameraEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Long> DATA_ANCHOR_POS = SynchedEntityData.defineId(CameraEntity.class, EntityDataSerializers.LONG);

    public CameraEntity(EntityType<? extends CameraEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(DATA_LOCKED, false);
        this.entityData.define(DATA_LOCKED_YAW, 0.0f);
        this.entityData.define(DATA_LOCKED_PITCH, 0.0f);
        this.entityData.define(DATA_ANCHOR_POS, Long.MIN_VALUE);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();

        // If this camera is anchored to a block, continuously follow it (including on VS ships).
        BlockPos anchor = getAnchorPos();
        if (anchor != null) {
            Vec3 shipyardCenter = Vec3.atCenterOf(anchor);
            Vec3 worldCenter = shipyardCenter;
            if (ModList.get().isLoaded("valkyrienskies")) {
                worldCenter = ValkyrienSkiesHelper.toWorldCoordinates(this.level(), shipyardCenter);
            }

            // Move without triggering physics
            this.setPos(worldCenter.x, worldCenter.y, worldCenter.z);

            // If we're in locked mode, keep the *base* yaw/pitch aligned to the block's facing,
            // but allow the client to apply aim offsets via CameraLookC2SPacket.
            if (!this.level().isClientSide && this.isLocked()) {
                // Default to horizontal forward from the block's facing if it exists.
                var st = this.level().getBlockState(anchor);
                Direction facing = Direction.NORTH;
                if (st.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING)) {
                    facing = st.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING);
                }

                Vec3 localFwd = new Vec3(facing.getStepX(), 0.0, facing.getStepZ());
                Vec3 shipyardAhead = shipyardCenter.add(localFwd);
                Vec3 worldAhead = shipyardAhead;
                if (ModList.get().isLoaded("valkyrienskies")) {
                    worldAhead = ValkyrienSkiesHelper.toWorldCoordinates(this.level(), shipyardAhead);
                }
                Vec3 w = worldAhead.subtract(worldCenter);

                double dx = w.x;
                double dz = w.z;
                if (dx * dx + dz * dz < 1.0e-6) {
                    dx = facing.getStepX();
                    dz = facing.getStepZ();
                }

                float baseYaw = (float) (Math.toDegrees(Math.atan2(-dx, dz)));
                float basePitch = 0.0f;

                // Update base locked angles only (do not overwrite current render yaw/pitch here).
                this.entityData.set(DATA_LOCKED_YAW, baseYaw);
                this.entityData.set(DATA_LOCKED_PITCH, basePitch);
            }
        }
    }
public void setOwner(ServerPlayer player) {
        this.owner = player.getUUID();
    }

    public UUID getOwner() {
        return owner;
    }

    public float getCamFov() {
        return camFov;
    }

    public void setCamFov(float fov) {
        this.camFov = Math.max(30.0f, Math.min(90.0f, fov));
    }

    public void applyLook(float yaw, float pitch) {
        // Clamp pitch for a CCTV feel
        pitch = Math.max(-60.0f, Math.min(60.0f, pitch));

        // IMPORTANT:
        // Do NOT overwrite yRotO/xRotO here.
        // Minecraft uses (yRotO,xRotO) -> (getYRot(),getXRot()) interpolation during rendering.
        // Forcing the "old" rotation to match the "new" rotation every tick removes interpolation
        // and makes rotation updates appear jittery/stepped at 20 TPS.
        this.setYRot(yaw);
        this.setXRot(pitch);
    }

    public boolean isLocked() {
        return this.entityData.get(DATA_LOCKED);
    }

    public float getLockedYaw() {
        return this.entityData.get(DATA_LOCKED_YAW);
    }

    public float getLockedPitch() {
        return this.entityData.get(DATA_LOCKED_PITCH);
    }

    
    public void setAnchorPos(BlockPos pos) {
        this.entityData.set(DATA_ANCHOR_POS, pos == null ? Long.MIN_VALUE : pos.asLong());
    }

    public BlockPos getAnchorPos() {
        long l = this.entityData.get(DATA_ANCHOR_POS);
        return l == Long.MIN_VALUE ? null : BlockPos.of(l);
    }

public void setLocked(boolean locked, float yaw, float pitch) {
        this.entityData.set(DATA_LOCKED, locked);
        this.entityData.set(DATA_LOCKED_YAW, yaw);
        this.entityData.set(DATA_LOCKED_PITCH, pitch);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID(TAG_OWNER)) owner = tag.getUUID(TAG_OWNER);
        if (tag.contains(TAG_FOV)) camFov = tag.getFloat(TAG_FOV);

        if (tag.contains("Locked")) this.entityData.set(DATA_LOCKED, tag.getBoolean("Locked"));
        if (tag.contains("LockedYaw")) this.entityData.set(DATA_LOCKED_YAW, tag.getFloat("LockedYaw"));
        if (tag.contains("LockedPitch")) this.entityData.set(DATA_LOCKED_PITCH, tag.getFloat("LockedPitch"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (owner != null) tag.putUUID(TAG_OWNER, owner);
        tag.putFloat(TAG_FOV, camFov);

        tag.putBoolean("Locked", this.isLocked());
        tag.putFloat("LockedYaw", this.getLockedYaw());
        tag.putFloat("LockedPitch", this.getLockedPitch());
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
