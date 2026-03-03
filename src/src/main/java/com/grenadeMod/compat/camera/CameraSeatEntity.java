package com.grenadeMod.compat.camera;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkHooks;

import java.util.UUID;

/**
 * A tiny, invisible "seat" entity used to keep the player physically locked in place.
 *
 * <p>We mount the player onto this entity when they start viewing a camera so:
 * <ul>
 *   <li>The player's world position stays fixed server-side (no accidental walking).
 *   <li>Vanilla shift-to-dismount still works as an intuitive exit gesture.</li>
 * </ul>
 */
public class CameraSeatEntity extends Entity {
    private static final String TAG_OWNER = "Owner";

    private UUID owner;

    public CameraSeatEntity(EntityType<? extends CameraSeatEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData() {
        // no synced data
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isInvisible() {
        return true;
    }

    @Override
    public boolean canCollideWith(Entity other) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doWaterSplashEffect() {
        // no-op
    }

    @Override
    public boolean canAddPassenger(Entity passenger) {
        return getPassengers().isEmpty() && passenger instanceof Player;
    }

    @Override
    public double getPassengersRidingOffset() {
        // Keep the rider's feet at the same Y as the seat.
        return 0.0;
    }

    @Override
    public boolean shouldRiderSit() {
        return true;
    }

    public void setOwner(ServerPlayer player) {
        this.owner = player.getUUID();
    }

    public UUID getOwner() {
        return owner;
    }

    @Override
    public void tick() {
        super.tick();

        // If the rider dismounts (shift, death, teleport, etc.), remove the seat so it can't linger.
        if (!level().isClientSide) {
            if (!this.isVehicle()) {
                this.discard();
            } else {
                // Force the seat to stay perfectly still.
                this.setDeltaMovement(0, 0, 0);
            }
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.hasUUID(TAG_OWNER)) owner = tag.getUUID(TAG_OWNER);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        if (owner != null) tag.putUUID(TAG_OWNER, owner);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
