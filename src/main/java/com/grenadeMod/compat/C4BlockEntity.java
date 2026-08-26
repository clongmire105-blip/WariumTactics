package com.grenadeMod.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.UUID;

public class C4BlockEntity extends BlockEntity {
    private UUID owner;
    private long placedGameTime;

    public C4BlockEntity(BlockPos pos, BlockState state) {
        super(C4Content.c4BlockEntityType(), pos, state);
    }

    public void initialize(UUID owner, long placedGameTime) {
        this.owner = owner;
        this.placedGameTime = placedGameTime;
        setChanged();
        registerWithTracker();
    }

    public UUID getOwner() {
        return owner;
    }

    public long getPlacedGameTime() {
        return placedGameTime;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        registerWithTracker();
    }

    @Override
    public void setRemoved() {
        unregisterFromTracker();
        super.setRemoved();
    }


    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        if (tag.hasUUID("Owner")) {
            owner = tag.getUUID("Owner");
        }
        placedGameTime = tag.getLong("PlacedGameTime");
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (owner != null) {
            tag.putUUID("Owner", owner);
        }
        tag.putLong("PlacedGameTime", placedGameTime);
    }

    private void registerWithTracker() {
        if (level instanceof ServerLevel serverLevel && owner != null) {
            C4Tracker.register(serverLevel, worldPosition, owner, placedGameTime);
        }
    }

    private void unregisterFromTracker() {
        if (level instanceof ServerLevel serverLevel && owner != null) {
            C4Tracker.unregister(serverLevel, worldPosition, owner);
        }
    }
}
