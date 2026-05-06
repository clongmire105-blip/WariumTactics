package com.grenadeMod.compat.rscamera;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

import org.valkyrienskies.core.api.ships.LoadedShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.common.entity.ShipMountedToData;
import org.valkyrienskies.mod.common.entity.ShipMountedToDataProvider;
import org.valkyrienskies.mod.common.util.VectorConversionsMCKt;

/**
 * A tiny, invisible "anchor seat" that can provide Valkyrien Skies ship-mount data for its passenger.
 *
 * This mirrors the core idea in Tallyho:
 * - Spawn a persistent camera entity.
 * - Mount it onto a lightweight seat entity that implements {@link ShipMountedToDataProvider}.
 * - The camera entity then becomes ship-mounted and remains perfectly smooth on moving ships.
 *
 * The seat entity itself does not move; it exists at the RS camera block position (shipyard coordinates).
 */
public class RsCameraAnchorSeatEntity extends Entity implements ShipMountedToDataProvider {

    private int timeoutTicks = 0;

    public RsCameraAnchorSeatEntity(EntityType<? extends RsCameraAnchorSeatEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData() {
        // no synced data
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        // nothing to load
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        // nothing to save
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();

        // Server-only lifetime cleanup.
        if (this.level().isClientSide) return;

        // Keep alive indefinitely while ridden.
        if (this.isVehicle() && this.getFirstPassenger() != null) {
            this.timeoutTicks = 0;
            return;
        }

        // If not ridden, discard after a short grace period to avoid entity leaks.
        this.timeoutTicks++;
        if (this.timeoutTicks > 100) {
            this.discard();
        }
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return this.getPassengers().isEmpty();
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction moveFunc) {
        // Place passenger exactly at the seat position. The passenger is a camera entity, so we don't want offsets.
        moveFunc.accept(passenger, this.getX(), this.getY(), this.getZ());
    }

    /**
     * VS hook: provide ship-mounted data for the passenger.
     *
     * The data uses SHIPYARD coordinates (the static coordinate space of ship blocks).
     * VS will apply its ship->world render transform when rendering / building the camera.
     */
    @Override
    public ShipMountedToData provideShipMountedToData(Entity passenger, Float partialTick) {
        try {
            LoadedShip ship = VSGameUtilsKt.getShipObjectManagingPos(this.level(), VectorConversionsMCKt.toJOML(this.position()));
            if (ship == null) return null;

            // Mount position in shipyard coordinates.
            return new ShipMountedToData(ship, VectorConversionsMCKt.toJOML(this.position()));
        } catch (Throwable t) {
            return null;
        }
    }
}
