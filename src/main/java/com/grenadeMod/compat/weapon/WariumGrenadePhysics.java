package com.grenadeMod.compat.weapon;

import net.mcreator.crustychunks.entity.GrenadeProjectileEntity;
import net.mcreator.crustychunks.entity.IncendiaryGrenadeProjectileEntity;
import net.mcreator.crustychunks.entity.SmokeGrenadeProjectileEntity;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class WariumGrenadePhysics {
    // Grenades should settle after a short bounce and roll, not retain rubber-ball energy.
    private static final double FLOOR_RESTITUTION = 0.15D;
    private static final double WALL_RESTITUTION = 0.25D;
    private static final double CEILING_RESTITUTION = 0.10D;
    private static final double FLOOR_TANGENT_KEEP = 0.72D;
    private static final double WALL_TANGENT_KEEP = 0.60D;
    private static final double REST_SPEED_SQR = 0.0025D;
    private static final double ROLL_FRICTION = 0.78D;
    private static final double STOP_ROLL_SPEED_SQR = 0.0008D;

    private WariumGrenadePhysics() {}

    public static boolean bounceOnBlock(AbstractArrow grenade, BlockHitResult hit) {
        if (!isTimedWariumGrenade(grenade) || hit == null || grenade.isRemoved()) {
            return false;
        }

        Direction direction = hit.getDirection();
        Vec3 normal = Vec3.atLowerCornerOf(direction.getNormal());
        Vec3 motion = grenade.getDeltaMovement();
        double normalSpeed = motion.dot(normal);
        Vec3 normalMotion = normal.scale(normalSpeed);
        Vec3 tangentMotion = motion.subtract(normalMotion);

        boolean floor = direction == Direction.UP;
        double restitution = switch (direction) {
            case UP -> FLOOR_RESTITUTION;
            case DOWN -> CEILING_RESTITUTION;
            default -> WALL_RESTITUTION;
        };
        double tangentKeep = floor ? FLOOR_TANGENT_KEEP : WALL_TANGENT_KEEP;

        Vec3 bounced = normalSpeed < 0.0D
                ? tangentMotion.scale(tangentKeep).subtract(normalMotion.scale(restitution))
                : tangentMotion.scale(tangentKeep).add(normal.scale(0.025D));

        if (floor && bounced.horizontalDistanceSqr() > STOP_ROLL_SPEED_SQR && Math.abs(bounced.y) < 0.035D) {
            bounced = new Vec3(bounced.x, 0.035D, bounced.z);
        }

        if (bounced.lengthSqr() < REST_SPEED_SQR) {
            bounced = Vec3.ZERO;
        }

        double nudge = direction.getAxis().isVertical() ? 0.035D : 0.06D;
        Vec3 nudgedPosition = hit.getLocation().add(normal.scale(nudge));
        grenade.setPos(nudgedPosition);
        grenade.setDeltaMovement(bounced);
        grenade.setOnGround(false);
        grenade.hasImpulse = true;
        grenade.fallDistance = 0.0F;
        return true;
    }

    public static boolean applyRollingFriction(AbstractArrow grenade) {
        if (!isTimedWariumGrenade(grenade) || grenade.isRemoved()) {
            return false;
        }

        Vec3 motion = grenade.getDeltaMovement();
        if (motion.horizontalDistanceSqr() <= 0.0D || !isNearGround(grenade)) {
            return false;
        }

        double x = motion.x * ROLL_FRICTION;
        double z = motion.z * ROLL_FRICTION;
        if (x * x + z * z < STOP_ROLL_SPEED_SQR) {
            x = 0.0D;
            z = 0.0D;
        }

        double y = motion.y;
        if (y < 0.0D && y > -0.12D) {
            y *= 0.35D;
        }

        grenade.setDeltaMovement(x, y, z);
        grenade.hasImpulse = true;
        grenade.fallDistance = 0.0F;
        return true;
    }

    private static boolean isNearGround(AbstractArrow grenade) {
        return grenade.onGround()
                || !grenade.level().noCollision(grenade, grenade.getBoundingBox().move(0.0D, -0.055D, 0.0D));
    }

    private static boolean isTimedWariumGrenade(AbstractArrow projectile) {
        return projectile instanceof GrenadeProjectileEntity
                || projectile instanceof SmokeGrenadeProjectileEntity
                || projectile instanceof IncendiaryGrenadeProjectileEntity;
    }
}
