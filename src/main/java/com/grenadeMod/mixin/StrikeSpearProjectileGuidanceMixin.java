package com.grenadeMod.mixin;

import com.grenadeMod.compat.ModNetworking;
import com.grenadeMod.compat.WariumExplosionCompat;
import com.grenadeMod.compat.laserdesignator.LaserDesignation;
import com.grenadeMod.compat.laserdesignator.LaserDesignationHitConfirmS2CPacket;
import com.grenadeMod.compat.laserdesignator.LaserDesignationWeaponSupport;
import com.grenadeMod.compat.rscamera.RsCameraWeaponAimBridge;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.mcreator.crustychunks.entity.StrikeSpearProjectileEntity;
import net.mcreator.crustychunks.procedures.StrikeSpearFlightProcedure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Applies the Strike Ordinance top-attack profile only to Strike Spears that were
 * stamped with a live RS-camera paint at launch. Unpainted spears never enter this path.
 */
@Mixin(value = StrikeSpearProjectileEntity.class, remap = false)
public abstract class StrikeSpearProjectileGuidanceMixin {
    private static final int THRUSTER_DELAY_TICKS = 10;
    private static final int VERTICAL_CLIMB_TICKS = 36;
    private static final int MIN_CLIMB_TICKS = 70;
    private static final int FORCE_TERMINAL_TICKS = 155;
    private static final double APEX_HEIGHT = 210.0D;
    private static final double TERMINAL_MIN_ALTITUDE = 125.0D;
    private static final double TERMINAL_HORIZONTAL_RADIUS = 65.0D;
    private static final double CLIMB_SPEED = 2.45D;
    private static final double CRUISE_SPEED = 3.05D;
    private static final double TERMINAL_SPEED = 4.35D;
    private static final double TERMINAL_DETONATE_RADIUS = 15.0D;
    private static final double TOP_ATTACK_TURN_DEG = 42.0D;
    private static final double TOP_ATTACK_STEER = 0.86D;
    private static final int LOST_TARGET_CLIMB_TICKS = 100;
    private static final double LOST_TARGET_CLIMB_SPEED = 3.25D;

    private static final String NBT_TERMINAL = "WT_LaserTerminalDive";
    private static final String NBT_LOST_CLIMB = "WT_StrikeLostTargetClimb";
    private static final String NBT_LOST_CLIMB_TICKS = "WT_StrikeLostTargetClimbTicks";
    private static Method stockBlockHitMethod;

    /**
     * Warium calls its native laser-pursuit procedure from the projectile tick.
     * Resolve camera paint from the launcher's exact LX/LY/LZ metadata first, and
     * completely replace native guidance once the missile is camera-painted.
     */
    @Redirect(
            method = "m_8119_()V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/mcreator/crustychunks/procedures/StrikeSpearFlightProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V"
            ),
            remap = false
    )
    private void wariumtactics$replaceNativePaintedFlight(
            LevelAccessor world, double x, double y, double z, Entity source) {
        StrikeSpearProjectileEntity self = (StrikeSpearProjectileEntity) (Object) this;
        if (self.level() instanceof ServerLevel level) {
            RsCameraWeaponAimBridge.initializePaintedStrikeSpearFromLauncher(level, self);
        }

        if (!self.getPersistentData().getBoolean(LaserDesignationWeaponSupport.NBT_TOP_ATTACK)) {
            StrikeSpearFlightProcedure.execute(world, x, y, z, source);
        }
    }

    @Inject(method = "m_8119_()V", at = @At("TAIL"), remap = false)
    private void wariumtactics$cameraPaintTopAttack(CallbackInfo ci) {
        StrikeSpearProjectileEntity self = (StrikeSpearProjectileEntity) (Object) this;
        Level rawLevel = self.level();
        if (rawLevel.isClientSide || self.isRemoved() || !(rawLevel instanceof ServerLevel level)) return;

        var tag = self.getPersistentData();
        if (!tag.getBoolean(LaserDesignationWeaponSupport.NBT_TOP_ATTACK)) return;

        if (tag.getBoolean(NBT_LOST_CLIMB)) {
            lostTargetClimbTick(self, level);
            return;
        }

        Vec3 target = new Vec3(
                tag.getDouble(LaserDesignationWeaponSupport.NBT_TARGET_X),
                tag.getDouble(LaserDesignationWeaponSupport.NBT_TARGET_Y),
                tag.getDouble(LaserDesignationWeaponSupport.NBT_TARGET_Z));
        long shipId = tag.contains(LaserDesignationWeaponSupport.NBT_TARGET_SHIP)
                ? tag.getLong(LaserDesignationWeaponSupport.NBT_TARGET_SHIP)
                : Long.MIN_VALUE;
        UUID designatorId = tag.hasUUID(LaserDesignationWeaponSupport.NBT_DESIGNATOR)
                ? tag.getUUID(LaserDesignationWeaponSupport.NBT_DESIGNATOR)
                : null;
        int frequency = tag.contains(LaserDesignationWeaponSupport.NBT_FREQUENCY)
                ? tag.getInt(LaserDesignationWeaponSupport.NBT_FREQUENCY)
                : 0;

        LaserDesignation live = LaserDesignationWeaponSupport.findLiveDesignation(
                level, shipId, designatorId, frequency);
        if (live == null || live.targetPosition() == null) {
            tag.putBoolean(NBT_LOST_CLIMB, true);
            tag.putInt(NBT_LOST_CLIMB_TICKS, 0);
            lostTargetClimbTick(self, level);
            return;
        }
        target = live.targetPosition();
        tag.putDouble(LaserDesignationWeaponSupport.NBT_TARGET_X, target.x);
        tag.putDouble(LaserDesignationWeaponSupport.NBT_TARGET_Y, target.y);
        tag.putDouble(LaserDesignationWeaponSupport.NBT_TARGET_Z, target.z);

        int age = self.tickCount;
        self.setNoGravity(true);
        if (age < THRUSTER_DELAY_TICKS) {
            self.hasImpulse = true;
            return;
        }

        Vec3 position = self.position();
        Vec3 velocity = self.getDeltaMovement();
        double horizontalToTarget = horizontalDistance(position, target);
        double altitudeAboveTarget = position.y - target.y;
        boolean terminal = tag.getBoolean(NBT_TERMINAL);

        if (!terminal) {
            boolean highEnough = age >= MIN_CLIMB_TICKS && altitudeAboveTarget >= TERMINAL_MIN_ALTITUDE;
            boolean overTargetColumn = horizontalToTarget <= TERMINAL_HORIZONTAL_RADIUS;
            if ((highEnough && overTargetColumn) || age >= FORCE_TERMINAL_TICKS) {
                terminal = true;
                tag.putBoolean(NBT_TERMINAL, true);
                tag.putBoolean(LaserDesignationWeaponSupport.NBT_APEX_REACHED, true);
            }
        }

        Vec3 desiredDirection;
        double commandedSpeed;
        if (terminal) {
            Vec3 terminalAim = target.add(0.0D, -2.0D, 0.0D);
            desiredDirection = safeDirection(
                    terminalAim.subtract(position), new Vec3(0.0D, -1.0D, 0.0D));
            commandedSpeed = Math.max(Math.max(velocity.length(), TERMINAL_SPEED), 3.25D);
            Vec3 newVelocity = desiredDirection.scale(commandedSpeed);
            if (willCrossTarget(position, newVelocity, target)) {
                detonateStock(self, level, target, true);
                return;
            }
            applyVelocityAndRotation(self, newVelocity);
            return;
        }

        if (age < VERTICAL_CLIMB_TICKS) {
            Vec3 lateral = new Vec3(target.x - position.x, 0.0D, target.z - position.z);
            if (lateral.lengthSqr() > 1.0E-6D) {
                lateral = lateral.normalize().scale(0.18D);
            }
            desiredDirection = safeDirection(
                    new Vec3(lateral.x, 1.0D, lateral.z), new Vec3(0.0D, 1.0D, 0.0D));
            commandedSpeed = Math.max(velocity.length(), CLIMB_SPEED);
        } else {
            Vec3 overheadPoint = target.add(0.0D, APEX_HEIGHT, 0.0D);
            desiredDirection = safeDirection(
                    overheadPoint.subtract(position), new Vec3(0.0D, 1.0D, 0.0D));
            commandedSpeed = Math.max(velocity.length(), CRUISE_SPEED);
        }

        Vec3 currentDirection = velocity.lengthSqr() > 1.0E-6D
                ? velocity.normalize()
                : desiredDirection;
        double angle = Math.acos(Mth.clamp(currentDirection.dot(desiredDirection), -1.0D, 1.0D));
        Vec3 newVelocity;
        if (angle < 1.0E-4D) {
            newVelocity = desiredDirection.scale(commandedSpeed);
        } else {
            double step = Math.min(angle, Math.toRadians(TOP_ATTACK_TURN_DEG));
            Vec3 axis = currentDirection.cross(desiredDirection);
            Vec3 turned = axis.lengthSqr() < 1.0E-8D
                    ? currentDirection.lerp(desiredDirection, TOP_ATTACK_STEER).normalize()
                    : rodriguesRotate(currentDirection, axis.normalize(), step).normalize();
            newVelocity = velocity.lerp(turned.scale(commandedSpeed), TOP_ATTACK_STEER);
        }

        if (willCrossTarget(position, newVelocity, target)) {
            detonateStock(self, level, target, true);
            return;
        }
        applyVelocityAndRotation(self, newVelocity);
    }

    private static void lostTargetClimbTick(StrikeSpearProjectileEntity self, ServerLevel level) {
        var tag = self.getPersistentData();
        int elapsed = tag.getInt(NBT_LOST_CLIMB_TICKS) + 1;
        tag.putInt(NBT_LOST_CLIMB_TICKS, elapsed);
        self.setNoGravity(true);
        applyVelocityAndRotation(self, new Vec3(0.0D, LOST_TARGET_CLIMB_SPEED, 0.0D));
        if (elapsed >= LOST_TARGET_CLIMB_TICKS) {
            detonateStock(self, level, self.position(), false);
        }
    }

    private static void detonateStock(StrikeSpearProjectileEntity self, ServerLevel level,
                                      Vec3 point, boolean confirmHit) {
        if (self == null || self.isRemoved() || point == null) return;
        self.setPos(point.x, point.y, point.z);
        if (confirmHit) sendHitConfirm(self, level);

        try {
            if (stockBlockHitMethod == null) {
                stockBlockHitMethod = StrikeSpearProjectileEntity.class.getMethod(
                        "m_8060_", BlockHitResult.class);
                stockBlockHitMethod.setAccessible(true);
            }
            BlockHitResult hit = new BlockHitResult(
                    point, Direction.UP, BlockPos.containing(point), false);
            stockBlockHitMethod.invoke(self, hit);
        } catch (Throwable ignored) {
            WariumExplosionCompat.large(level, point.x, point.y, point.z);
            self.discard();
        }
    }

    private static void sendHitConfirm(StrikeSpearProjectileEntity self, ServerLevel level) {
        var tag = self.getPersistentData();
        if (!tag.hasUUID("WT_Controller")) return;
        ServerPlayer controller = level.getServer().getPlayerList().getPlayer(tag.getUUID("WT_Controller"));
        if (controller != null) {
            ModNetworking.sendToPlayer(controller, new LaserDesignationHitConfirmS2CPacket());
        }
    }

    private static Vec3 safeDirection(Vec3 vector, Vec3 fallback) {
        if (vector == null || vector.lengthSqr() < 1.0E-8D) return fallback.normalize();
        return vector.normalize();
    }

    private static double horizontalDistance(Vec3 a, Vec3 b) {
        double dx = a.x - b.x;
        double dz = a.z - b.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static boolean willCrossTarget(Vec3 position, Vec3 velocity, Vec3 target) {
        double radiusSquared = TERMINAL_DETONATE_RADIUS * TERMINAL_DETONATE_RADIUS;
        if (position.distanceToSqr(target) <= radiusSquared) return true;
        Vec3 next = position.add(velocity);
        Vec3 segment = next.subtract(position);
        double segmentLengthSquared = segment.lengthSqr();
        if (segmentLengthSquared < 1.0E-8D) return target.distanceToSqr(position) <= radiusSquared;
        double t = Mth.clamp(
                target.subtract(position).dot(segment) / segmentLengthSquared, 0.0D, 1.0D);
        Vec3 closest = position.add(segment.scale(t));
        return target.distanceToSqr(closest) <= radiusSquared;
    }

    private static Vec3 rodriguesRotate(Vec3 vector, Vec3 axis, double theta) {
        double cos = Math.cos(theta);
        double sin = Math.sin(theta);
        return vector.scale(cos)
                .add(axis.cross(vector).scale(sin))
                .add(axis.scale(axis.dot(vector) * (1.0D - cos)));
    }

    private static void applyVelocityAndRotation(StrikeSpearProjectileEntity self, Vec3 velocity) {
        self.setDeltaMovement(velocity);
        self.hasImpulse = true;
        if (velocity.lengthSqr() < 1.0E-8D) return;
        Vec3 direction = velocity.normalize();
        self.setYRot((float) (Mth.atan2(direction.x, direction.z) * (180.0F / Math.PI)));
        self.setXRot((float) (Mth.atan2(direction.y, direction.horizontalDistance()) * (180.0F / Math.PI)));
    }
}
