package com.grenadeMod.compat;

import com.grenadeMod.ModEntities;
import net.mcreator.crustychunks.CrustyChunksMod;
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
import net.mcreator.crustychunks.procedures.ClusterRocketHitProcedure;
import net.mcreator.crustychunks.procedures.OrdinanceTriggerProcedure;

/** Dedicated rocket for the mine-cluster ordinance payload. */
public class MineClusterRocketEntity extends AbstractArrow {
    public MineClusterRocketEntity(EntityType<? extends MineClusterRocketEntity> type, Level level) {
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
    public void tick() {
        super.tick();
        if (!level().isClientSide) {
            ServerLevel serverLevel = (ServerLevel) level();
            double time = getPersistentData().getDouble("Time") + 1.0D;
            getPersistentData().putDouble("MaxTime", MineClusterSupport.NATIVE_CLUSTER_DISPENSE_TICK);
            getPersistentData().putDouble("Time", time);

            if (time > MineClusterSupport.NATIVE_CLUSTER_DISPENSE_TICK) {
                deploy(position(), getDeltaMovement());
            } else {
                MineClusterSupport.emitNativeClusterRocketFlightEffects(serverLevel, this, time);
                setDeltaMovement(MineClusterSupport.applyNativeClusterRocketThrust(getDeltaMovement()));
            }

            if (OrdinanceTriggerProcedure.execute(serverLevel, this)) {
                discard();
                CrustyChunksMod.queueServerWork(1, () -> ClusterRocketHitProcedure.execute(serverLevel, this));
            }
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult hit) {
        super.onHitBlock(hit);
        if (!level().isClientSide) ClusterRocketHitProcedure.execute(level(), this);
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        super.onHitEntity(hit);
        if (!level().isClientSide) ClusterRocketHitProcedure.execute(level(), this);
    }

    private void deploy(Vec3 pos, Vec3 motion) {
        if (isRemoved() || !(level() instanceof ServerLevel serverLevel)) return;
        MineClusterSupport.spawnMineClusterBomblets(serverLevel, pos, motion, 5.0F, MineClusterSupport.NATIVE_CLUSTER_INACCURACY);
        discard();
    }

    public static MineClusterRocketEntity launch(ServerLevel level, Vec3 pos, Vec3 direction) {
        MineClusterRocketEntity rocket = new MineClusterRocketEntity(ModEntities.MINE_CLUSTER_ROCKET.get(), level);
        rocket.setPos(pos.x, pos.y, pos.z);
        Vec3 normalized = direction.lengthSqr() > 1.0E-6D ? direction.normalize() : new Vec3(0.0D, 0.0D, 1.0D);
        rocket.shoot(normalized.x, normalized.y, normalized.z, 4.5F, 3.0F);
        level.addFreshEntity(rocket);
        return rocket;
    }
}
