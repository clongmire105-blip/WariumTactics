package com.grenadeMod.compat.tvmissile;

import com.grenadeMod.ModEntities;
import com.grenadeMod.compat.ModNetworking;
import com.grenadeMod.compat.WariumExplosionCompat;
import com.grenadeMod.compat.laserdesignator.LaserDesignationHitConfirmS2CPacket;
import net.mcreator.crustychunks.init.CrustyChunksModParticleTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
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
import rbasamoyai.ritchiesprojectilelib.RitchiesProjectileLib;

import java.util.Optional;
import java.util.UUID;

public class TvOrdinanceMissileEntity extends AbstractArrow implements ItemSupplier, TvGuidedOrdnanceEntity {
    public static final float LAUNCH_SPEED = 2.25F;
    public static final float MIN_LAUNCH_UP_PITCH_DEGREES = 4.0F;
    public static final int LAUNCH_STRAIGHT_HOLD_TICKS = 10;
    public static final int LAUNCH_COLLISION_GRACE_TICKS = 6;
    public static final int SELF_DESTRUCT_TICKS = 140; // 7 seconds at 20 TPS
    public static final int MOTOR_BURN_TICKS = 140;
    // Player TV steering is accepted only while the motor is burning.
    // If SELF_DESTRUCT_TICKS is later raised above MOTOR_BURN_TICKS, the missile
    // will coast after burnout and ignore new mouse/packet inputs.
    public static final int GUIDANCE_ACTIVE_TICKS = MOTOR_BURN_TICKS;
    public static final double MIN_SPEED = 1.85D;
    public static final double MAX_SPEED = 5.25D;
    public static final double THRUST_PER_TICK = 1.012D;

    // Main TV missile handling knobs:
    // Lower values make the missile stiffer/slower to turn. Higher values make it more agile.
    // 1.25 deg/tick ~= 25 deg/sec at 20 TPS. The previous value was 4.5 deg/tick ~= 90 deg/sec.
    public static final float MAX_YAW_TURN_DEGREES_PER_TICK = 1.25F;
    public static final float MAX_PITCH_TURN_DEGREES_PER_TICK = 1.05F;

    // Server-side velocity smoothing. This blends the missile's current flight vector
    // toward the newly commanded vector instead of snapping velocity to the latest
    // command every tick. It reduces visible nose/camera jitter when the TV camera is
    // mounted forward of the missile body. Higher = more responsive / less smoothing;
    // lower = smoother / more damped. Good range: 0.55F to 0.85F.
    public static final float VELOCITY_DIRECTION_LERP = 0.68F;

    // RPL chunkloading knobs. RPL ages queued chunks out automatically, so the
    // missile only needs to keep refreshing its current/ahead chunks while alive.
    // Radius 1 = a 3x3 chunk area around the target chunk. Prediction keeps
    // high-speed missiles from outrunning the loaded area.
    public static final int CHUNKLOAD_INTERVAL_TICKS = 3;
    public static final int CHUNKLOAD_RADIUS_CHUNKS = 1;
    public static final int CHUNKLOAD_LOOKAHEAD_TICKS = 6;

    private static final String NBT_CONTROLLER = "WT_TV_Controller";
    private static final String NBT_CAMERA_ID = "WT_TV_CameraId";
    private static final String NBT_DESIRED_YAW = "WT_TV_DesiredYaw";
    private static final String NBT_DESIRED_PITCH = "WT_TV_DesiredPitch";

    private UUID controllerUuid;
    private int cameraEntityId = -1;
    private float desiredYaw;
    private float desiredPitch;
    private Vec3 launchHoldDirection;
    private boolean stoppingView;

    public TvOrdinanceMissileEntity(EntityType<? extends TvOrdinanceMissileEntity> type, Level level) {
        super(type, level);
        this.pickup = Pickup.DISALLOWED;
        this.setNoGravity(true);
    }

    public TvOrdinanceMissileEntity(EntityType<? extends TvOrdinanceMissileEntity> type, LivingEntity shooter, Level level) {
        super(type, shooter, level);
        this.pickup = Pickup.DISALLOWED;
        this.setNoGravity(true);
    }

    public TvOrdinanceMissileEntity(EntityType<? extends TvOrdinanceMissileEntity> type, double x, double y, double z, Level level) {
        super(type, x, y, z, level);
        this.pickup = Pickup.DISALLOWED;
        this.setNoGravity(true);
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public ItemStack getItem() {
        return new ItemStack(TvOrdinanceContent.TV_ORDINANCE_NOSE_WARHEAD.get());
    }

    @Override
    protected ItemStack getPickupItem() {
        return ItemStack.EMPTY;
    }

    public Optional<UUID> getControllerUuid() {
        return Optional.ofNullable(this.controllerUuid);
    }

    public int getCameraEntityId() {
        return this.cameraEntityId;
    }

    public void setCameraEntityId(int cameraEntityId) {
        this.cameraEntityId = cameraEntityId;
        this.getPersistentData().putInt(NBT_CAMERA_ID, cameraEntityId);
    }

    public void setController(ServerPlayer player) {
        if (player == null) {
            clearController();
            return;
        }
        this.controllerUuid = player.getUUID();
        this.setOwner(player);
        this.getPersistentData().putUUID(NBT_CONTROLLER, this.controllerUuid);
    }

    public void clearController() {
        this.controllerUuid = null;
        this.getPersistentData().remove(NBT_CONTROLLER);
    }

    @Override
    public boolean broadcastToPlayer(ServerPlayer player) {
        if (player != null && this.controllerUuid != null && this.controllerUuid.equals(player.getUUID())) {
            return true;
        }
        return super.broadcastToPlayer(player);
    }

    public void setDesiredView(float yaw, float pitch) {
        // After motor burnout the TV seeker/controls are considered inert.
        // Keep accepting packets harmlessly, but do not let them change the
        // missile's commanded heading once thrust-guidance has ended.
        if (hasGuidanceBurnedOut() || this.tickCount > 0 && this.tickCount <= LAUNCH_STRAIGHT_HOLD_TICKS) {
            return;
        }

        this.desiredYaw = Mth.wrapDegrees(yaw);
        this.desiredPitch = Mth.clamp(pitch, -89.0F, 89.0F);
        this.getPersistentData().putFloat(NBT_DESIRED_YAW, this.desiredYaw);
        this.getPersistentData().putFloat(NBT_DESIRED_PITCH, this.desiredPitch);
    }

    @Override
    public void tick() {
        this.setNoGravity(true);

        if (!this.level().isClientSide) {
            queueTvMissileChunkloads();
            applyTvGuidance();
        }

        super.tick();

        updateRotationFromMotion();
        if (!this.level().isClientSide) {
            sendCameraPoseToController();
            playFlightSounds();
        }
        spawnFlightParticles();

        if (!this.level().isClientSide) {
            boolean blockedAfterLaunch = this.tickCount > LAUNCH_COLLISION_GRACE_TICKS && this.isInWall();
            if (this.tickCount >= SELF_DESTRUCT_TICKS || blockedAfterLaunch) {
                explode(blockedAfterLaunch);
            }
        }
    }

    private void queueTvMissileChunkloads() {
        if (!(this.level() instanceof ServerLevel serverLevel)) return;
        if (CHUNKLOAD_INTERVAL_TICKS > 1 && this.tickCount % CHUNKLOAD_INTERVAL_TICKS != 0) return;

        Vec3 currentPos = this.position();
        queueChunkArea(serverLevel, currentPos, CHUNKLOAD_RADIUS_CHUNKS);

        Vec3 motion = this.getDeltaMovement();
        if (motion.lengthSqr() > 1.0E-6D) {
            Vec3 aheadPos = currentPos.add(motion.scale(CHUNKLOAD_LOOKAHEAD_TICKS));
            queueChunkArea(serverLevel, aheadPos, CHUNKLOAD_RADIUS_CHUNKS);
        }

    }

    private Vec3 predictedCameraPosition(Vec3 ordnancePos, Vec3 motion) {
        Vec3 look = motion;
        if (look.lengthSqr() < 1.0E-6D) {
            look = Vec3.directionFromRotation(this.getXRot(), this.getYRot());
        }
        if (look.lengthSqr() < 1.0E-6D) {
            look = this.getLookAngle();
        }
        if (look.lengthSqr() < 1.0E-6D) {
            look = new Vec3(0.0D, 0.0D, 1.0D);
        }
        look = look.normalize();
        return ordnancePos.add(look.scale(TvMissileCameraEntity.NOSE_CAMERA_OFFSET)).add(0.0D, TvMissileCameraEntity.NOSE_CAMERA_Y_OFFSET, 0.0D);
    }

    private void sendCameraPoseToController() {
        if (!(this.level() instanceof ServerLevel serverLevel)) return;
        if (this.cameraEntityId < 0) return;
        Vec3 motion = this.getDeltaMovement();
        Vec3 cameraPos = predictedCameraPosition(this.position(), motion);
        float yaw = motion.lengthSqr() > 1.0E-6D ? yawFromVector(motion) : this.getYRot();
        float pitch = motion.lengthSqr() > 1.0E-6D ? pitchFromVector(motion) : this.getXRot();
        TvMissileViewState.sendPoseToController(serverLevel, this, this.cameraEntityId, cameraPos, yaw, pitch, remainingFuelPercent());
    }

    private static void queueChunkArea(ServerLevel level, Vec3 pos, int radiusChunks) {
        ChunkPos center = new ChunkPos(BlockPos.containing(pos));
        int radius = Math.max(0, radiusChunks);
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                RitchiesProjectileLib.queueForceLoad(level, center.x + dx, center.z + dz);
            }
        }
    }

    private void applyTvGuidance() {
        Vec3 currentMotion = this.getDeltaMovement();
        double speed = currentMotion.length();
        if (!Double.isFinite(speed) || speed < 0.05D) {
            speed = MIN_SPEED;
        }

        // Once the motor/guidance window is over, stop steering completely.
        // The missile keeps its current velocity direction and only bleeds speed.
        // This prevents late player inputs from producing fin/control corrections
        // after burnout.
        if (hasGuidanceBurnedOut()) {
            Vec3 coastDir = currentMotion.lengthSqr() > 1.0E-6D
                    ? currentMotion.normalize()
                    : Vec3.directionFromRotation(this.getXRot(), this.getYRot()).normalize();
            speed = Mth.clamp(speed * 0.998D, MIN_SPEED * 0.65D, MAX_SPEED);
            this.setDeltaMovement(coastDir.scale(speed));
            float coastYaw = yawFromVector(coastDir);
            float coastPitch = pitchFromVector(coastDir);
            this.setYRot(coastYaw);
            this.setXRot(coastPitch);
            this.yRotO = coastYaw;
            this.xRotO = coastPitch;
            return;
        }

        if (this.tickCount <= LAUNCH_STRAIGHT_HOLD_TICKS) {
            Vec3 holdDir = this.launchHoldDirection;
            if (!isFinite(holdDir) || holdDir.lengthSqr() <= 1.0E-8D) {
                holdDir = currentMotion.lengthSqr() > 1.0E-6D ? currentMotion.normalize() : new Vec3(0.0D, 0.0D, 1.0D);
            } else {
                holdDir = holdDir.normalize();
            }
            this.launchHoldDirection = holdDir;
            speed = Mth.clamp(Math.max(speed, (double) LAUNCH_SPEED), MIN_SPEED, MAX_SPEED);
            this.setDeltaMovement(holdDir.scale(speed));
            float holdYaw = yawFromVector(holdDir);
            float holdPitch = pitchFromVector(holdDir);
            this.setYRot(holdYaw);
            this.setXRot(holdPitch);
            this.yRotO = holdYaw;
            this.xRotO = holdPitch;
            return;
        }

        float currentYaw;
        float currentPitch;
        if (currentMotion.lengthSqr() > 1.0E-6D) {
            currentYaw = yawFromVector(currentMotion);
            currentPitch = pitchFromVector(currentMotion);
        } else {
            currentYaw = this.getYRot();
            currentPitch = this.getXRot();
        }

        float nextYaw = approachDegrees(currentYaw, this.desiredYaw, MAX_YAW_TURN_DEGREES_PER_TICK);
        float nextPitch = approachDegrees(currentPitch, this.desiredPitch, MAX_PITCH_TURN_DEGREES_PER_TICK);
        nextPitch = Mth.clamp(nextPitch, -89.0F, 89.0F);

        speed = Mth.clamp(speed * THRUST_PER_TICK, MIN_SPEED, MAX_SPEED);

        Vec3 currentDir = currentMotion.lengthSqr() > 1.0E-6D
                ? currentMotion.normalize()
                : Vec3.directionFromRotation(currentPitch, currentYaw).normalize();
        Vec3 commandedDir = Vec3.directionFromRotation(nextPitch, nextYaw).normalize();

        // Smooth the actual velocity direction on the server. The TV camera is several
        // blocks ahead of the missile, so tiny per-tick heading corrections become very
        // obvious in first person. Blending the velocity direction keeps guidance
        // server-authoritative while removing most of the visible jitter.
        Vec3 nextDir = blendDirections(currentDir, commandedDir, VELOCITY_DIRECTION_LERP);

        float actualYaw = yawFromVector(nextDir);
        float actualPitch = pitchFromVector(nextDir);
        this.setDeltaMovement(nextDir.scale(speed));
        this.setYRot(actualYaw);
        this.setXRot(actualPitch);
        this.yRotO = actualYaw;
        this.xRotO = actualPitch;
    }

    private boolean hasGuidanceBurnedOut() {
        return this.tickCount > GUIDANCE_ACTIVE_TICKS;
    }

    private void updateRotationFromMotion() {
        Vec3 motion = this.getDeltaMovement();
        if (motion.lengthSqr() <= 1.0E-6D) return;
        this.yRotO = this.getYRot();
        this.xRotO = this.getXRot();
        float yaw = yawFromVector(motion);
        float pitch = pitchFromVector(motion);
        this.setYRot(yaw);
        this.setXRot(pitch);
    }

    private static float yawFromVector(Vec3 v) {
        return (float) (Mth.atan2(-v.x, v.z) * (180.0D / Math.PI));
    }

    private static float pitchFromVector(Vec3 v) {
        double horiz = Math.sqrt(v.x * v.x + v.z * v.z);
        return (float) (Mth.atan2(-v.y, horiz) * (180.0D / Math.PI));
    }

    private static Vec3 blendDirections(Vec3 currentDir, Vec3 commandedDir, float lerp) {
        double alpha = Mth.clamp((double) lerp, 0.0D, 1.0D);
        Vec3 blended = currentDir.scale(1.0D - alpha).add(commandedDir.scale(alpha));
        if (!isFinite(blended) || blended.lengthSqr() <= 1.0E-8D) {
            return commandedDir;
        }
        return blended.normalize();
    }

    private static boolean isFinite(Vec3 v) {
        return v != null && Double.isFinite(v.x) && Double.isFinite(v.y) && Double.isFinite(v.z);
    }

    private int remainingFuelPercent() {
        int remainingTicks = Math.max(0, SELF_DESTRUCT_TICKS - this.tickCount);
        return Mth.clamp((int) Math.ceil(remainingTicks * 100.0D / SELF_DESTRUCT_TICKS), 0, 100);
    }

    private static Vec3 withMinimumLaunchPitch(Vec3 dir) {
        Vec3 normalized = dir != null && isFinite(dir) && dir.lengthSqr() > 1.0E-6D
                ? dir.normalize()
                : new Vec3(0.0D, 1.0D, 0.0D);
        double horizontal = Math.sqrt(normalized.x * normalized.x + normalized.z * normalized.z);
        if (!Double.isFinite(horizontal) || horizontal < 1.0E-6D) {
            return normalized;
        }

        double minY = Math.sin(Math.toRadians(MIN_LAUNCH_UP_PITCH_DEGREES));
        if (normalized.y >= minY) {
            return normalized;
        }

        double horizontalScale = Math.cos(Math.toRadians(MIN_LAUNCH_UP_PITCH_DEGREES)) / horizontal;
        return new Vec3(normalized.x * horizontalScale, minY, normalized.z * horizontalScale).normalize();
    }

    private static float approachDegrees(float current, float target, float maxStep) {
        float delta = Mth.wrapDegrees(target - current);
        if (delta > maxStep) delta = maxStep;
        if (delta < -maxStep) delta = -maxStep;
        return Mth.wrapDegrees(current + delta);
    }

    private void spawnFlightParticles() {
        if (!this.level().isClientSide || this.tickCount > MOTOR_BURN_TICKS) return;
        // The controller's camera sits on the missile nose, where local exhaust can
        // obscure the TV picture. Other clients still render the normal exhaust.
        if (TvMissileClientState.isViewingOrdnance(this.getId())) return;
        try {
            SimpleParticleType smoke = CrustyChunksModParticleTypes.CAMP_SMOKE.get();
            SimpleParticleType flame = CrustyChunksModParticleTypes.ROCKET_FLAME.get();
            Vec3 motion = this.getDeltaMovement();
            this.level().addParticle(flame, this.getX(), this.getY(), this.getZ(), motion.x, motion.y, motion.z);
            if (this.tickCount % 2 == 0) {
                this.level().addParticle(smoke, this.getX(), this.getY(), this.getZ(), -motion.x * 0.08D, -motion.y * 0.08D, -motion.z * 0.08D);
            }
        } catch (Throwable ignored) {
        }
    }

    private void playFlightSounds() {
        if (!(this.level() instanceof ServerLevel serverLevel)
                || this.tickCount > MOTOR_BURN_TICKS
                || this.tickCount % 5 != 0) {
            return;
        }

        float pitch = Mth.clamp(1.35F - this.tickCount / (float) MOTOR_BURN_TICKS, 0.45F, 1.35F);
        SoundEvent flight = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("crusty_chunks", "rocketflight"));
        if (flight != null) {
            serverLevel.playSound(null, this.blockPosition(), flight, SoundSource.NEUTRAL, 15.0F, pitch);
        }
        if (this.tickCount % 10 == 0) {
            SoundEvent far = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("crusty_chunks", "rocketfar"));
            if (far != null) {
                serverLevel.playSound(null, this.blockPosition(), far, SoundSource.NEUTRAL, 40.0F, pitch);
            }
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        explode(true);
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        // Assemblies can launch while touching leaves, partial blocks, or their own
        // just-consumed structure. Let the projectile clear that tiny launch envelope
        // before block impacts become live.
        if (this.tickCount <= LAUNCH_COLLISION_GRACE_TICKS) return;
        super.onHitBlock(result);
        explode(true);
    }

    private void explode() {
        explode(false);
    }

    private void explode(boolean impact) {
        if (this.isRemoved()) return;
        Level level = this.level();
        if (!level.isClientSide) {
            if (impact && level instanceof ServerLevel serverLevel) {
                sendHitConfirmToController(serverLevel);
            }
            if (level instanceof ServerLevel serverLevel) {
                // Only ordnance impact/explosion should trigger the post-view TV static.
                TvMissileViewState.stopForMissile(serverLevel, this, true, true);
            } else {
                stopControllerView(true);
            }
            WariumExplosionCompat.large(level, this.getX(), this.getY(), this.getZ());
            discardLinkedCamera();
            this.discard();
        }
    }

    private void sendHitConfirmToController(ServerLevel level) {
        if (level == null || this.controllerUuid == null) return;
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(this.controllerUuid);
        if (player != null) {
            ModNetworking.sendToPlayer(player, new LaserDesignationHitConfirmS2CPacket());
        }
    }

    public void stopControllerView(boolean removeCamera) {
        if (stoppingView) return;
        stoppingView = true;
        if (this.level() instanceof ServerLevel serverLevel) {
            TvMissileViewState.stopForMissile(serverLevel, this, removeCamera, false);
        }
        stoppingView = false;
    }

    @Override
    public void selfDestruct() {
        explode();
    }

    private void discardLinkedCamera() {
        if (!(this.level() instanceof ServerLevel level)) return;
        if (this.cameraEntityId < 0) return;
        Entity camera = level.getEntity(this.cameraEntityId);
        if (camera != null) {
            camera.discard();
        }
        this.cameraEntityId = -1;
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!this.level().isClientSide && !this.isRemoved()) {
            stopControllerView(true);
        }
        super.remove(reason);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (this.controllerUuid != null) tag.putUUID(NBT_CONTROLLER, this.controllerUuid);
        tag.putInt(NBT_CAMERA_ID, this.cameraEntityId);
        tag.putFloat(NBT_DESIRED_YAW, this.desiredYaw);
        tag.putFloat(NBT_DESIRED_PITCH, this.desiredPitch);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID(NBT_CONTROLLER)) this.controllerUuid = tag.getUUID(NBT_CONTROLLER);
        this.cameraEntityId = tag.getInt(NBT_CAMERA_ID);
        this.desiredYaw = tag.getFloat(NBT_DESIRED_YAW);
        this.desiredPitch = tag.getFloat(NBT_DESIRED_PITCH);
    }

    public static TvOrdinanceMissileEntity launch(ServerLevel level, Vec3 spawnPos, Vec3 launchDirection, ServerPlayer controller) {
        return launch(level, spawnPos, launchDirection, controller, false);
    }

    public static TvOrdinanceMissileEntity launch(ServerLevel level, Vec3 spawnPos, Vec3 launchDirection,
                                                   ServerPlayer controller, boolean forceServerPoseCamera) {
        TvOrdinanceMissileEntity missile = new TvOrdinanceMissileEntity(ModEntities.TV_ORDINANCE_MISSILE.get(), level);
        missile.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        missile.setNoGravity(true);
        missile.pickup = Pickup.DISALLOWED;
        missile.setBaseDamage(8.0D);
        missile.setKnockback(2);

        Vec3 dir = withMinimumLaunchPitch(launchDirection);
        float yaw = yawFromVector(dir);
        float pitch = pitchFromVector(dir);
        missile.launchHoldDirection = dir;
        missile.setDesiredView(yaw, pitch);
        missile.setYRot(yaw);
        missile.setXRot(pitch);
        missile.yRotO = yaw;
        missile.xRotO = pitch;
        missile.setDeltaMovement(dir.scale(LAUNCH_SPEED));
        missile.hasImpulse = true;
        if (controller != null) {
            missile.setController(controller);
        }

        level.addFreshEntity(missile);

        TvMissileCameraEntity camera = new TvMissileCameraEntity(level, missile);
        camera.setLinkedMissileId(missile.getId());
        level.addFreshEntity(camera);
        missile.setCameraEntityId(camera.getId());

        playLaunchSounds(level, spawnPos);

        if (controller != null) {
            TvMissileViewState.start(controller, missile, camera, yaw, pitch, forceServerPoseCamera);
        }

        return missile;
    }

    private static void playLaunchSounds(ServerLevel level, Vec3 spawnPos) {
        SoundEvent launch = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("crusty_chunks", "heavylaunch"));
        if (launch == null) launch = SoundEvents.FIREWORK_ROCKET_LAUNCH;
        level.playSound(null, spawnPos.x, spawnPos.y, spawnPos.z, launch, SoundSource.NEUTRAL, 12.0F, 1.0F);
    }
}
