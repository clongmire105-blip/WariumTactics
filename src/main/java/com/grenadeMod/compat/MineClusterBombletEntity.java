package com.grenadeMod.compat;

import com.grenadeMod.ModEntities;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

/** Small, placeable land-mine submunition used only by Warium Tactics cluster payloads. */
public class MineClusterBombletEntity extends AbstractArrow {
    public MineClusterBombletEntity(EntityType<? extends MineClusterBombletEntity> type, Level level) {
        super(type, level);
        this.pickup = Pickup.DISALLOWED;
        this.setBaseDamage(5.0D);
        this.setKnockback(1);
        this.setSilent(true);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    protected ItemStack getPickupItem() {
        return ItemStack.EMPTY;
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        if (!level().isClientSide && level() instanceof ServerLevel serverLevel) {
            if (MineClusterSupport.placeMineAtImpact(serverLevel, hit, this)) {
                discard();
            } else {
                Vec3 normal = new Vec3(hit.getDirection().getStepX(), hit.getDirection().getStepY(), hit.getDirection().getStepZ());
                setPos(hit.getLocation().add(normal.scale(0.15D)));
                setDeltaMovement(getDeltaMovement().scale(0.35D).add(normal.scale(0.08D)));
            }
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        if (!level().isClientSide && level() instanceof ServerLevel serverLevel
                && MineClusterSupport.tryPlaceNearEntity(serverLevel, this)) {
            discard();
        }
    }

    public static MineClusterBombletEntity create(ServerLevel level) {
        return new MineClusterBombletEntity(ModEntities.MINE_CLUSTER_BOMBLET.get(), level);
    }
}
