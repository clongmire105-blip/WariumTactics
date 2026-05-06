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

public class HydraRocketProjectileEntity extends AbstractArrow implements ItemSupplier {
    public static final double FIRE_SPEAR_THRUST_FACTOR = 1.01D;
    public static final double HYDRA_THRUST_MULTIPLIER = 1.75D;
    /**
     * Edit this value if you want to tune the Hydra rocket's in-flight acceleration/boost speed.
     * 1.75D = 75% faster acceleration than the stock Fire Spear rocket.
     */
    public static final double HYDRA_THRUST_FACTOR = 1.0D + ((FIRE_SPEAR_THRUST_FACTOR - 1.0D) * HYDRA_THRUST_MULTIPLIER);
    public static final int MAX_FLIGHT_TIME_TICKS = 70;
    public static final float LAUNCH_SPEED = 6.0F;
    public static final double BASE_DAMAGE = 4.0D;
    public static final int KNOCKBACK = 5;
    private static final int FORCE_CHUNKS_INTERVAL_TICKS = 4;

    public HydraRocketProjectileEntity(EntityType<? extends HydraRocketProjectileEntity> entityType, Level level) {
        super(entityType, level);
        this.pickup = Pickup.DISALLOWED;
    }

    public HydraRocketProjectileEntity(EntityType<? extends HydraRocketProjectileEntity> entityType, LivingEntity shooter, Level level) {
        super(entityType, shooter, level);
        this.pickup = Pickup.DISALLOWED;
    }

    public HydraRocketProjectileEntity(EntityType<? extends HydraRocketProjectileEntity> entityType, double x, double y, double z, Level level) {
        super(entityType, x, y, z, level);
        this.pickup = Pickup.DISALLOWED;
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public ItemStack getItem() {
        return new ItemStack(HydraRocketContent.HYDRA_ROCKET.get());
    }

    @Override
    protected ItemStack getPickupItem() {
        return new ItemStack(HydraRocketContent.HYDRA_ROCKET.get());
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        explode();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        explode();
    }

    @Override
    public void tick() {
        super.tick();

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
            explode();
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

    private void explode() {
        if (this.isRemoved()) {
            return;
        }

        Level level = this.level();
        if (!level.isClientSide) {
            level.explode(this, this.getX(), this.getY(), this.getZ(), 2.0F, Level.ExplosionInteraction.NONE);
            this.discard();
        }
    }

    public static HydraRocketProjectileEntity shootFromPod(ServerLevel level, Vec3 spawnPos, Vec3 launchDirection) {
        HydraRocketProjectileEntity projectile = new HydraRocketProjectileEntity(HydraRocketContent.HYDRA_ROCKET_PROJECTILE.get(), level);
        projectile.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        projectile.setNoGravity(true);
        projectile.setCritArrow(true);
        projectile.setBaseDamage(BASE_DAMAGE);
        projectile.setKnockback(KNOCKBACK);
        projectile.setSecondsOnFire(100);

        Vec3 direction = launchDirection.lengthSqr() > 1.0E-6D ? launchDirection.normalize() : new Vec3(0.0D, 0.0D, 1.0D);
        projectile.shoot(direction.x, direction.y, direction.z, LAUNCH_SPEED, 0.0F);
        level.addFreshEntity(projectile);
        playLaunchSounds(level, spawnPos);
        return projectile;
    }

    public static void playLaunchSounds(ServerLevel level, Vec3 spawnPos) {
        SoundEvent heavyLaunch = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("crusty_chunks", "heavylaunch"));
        if (heavyLaunch != null) {
            level.playSound(null, spawnPos.x, spawnPos.y, spawnPos.z, heavyLaunch, SoundSource.PLAYERS, 1.0F, 1.0F);
        }

        SoundEvent podFar = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("crusty_chunks", "peelerpodfar"));
        if (podFar != null) {
            level.playSound(null, spawnPos.x, spawnPos.y, spawnPos.z, podFar, SoundSource.PLAYERS, 2.0F, 1.0F);
        }
    }
}
