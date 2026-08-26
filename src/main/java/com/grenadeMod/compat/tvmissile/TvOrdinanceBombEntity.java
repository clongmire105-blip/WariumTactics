package com.grenadeMod.compat.tvmissile;

import com.grenadeMod.ModEntities;
import com.grenadeMod.compat.WariumExplosionCompat;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import net.minecraftforge.registries.ForgeRegistries;
import rbasamoyai.ritchiesprojectilelib.RitchiesProjectileLib;

import java.util.Optional;
import java.util.UUID;

/**
 * TV-guided glide bomb variant. It reuses the TV missile camera/control path,
 * but uses a gravity/lift/drag glide model instead of rocket thrust.
 */
public class TvOrdinanceBombEntity extends AbstractArrow implements ItemSupplier, TvGuidedOrdnanceEntity {
    private static final double STALLED_DROP_SPEED = 0.08D;
    public static final int SELF_DESTRUCT_TICKS = 800; // 40 seconds at 20 TPS
    public static final int LAUNCH_COLLISION_GRACE_TICKS = 6;

    // Vanilla-style elytra tuning. These are intentionally kept close to Minecraft's
    // fall-flying constants instead of the previous custom lift/drag model. AbstractArrow
    // applies its own ~0.99 air drag inside super.tick(), so the pre-super drag values
    // are chosen to end up close to vanilla elytra's final 0.99 / 0.98 drag.
    public static final double MAX_GLIDE_SPEED = 4.25D;
    public static final double ELYTRA_GRAVITY_PER_TICK = 0.080D;
    public static final double ELYTRA_LEVEL_LIFT_PER_TICK = 0.045D;
    public static final double ELYTRA_DIVE_FORWARD_CONVERSION = 0.100D;
    public static final double ELYTRA_CLIMB_CONVERSION = 0.012D;
    public static final double ELYTRA_CLIMB_VERTICAL_MULTIPLIER = 1.50D;
    public static final double ELYTRA_HORIZONTAL_ALIGNMENT = 0.060D;
    public static final double PRE_SUPER_HORIZONTAL_DRAG = 1.000D;
    public static final double PRE_SUPER_VERTICAL_DRAG = 0.9899D;

    // The bomb remains glider-controlled, but it has deliberately limited control authority.
    // Minecraft pitch is negative when the nose is up.
    public static final float MIN_GLIDE_PITCH_DEGREES = -32.0F;
    public static final float MAX_GLIDE_PITCH_DEGREES = 82.0F;
    public static final float MAX_YAW_TURN_PER_TICK = 3.25F;
    public static final float MAX_PITCH_UP_TURN_PER_TICK = 0.80F;
    public static final float MAX_PITCH_DOWN_TURN_PER_TICK = 2.60F;

    public static final int CHUNKLOAD_INTERVAL_TICKS = 3;
    public static final int CHUNKLOAD_RADIUS_CHUNKS = 1;
    public static final int CHUNKLOAD_LOOKAHEAD_TICKS = 5;

    private static final String NBT_CONTROLLER = "WT_TV_Controller";
    private static final String NBT_CAMERA_ID = "WT_TV_CameraId";
    private static final String NBT_DESIRED_YAW = "WT_TV_DesiredYaw";
    private static final String NBT_DESIRED_PITCH = "WT_TV_DesiredPitch";
    private static final String NBT_GLIDE_YAW = "WT_TV_GlideYaw";
    private static final String NBT_GLIDE_PITCH = "WT_TV_GlidePitch";

    private UUID controllerUuid;
    private int cameraEntityId = -1;
    private float desiredYaw;
    private float desiredPitch;
    private float glideYaw;
    private float glidePitch;
    private boolean glideAttitudeInitialized;
    private boolean stoppingView;

    public TvOrdinanceBombEntity(EntityType<? extends TvOrdinanceBombEntity> type, Level level) {
        super(type, level);
        this.pickup = Pickup.DISALLOWED;
        this.setNoGravity(true);
    }

    public TvOrdinanceBombEntity(EntityType<? extends TvOrdinanceBombEntity> type, LivingEntity shooter, Level level) {
        super(type, shooter, level);
        this.pickup = Pickup.DISALLOWED;
        this.setNoGravity(true);
    }

    public TvOrdinanceBombEntity(EntityType<? extends TvOrdinanceBombEntity> type, double x, double y, double z, Level level) {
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

    @Override
    public Optional<UUID> getControllerUuid() {
        return Optional.ofNullable(this.controllerUuid);
    }

    @Override
    public int getCameraEntityId() {
        return this.cameraEntityId;
    }

    @Override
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

    @Override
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

    @Override
    public void setDesiredView(float yaw, float pitch) {
        this.desiredYaw = Mth.wrapDegrees(yaw);
        this.desiredPitch = Mth.clamp(pitch, -89.0F, 89.0F);
        this.getPersistentData().putFloat(NBT_DESIRED_YAW, this.desiredYaw);
        this.getPersistentData().putFloat(NBT_DESIRED_PITCH, this.desiredPitch);
    }

    @Override
    public void tick() {
        this.setNoGravity(true);

        if (!this.level().isClientSide) {
            queueTvBombChunkloads();
            applyTvGlideGuidance();
        }

        super.tick();
        updateRotationFromGlideAttitude();
        if (!this.level().isClientSide) {
            sendCameraPoseToController();
        }

        if (!this.level().isClientSide) {
            if (this.tickCount >= SELF_DESTRUCT_TICKS
                    || this.tickCount > LAUNCH_COLLISION_GRACE_TICKS && this.isInWall()) {
                explode();
            }
        }
    }

    private void queueTvBombChunkloads() {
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
        // The TV bomb camera is mounted to the bomb nose, not to the drift vector.
        // Use the attitude so pitch/yaw inputs are visible immediately like elytra flight.
        Vec3 look = Vec3.directionFromRotation(this.getXRot(), this.getYRot());
        if (look.lengthSqr() < 1.0E-6D) {
            look = motion;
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
        TvMissileViewState.sendPoseToController(serverLevel, this, this.cameraEntityId, cameraPos, this.getYRot(), this.getXRot(), remainingFuelPercent());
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

    private void applyTvGlideGuidance() {
        Vec3 currentMotion = this.getDeltaMovement();
        if (!isFinite(currentMotion) || currentMotion.lengthSqr() <= 1.0E-8D) {
            currentMotion = stalledDropVelocity();
        }

        ensureGlideAttitudeInitialized(currentMotion);

        // Keep the glider responsive without allowing instantaneous elytra-style turns.
        // Pulling up is intentionally the most constrained input.
        this.glideYaw = approachDegrees(this.glideYaw, this.desiredYaw, MAX_YAW_TURN_PER_TICK);
        float targetPitch = Mth.clamp(this.desiredPitch, MIN_GLIDE_PITCH_DEGREES, MAX_GLIDE_PITCH_DEGREES);
        float pitchStep = targetPitch < this.glidePitch
                ? MAX_PITCH_UP_TURN_PER_TICK
                : MAX_PITCH_DOWN_TURN_PER_TICK;
        this.glidePitch = approachDegrees(this.glidePitch, targetPitch, pitchStep);

        Vec3 look = Vec3.directionFromRotation(this.glidePitch, this.glideYaw).normalize();
        Vec3 nextVelocity = applyVanillaElytraFlight(currentMotion, look, this.glidePitch);

        double speed = nextVelocity.length();
        if (speed > MAX_GLIDE_SPEED) {
            nextVelocity = nextVelocity.normalize().scale(MAX_GLIDE_SPEED);
        }

        if (!isFinite(nextVelocity) || nextVelocity.lengthSqr() <= 1.0E-8D) {
            nextVelocity = stalledDropVelocity();
        }

        this.setDeltaMovement(nextVelocity);
        this.setYRot(this.glideYaw);
        this.setXRot(this.glidePitch);
        this.yRotO = this.glideYaw;
        this.xRotO = this.glidePitch;
    }

    private void ensureGlideAttitudeInitialized(Vec3 currentMotion) {
        if (this.glideAttitudeInitialized) return;
        float yaw = currentMotion.lengthSqr() > 1.0E-8D ? yawFromVector(currentMotion) : this.getYRot();
        float pitch = currentMotion.lengthSqr() > 1.0E-8D ? pitchFromVector(currentMotion) : this.getXRot();
        this.glideYaw = Mth.wrapDegrees(yaw);
        this.glidePitch = Mth.clamp(pitch, MIN_GLIDE_PITCH_DEGREES, MAX_GLIDE_PITCH_DEGREES);
        this.desiredYaw = this.glideYaw;
        this.desiredPitch = this.glidePitch;
        this.glideAttitudeInitialized = true;
    }

    /**
     * Vanilla-style elytra flight using the bomb nose as the look vector. This is
     * intentionally very close to LivingEntity's fall-flying velocity update: gravity
     * is always active, looking down turns descent into speed, looking up trades
     * horizontal speed into lift, and horizontal velocity is pulled toward the look
     * vector. This replaces the earlier custom glide/lift approximation.
     */
    private static Vec3 applyVanillaElytraFlight(Vec3 velocity, Vec3 look, float pitchDegrees) {
        if (!isFinite(velocity)) velocity = Vec3.ZERO;
        if (!isFinite(look) || look.lengthSqr() <= 1.0E-8D) look = new Vec3(0.0D, 0.0D, 1.0D);
        look = look.normalize();

        double lookHoriz = Math.sqrt(look.x * look.x + look.z * look.z);
        double motionHoriz = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
        double lookLength = look.length();

        float pitchRadians = pitchDegrees * ((float) Math.PI / 180.0F);
        double pitchCos = Math.cos(pitchRadians);
        pitchCos = pitchCos * pitchCos * Math.min(1.0D, lookLength / 0.4D);

        // Same baseline behavior as elytra: gravity plus level-flight lift.
        velocity = velocity.add(0.0D, -ELYTRA_GRAVITY_PER_TICK + pitchCos * ELYTRA_LEVEL_LIFT_PER_TICK, 0.0D);

        // Falling while looking along a horizontal component converts some descent
        // into forward speed, like a real elytra dive/recovery.
        if (velocity.y < 0.0D && lookHoriz > 1.0E-6D) {
            double dive = velocity.y * -ELYTRA_DIVE_FORWARD_CONVERSION * pitchCos;
            velocity = velocity.add(look.x * dive / lookHoriz, dive, look.z * dive / lookHoriz);
            motionHoriz = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
        }

        // Looking up trades horizontal speed for vertical lift. In Minecraft xRot,
        // negative pitch is looking up. This permits elytra-like pull-ups but naturally
        // bleeds energy because forward speed is reduced.
        if (pitchRadians < 0.0F && lookHoriz > 1.0E-6D) {
            double climb = motionHoriz * (double) (-Mth.sin(pitchRadians)) * ELYTRA_CLIMB_CONVERSION;
            velocity = velocity.add(
                    -look.x * climb / lookHoriz,
                    climb * ELYTRA_CLIMB_VERTICAL_MULTIPLIER,
                    -look.z * climb / lookHoriz
            );
            motionHoriz = Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
        }

        // Pull horizontal motion toward the look vector, giving the same yaw authority
        // style as elytra flight instead of stiff projectile steering.
        if (lookHoriz > 1.0E-6D) {
            velocity = velocity.add(
                    (look.x / lookHoriz * motionHoriz - velocity.x) * ELYTRA_HORIZONTAL_ALIGNMENT,
                    0.0D,
                    (look.z / lookHoriz * motionHoriz - velocity.z) * ELYTRA_HORIZONTAL_ALIGNMENT
            );
        }

        // Pre-compensate for AbstractArrow's own air drag in super.tick() so the final
        // result remains close to vanilla elytra's 0.99 horizontal / 0.98 vertical drag.
        velocity = new Vec3(
                velocity.x * PRE_SUPER_HORIZONTAL_DRAG,
                velocity.y * PRE_SUPER_VERTICAL_DRAG,
                velocity.z * PRE_SUPER_HORIZONTAL_DRAG
        );
        return velocity;
    }

    private ServerPlayer getControllingPlayer() {
        if (!(this.level() instanceof ServerLevel serverLevel) || this.controllerUuid == null) return null;
        Player player = serverLevel.getPlayerByUUID(this.controllerUuid);
        return player instanceof ServerPlayer serverPlayer ? serverPlayer : null;
    }

    private void updateRotationFromGlideAttitude() {
        if (!this.glideAttitudeInitialized) {
            Vec3 motion = this.getDeltaMovement();
            if (motion.lengthSqr() > 1.0E-6D) {
                this.glideYaw = yawFromVector(motion);
                this.glidePitch = Mth.clamp(pitchFromVector(motion), MIN_GLIDE_PITCH_DEGREES, MAX_GLIDE_PITCH_DEGREES);
                this.glideAttitudeInitialized = true;
            }
        }
        this.yRotO = this.getYRot();
        this.xRotO = this.getXRot();
        this.setYRot(this.glideYaw);
        this.setXRot(this.glidePitch);
    }

    private static float yawFromVector(Vec3 v) {
        return (float) (Mth.atan2(-v.x, v.z) * (180.0D / Math.PI));
    }

    private static float pitchFromVector(Vec3 v) {
        double horiz = Math.sqrt(v.x * v.x + v.z * v.z);
        return (float) (Mth.atan2(-v.y, horiz) * (180.0D / Math.PI));
    }

    private static boolean isFinite(Vec3 v) {
        return v != null && Double.isFinite(v.x) && Double.isFinite(v.y) && Double.isFinite(v.z);
    }

    private int remainingFuelPercent() {
        int remainingTicks = Math.max(0, SELF_DESTRUCT_TICKS - this.tickCount);
        return Mth.clamp((int) Math.ceil(remainingTicks * 100.0D / SELF_DESTRUCT_TICKS), 0, 100);
    }

    private static float approachDegrees(float current, float target, float maxStep) {
        float delta = Mth.wrapDegrees(target - current);
        if (delta > maxStep) delta = maxStep;
        if (delta < -maxStep) delta = -maxStep;
        return Mth.wrapDegrees(current + delta);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        explode();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        if (this.tickCount <= LAUNCH_COLLISION_GRACE_TICKS) return;
        super.onHitBlock(result);
        explode();
    }

    private void explode() {
        if (this.isRemoved()) return;
        Level level = this.level();
        if (!level.isClientSide) {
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

    @Override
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
        tag.putFloat(NBT_GLIDE_YAW, this.glideYaw);
        tag.putFloat(NBT_GLIDE_PITCH, this.glidePitch);
        tag.putBoolean("WT_TV_GlideAttitudeInitialized", this.glideAttitudeInitialized);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID(NBT_CONTROLLER)) this.controllerUuid = tag.getUUID(NBT_CONTROLLER);
        this.cameraEntityId = tag.getInt(NBT_CAMERA_ID);
        this.desiredYaw = tag.getFloat(NBT_DESIRED_YAW);
        this.desiredPitch = tag.getFloat(NBT_DESIRED_PITCH);
        if (tag.contains(NBT_GLIDE_YAW)) this.glideYaw = tag.getFloat(NBT_GLIDE_YAW);
        if (tag.contains(NBT_GLIDE_PITCH)) this.glidePitch = tag.getFloat(NBT_GLIDE_PITCH);
        this.glideAttitudeInitialized = tag.getBoolean("WT_TV_GlideAttitudeInitialized");
    }

    private static Vec3 initialGlideDirection(Vec3 launchDirection, ServerPlayer controller) {
        Vec3 dir = launchDirection;
        if (!isFinite(dir) || dir.lengthSqr() <= 1.0E-8D) {
            dir = Vec3.ZERO;
        }

        // If the bomb rack/core is facing mostly down, use the controller's horizontal look direction as the glide heading.
        // This makes vertically dropped TV bombs behave like glide bombs instead of lawn darts.
        Vec3 horizontal = new Vec3(dir.x, 0.0D, dir.z);
        if (horizontal.lengthSqr() < 0.05D && controller != null) {
            Vec3 look = controller.getLookAngle();
            horizontal = new Vec3(look.x, 0.0D, look.z);
        }
        if (horizontal.lengthSqr() < 0.05D) {
            horizontal = new Vec3(0.0D, 0.0D, 1.0D);
        }

        Vec3 glide = horizontal.normalize().add(0.0D, -0.08D, 0.0D);
        return glide.normalize();
    }

    private static Vec3 initialReleaseVelocity(Vec3 launchDirection) {
        return stalledDropVelocity();
    }

    private static Vec3 stalledDropVelocity() {
        return new Vec3(0.0D, -STALLED_DROP_SPEED, 0.0D);
    }

    public static TvOrdinanceBombEntity launch(ServerLevel level, Vec3 spawnPos, Vec3 launchDirection, ServerPlayer controller) {
        return launch(level, spawnPos, launchDirection, controller, false);
    }

    public static TvOrdinanceBombEntity launch(ServerLevel level, Vec3 spawnPos, Vec3 launchDirection,
                                                ServerPlayer controller, boolean forceServerPoseCamera) {
        TvOrdinanceBombEntity bomb = new TvOrdinanceBombEntity(ModEntities.TV_ORDINANCE_BOMB.get(), level);
        bomb.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        bomb.setNoGravity(true);
        bomb.pickup = Pickup.DISALLOWED;
        bomb.setBaseDamage(10.0D);
        bomb.setKnockback(2);

        Vec3 glideDirection = initialGlideDirection(launchDirection, controller);
        Vec3 initialVelocity = initialReleaseVelocity(launchDirection);
        float yaw = yawFromVector(glideDirection);
        float pitch = pitchFromVector(glideDirection);
        bomb.setDesiredView(yaw, pitch);
        bomb.glideYaw = yaw;
        bomb.glidePitch = Mth.clamp(pitch, MIN_GLIDE_PITCH_DEGREES, MAX_GLIDE_PITCH_DEGREES);
        bomb.glideAttitudeInitialized = true;
        bomb.setYRot(bomb.glideYaw);
        bomb.setXRot(bomb.glidePitch);
        bomb.setDeltaMovement(initialVelocity);
        bomb.hasImpulse = true;
        if (controller != null) {
            bomb.setController(controller);
        }

        level.addFreshEntity(bomb);

        TvMissileCameraEntity camera = new TvMissileCameraEntity(level, bomb);
        camera.setLinkedMissileId(bomb.getId());
        level.addFreshEntity(camera);
        bomb.setCameraEntityId(camera.getId());

        playDropSound(level, spawnPos);

        if (controller != null) {
            TvMissileViewState.start(controller, bomb, camera, yaw, pitch, forceServerPoseCamera);
        }

        return bomb;
    }

    private static void playDropSound(ServerLevel level, Vec3 spawnPos) {
        // Match Warium's nose-warhead ordinance bomb activation sound exactly.
        SoundEvent drop = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation("crusty_chunks", "dryfire"));
        if (drop == null) drop = SoundEvents.LEVER_CLICK;
        level.playSound(null, spawnPos.x, spawnPos.y, spawnPos.z, drop, SoundSource.NEUTRAL,
                2.0F, Mth.nextFloat(level.getRandom(), 0.17F, 0.19F));
    }
}
