package com.grenadeMod.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.UUID;

public class ThrownC4Entity extends ThrowableItemProjectile {
    public ThrownC4Entity(EntityType<? extends ThrownC4Entity> type, Level level) {
        super(type, level);
    }

    public ThrownC4Entity(Level level, LivingEntity owner) {
        super(C4Content.thrownC4EntityType(), owner, level);
    }

    public ThrownC4Entity(Level level, double x, double y, double z) {
        super(C4Content.thrownC4EntityType(), x, y, z, level);
    }

    @Override
    protected Item getDefaultItem() {
        return C4Content.c4Item();
    }

    @Override
    protected float getGravity() {
        return 0.055F;
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        super.onHitBlock(hit);
        if (level().isClientSide) {
            return;
        }

        Direction face = hit.getDirection();
        BlockPos supportPos = hit.getBlockPos();
        BlockPos placePos = supportPos.relative(face);
        BlockState supportState = level().getBlockState(supportPos);
        BlockState existingState = level().getBlockState(placePos);

        if (supportState.is(C4Content.c4Block()) || existingState.is(C4Content.c4Block()) || !level().isEmptyBlock(placePos)) {
            dropC4Item();
            return;
        }

        Entity owner = getOwner();
        UUID ownerId = owner instanceof Player player ? player.getUUID() : null;
        if (ownerId == null) {
            dropC4Item();
            return;
        }

        BlockState c4State = C4Content.c4Block().defaultBlockState().setValue(C4Block.FACING, face);
        if (!c4State.canSurvive(level(), placePos)) {
            dropC4Item();
            return;
        }

        if (level().setBlock(placePos, c4State, 3)) {
            if (level().getBlockEntity(placePos) instanceof C4BlockEntity c4BlockEntity) {
                c4BlockEntity.initialize(ownerId, level().getGameTime());
                C4Tracker.enforceLimit((net.minecraft.server.level.ServerLevel) level(), ownerId, placePos);
            }
            level().playSound(null, blockPosition(), SoundEvents.SLIME_BLOCK_PLACE, SoundSource.BLOCKS, 0.75F, 0.65F);
            discard();
        } else {
            dropC4Item();
        }
    }

    private void dropC4Item() {
        if (!level().isClientSide) {
            Containers.dropItemStack(level(), getX(), getY(), getZ(), new ItemStack(C4Content.c4Item()));
            level().playSound(null, blockPosition(), SoundEvents.SLIME_BLOCK_BREAK, SoundSource.BLOCKS, 0.55F, 0.55F);
        }
        discard();
    }
}
