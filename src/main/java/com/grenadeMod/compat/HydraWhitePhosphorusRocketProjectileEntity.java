package com.grenadeMod.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.registries.ForgeRegistries;
import net.mcreator.crustychunks.init.CrustyChunksModParticleTypes;
import net.mcreator.crustychunks.procedures.ForceChunksProcedure;

public class HydraWhitePhosphorusRocketProjectileEntity extends AbstractArrow implements ItemSupplier {
    public static final int MAX_FLIGHT_TIME_TICKS = HydraRocketProjectileEntity.MAX_FLIGHT_TIME_TICKS;
    public static final float LAUNCH_SPEED = HydraRocketProjectileEntity.LAUNCH_SPEED;
    public static final double BASE_DAMAGE = HydraRocketProjectileEntity.BASE_DAMAGE;
    public static final int KNOCKBACK = HydraRocketProjectileEntity.KNOCKBACK;
    public static final double HYDRA_THRUST_FACTOR = HydraRocketProjectileEntity.HYDRA_THRUST_FACTOR;
    private static final int FORCE_CHUNKS_INTERVAL_TICKS = 4;
    private Vec3 lastFreePos = Vec3.ZERO;

    public HydraWhitePhosphorusRocketProjectileEntity(EntityType<? extends HydraWhitePhosphorusRocketProjectileEntity> entityType, Level level) {
        super(entityType, level);
        this.pickup = Pickup.DISALLOWED;
    }

    public HydraWhitePhosphorusRocketProjectileEntity(EntityType<? extends HydraWhitePhosphorusRocketProjectileEntity> entityType, LivingEntity shooter, Level level) {
        super(entityType, shooter, level);
        this.pickup = Pickup.DISALLOWED;
    }

    public HydraWhitePhosphorusRocketProjectileEntity(EntityType<? extends HydraWhitePhosphorusRocketProjectileEntity> entityType, double x, double y, double z, Level level) {
        super(entityType, x, y, z, level);
        this.pickup = Pickup.DISALLOWED;
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public ItemStack getItem() {
        return new ItemStack(HydraRocketContent.HYDRA_WP_ROCKET.get());
    }

    @Override
    protected ItemStack getPickupItem() {
        return new ItemStack(HydraRocketContent.HYDRA_WP_ROCKET.get());
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        explode(result.getLocation());
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        Vec3 impactPos = result.getLocation().add(
                result.getDirection().getStepX() * 0.12D,
                result.getDirection().getStepY() * 0.12D,
                result.getDirection().getStepZ() * 0.12D
        );
        explode(impactPos);
    }

    @Override
    public void tick() {
        Vec3 before = this.position();
        super.tick();

        if (!this.isInWall()) {
            this.lastFreePos = this.position();
        } else if (this.lastFreePos == Vec3.ZERO) {
            this.lastFreePos = before;
        }

        Level level = this.level();
        if (!level.isClientSide && (this.tickCount == 1 || this.tickCount % FORCE_CHUNKS_INTERVAL_TICKS == 0)) {
            ForceChunksProcedure.execute(level, this.getX(), this.getY(), this.getZ());
        }

        CompoundTag tag = this.getPersistentData();
        tag.putDouble("MaxTime", MAX_FLIGHT_TIME_TICKS);
        double time = tag.getDouble("Time") + 1.0D;
        tag.putDouble("Time", time);

        if (time <= MAX_FLIGHT_TIME_TICKS) {
            spawnFlightParticles();
            if (Math.abs((time / 5.0D) - Math.round(time / 5.0D)) < 1.0E-6D && level instanceof ServerLevel serverLevel) {
                SoundEvent flightSound = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("crusty_chunks", "rocketflight"));
                if (flightSound != null) {
                    serverLevel.playSound(null,
                            BlockPos.containing(this.getX(), this.getY(), this.getZ()),
                            flightSound,
                            SoundSource.NEUTRAL,
                            10.0F,
                            (float) Mth.nextDouble(random, 1.3D, 1.4D));
                }
            }

            this.setDeltaMovement(this.getDeltaMovement().scale(HYDRA_THRUST_FACTOR));
        }

        if (this.isInWall()) {
            Vec3 fallbackPos = this.lastFreePos;
            Vec3 motion = this.getDeltaMovement();
            if (motion.lengthSqr() > 1.0E-6D) {
                fallbackPos = fallbackPos.add(motion.normalize().scale(0.15D));
            }
            explode(fallbackPos);
        }
    }

    private void spawnFlightParticles() {
        Level level = this.level();
        SimpleParticleType campSmoke = CrustyChunksModParticleTypes.CAMP_SMOKE.get();
        SimpleParticleType rocketFlame = CrustyChunksModParticleTypes.ROCKET_FLAME.get();
        RandomSource random = this.random;

        for (int i = 0; i < 4; i++) {
            level.addParticle(campSmoke,
                    this.getX() + Mth.nextDouble(random, -0.1D, 0.1D),
                    this.getY() + Mth.nextDouble(random, -0.1D, 0.1D),
                    this.getZ() + Mth.nextDouble(random, -0.1D, 0.1D),
                    Mth.nextDouble(random, -0.1D, 0.1D),
                    Mth.nextDouble(random, -0.1D, 0.1D),
                    Mth.nextDouble(random, -0.1D, 0.1D));
        }

        Vec3 motion = this.getDeltaMovement();
        level.addParticle(rocketFlame, this.getX(), this.getY(), this.getZ(), motion.x, motion.y, motion.z);
    }

    private void explode(Vec3 impactPos) {
        if (this.isRemoved()) {
            return;
        }

        if (this.level() instanceof ServerLevel serverLevel) {
            // Match Warium's smoke grenade shell base smoke path instead of layering an HE-style
            // TinyExplosionProcedure on top. The lingering WP cloud still comes from our payload.
            HydraWhitePhosphorusPayload.explode(serverLevel, impactPos, getOwner());
            this.discard();
        }
    }

    public static HydraWhitePhosphorusRocketProjectileEntity shootFromPod(ServerLevel level, Vec3 spawnPos, Vec3 launchDirection) {
        HydraWhitePhosphorusRocketProjectileEntity projectile = new HydraWhitePhosphorusRocketProjectileEntity(HydraRocketContent.HYDRA_WP_ROCKET_PROJECTILE.get(), level);
        projectile.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        projectile.setNoGravity(true);
        projectile.setCritArrow(true);
        projectile.setBaseDamage(BASE_DAMAGE);
        projectile.setKnockback(KNOCKBACK);
        projectile.setSecondsOnFire(100);

        Vec3 direction = launchDirection.lengthSqr() > 1.0E-6D ? launchDirection.normalize() : new Vec3(0.0D, 0.0D, 1.0D);
        projectile.shoot(direction.x, direction.y, direction.z, LAUNCH_SPEED, 0.0F);
        level.addFreshEntity(projectile);
        HydraRocketProjectileEntity.playLaunchSounds(level, spawnPos);
        return projectile;
    }
}
