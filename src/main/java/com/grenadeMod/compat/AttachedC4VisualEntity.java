package com.grenadeMod.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkHooks;

import java.util.UUID;

/** A render-only, server-synced marker for C4 attached to a living target. */
public final class AttachedC4VisualEntity extends Entity {
    private static final EntityDataAccessor<Integer> TARGET_ID =
            SynchedEntityData.defineId(AttachedC4VisualEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SIDE_SLOT =
            SynchedEntityData.defineId(AttachedC4VisualEntity.class, EntityDataSerializers.INT);
    private UUID targetUuid;
    private UUID chargeUuid;

    public AttachedC4VisualEntity(EntityType<? extends AttachedC4VisualEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    public AttachedC4VisualEntity(Level level, LivingEntity target, UUID chargeUuid) {
        this(C4Content.attachedC4VisualEntityType(), level);
        this.targetUuid = target.getUUID();
        this.chargeUuid = chargeUuid;
        this.entityData.set(TARGET_ID, target.getId());
        this.entityData.set(SIDE_SLOT, sideSlot(chargeUuid));
        follow(target);
    }

    @Override
    protected void defineSynchedData() {
        this.entityData.define(TARGET_ID, -1);
        this.entityData.define(SIDE_SLOT, 0);
    }

    @Override
    public void tick() {
        super.tick();
        LivingEntity target = resolveTarget();
        if (target != null && target.isAlive()) {
            if (!level().isClientSide) {
                this.entityData.set(TARGET_ID, target.getId());
            }
            follow(target);
        } else if (!level().isClientSide && tickCount > 100) {
            discard();
        }
    }

    private LivingEntity resolveTarget() {
        if (level().isClientSide) {
            Entity entity = level().getEntity(this.entityData.get(TARGET_ID));
            return entity instanceof LivingEntity living ? living : null;
        }
        if (targetUuid == null || !(level() instanceof ServerLevel serverLevel)) {
            return null;
        }
        Entity entity = serverLevel.getEntity(targetUuid);
        return entity instanceof LivingEntity living ? living : null;
    }

    private void follow(LivingEntity target) {
        float bodyYaw = target.yBodyRot;
        double radians = Math.toRadians(bodyYaw);
        double frontOffset = target.getBbWidth() * 0.5D + 0.035D;
        double sideOffset = this.entityData.get(SIDE_SLOT) * 0.16D;
        double frontX = -Mth.sin((float) radians);
        double frontZ = Mth.cos((float) radians);
        double rightX = -frontZ;
        double rightZ = frontX;
        setPos(
                target.getX() + frontX * frontOffset + rightX * sideOffset,
                target.getY() + target.getBbHeight() * 0.66D,
                target.getZ() + frontZ * frontOffset + rightZ * sideOffset
        );
        setYRot(bodyYaw);
        yRotO = bodyYaw;
    }

    public UUID getChargeUuid() {
        return chargeUuid;
    }

    public boolean represents(UUID chargeId) {
        return chargeId != null && chargeId.equals(chargeUuid);
    }

    private static int sideSlot(UUID chargeId) {
        return Math.floorMod(chargeId == null ? 0 : chargeId.hashCode(), 3) - 1;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID("Target")) targetUuid = tag.getUUID("Target");
        if (tag.hasUUID("Charge")) {
            chargeUuid = tag.getUUID("Charge");
            this.entityData.set(SIDE_SLOT, sideSlot(chargeUuid));
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (targetUuid != null) tag.putUUID("Target", targetUuid);
        if (chargeUuid != null) tag.putUUID("Charge", chargeUuid);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }
}
