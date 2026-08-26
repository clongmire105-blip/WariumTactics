package com.grenadeMod.compat.weapon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

public final class BattleCannonMuzzleBrakeParticles {

    private static final ResourceLocation TYPE_1_BRAKE = new ResourceLocation("crusty_chunks", "type_1_bc_muzzle_brake");
    private static final ResourceLocation TYPE_2_BRAKE = new ResourceLocation("crusty_chunks", "type_2_bc_muzzle_brake");
    private static final ResourceLocation BATTLE_CANNON_BREECH = new ResourceLocation("crusty_chunks", "battle_cannon_breech");
    private static final TagKey<Block> BATTLE_CANNON_BARREL = BlockTags.create(new ResourceLocation("crusty_chunks", "bcbarrel"));

    private BattleCannonMuzzleBrakeParticles() {}

    public static boolean redirectParticle(LevelAccessor level,
                                           ParticleOptions particle,
                                           double x,
                                           double y,
                                           double z,
                                           double velocityX,
                                           double velocityY,
                                           double velocityZ) {
        BrakeMatch brake = findBrake(level, x, y, z);
        if (brake == null) {
            return false;
        }

        RandomSource random = RandomSource.create();
        Direction side = random.nextBoolean() ? brake.facing.getClockWise() : brake.facing.getCounterClockWise();
        spawnSideVent(level, particle, brake, side, velocityY, random);
        return true;
    }

    public static boolean hasRedirectTarget(LevelAccessor level, double x, double y, double z) {
        return findBrake(level, x, y, z) != null;
    }

    public static boolean redirectBurst(LevelAccessor level,
                                        ParticleOptions particle,
                                        double x,
                                        double y,
                                        double z,
                                        Vec3 motion,
                                        int stockCount) {
        BrakeMatch brake = findBrake(level, x, y, z);
        if (brake == null) {
            return false;
        }

        RandomSource random = RandomSource.create();
        Direction right = brake.facing.getClockWise();
        Direction left = brake.facing.getCounterClockWise();
        int count = stockCount + (brake.type2 ? 20 : 14);

        for (int i = 0; i < count; i++) {
            Direction side = (i & 1) == 0 ? right : left;
            spawnSideVent(level, particle, brake, side, motion.y, random);
        }
        return true;
    }

    private static BrakeMatch findBrake(LevelAccessor level, double x, double y, double z) {
        BlockPos origin = BlockPos.containing(x, y, z);
        Vec3 particleOrigin = new Vec3(x, y, z);
        BrakeMatch best = null;
        double bestScore = Double.MAX_VALUE;

        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -5; dx <= 5; dx++) {
                for (int dz = -5; dz <= 5; dz++) {
                    BlockPos pos = origin.offset(dx, dy, dz);
                    BlockState state = level.getBlockState(pos);
                    BrakeKind kind = brakeKind(state);
                    if (kind == BrakeKind.NONE) {
                        continue;
                    }

                    Direction facing = getFacing(state);
                    if (facing == null || facing.getAxis().isVertical()) {
                        continue;
                    }

                    Direction muzzleFacing = inferMuzzleFacing(level, pos, facing);
                    if (muzzleFacing == null) {
                        continue;
                    }

                    Vec3 fromBrake = particleOrigin.subtract(Vec3.atCenterOf(pos));
                    Vec3 forward = Vec3.atLowerCornerOf(muzzleFacing.getNormal());
                    double forwardDistance = fromBrake.dot(forward);
                    if (forwardDistance < -0.35D || forwardDistance > 5.25D) {
                        continue;
                    }

                    double score = particleOrigin.distanceToSqr(Vec3.atCenterOf(pos.relative(muzzleFacing)));
                    if (score < bestScore) {
                        bestScore = score;
                        best = new BrakeMatch(pos, muzzleFacing, kind == BrakeKind.TYPE_2);
                    }
                }
            }
        }

        return best;
    }

    private static Direction inferMuzzleFacing(LevelAccessor level, BlockPos pos, Direction stateFacing) {
        Direction direct = terminalMuzzleFacing(level, pos, stateFacing);
        if (direct != null) {
            return direct;
        }

        Direction reversed = terminalMuzzleFacing(level, pos, stateFacing.getOpposite());
        if (reversed != null) {
            return reversed;
        }

        Direction connectedSide = null;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (isBattleCannonConnection(level.getBlockState(pos.relative(direction)))) {
                if (connectedSide != null) {
                    return null;
                }
                connectedSide = direction;
            }
        }

        return connectedSide == null ? null : connectedSide.getOpposite();
    }

    private static Direction terminalMuzzleFacing(LevelAccessor level, BlockPos pos, Direction muzzleFacing) {
        if (isBattleCannonConnection(level.getBlockState(pos.relative(muzzleFacing)))) {
            return null;
        }

        return isBattleCannonConnection(level.getBlockState(pos.relative(muzzleFacing.getOpposite())))
                ? muzzleFacing
                : null;
    }

    private static boolean isBattleCannonConnection(BlockState state) {
        return state.is(BATTLE_CANNON_BARREL) || hasId(state, BATTLE_CANNON_BREECH);
    }

    private static void spawnSideVent(LevelAccessor level,
                                      ParticleOptions particle,
                                      BrakeMatch brake,
                                      Direction side,
                                      double originalVelocityY,
                                      RandomSource random) {
        Direction back = brake.facing.getOpposite();

        double sideOffset = brake.type2
                ? randomBetween(random, 1.55D, 2.75D)
                : randomBetween(random, 1.35D, 2.35D);
        double forwardOffset = brake.type2
                ? randomBetween(random, -0.55D, 0.08D)
                : randomBetween(random, -0.45D, 0.02D);
        double verticalOffset = brake.type2
                ? randomBetween(random, 0.50D, 0.78D)
                : randomBetween(random, 0.50D, 0.70D);

        double px = brake.pos.getX() + 0.5D
                + side.getStepX() * sideOffset
                + brake.facing.getStepX() * forwardOffset
                + randomBetween(random, -0.08D, 0.08D);
        double py = brake.pos.getY() + verticalOffset;
        double pz = brake.pos.getZ() + 0.5D
                + side.getStepZ() * sideOffset
                + brake.facing.getStepZ() * forwardOffset
                + randomBetween(random, -0.08D, 0.08D);

        double sideSpeed = randomBetween(random, brake.type2 ? 5.5D : 4.5D, brake.type2 ? 8.0D : 6.5D);
        double backSpeed = randomBetween(random, brake.type2 ? 1.25D : 1.0D, brake.type2 ? 2.4D : 2.0D);
        double upward = randomBetween(random, 0.06D, 0.19D) + clamp(originalVelocityY * 0.04D, -0.04D, 0.04D);

        double vx = side.getStepX() * sideSpeed + back.getStepX() * backSpeed + randomBetween(random, -0.12D, 0.12D);
        double vy = upward;
        double vz = side.getStepZ() * sideSpeed + back.getStepZ() * backSpeed + randomBetween(random, -0.12D, 0.12D);

        level.addParticle(particle, px, py, pz, vx, vy, vz);
    }

    private static BrakeKind brakeKind(BlockState state) {
        if (hasId(state, TYPE_1_BRAKE)) {
            return BrakeKind.TYPE_1;
        }
        if (hasId(state, TYPE_2_BRAKE)) {
            return BrakeKind.TYPE_2;
        }
        return BrakeKind.NONE;
    }

    private static boolean hasId(BlockState state, ResourceLocation id) {
        return id.equals(ForgeRegistries.BLOCKS.getKey(state.getBlock()));
    }

    private static Direction getFacing(BlockState state) {
        for (Property<?> property : state.getProperties()) {
            if (property instanceof DirectionProperty dirProp && "facing".equals(property.getName())) {
                return state.getValue(dirProp);
            }
        }
        return null;
    }

    private static double randomBetween(RandomSource random, double min, double max) {
        return min + random.nextDouble() * (max - min);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private enum BrakeKind {
        NONE,
        TYPE_1,
        TYPE_2
    }

    private static final class BrakeMatch {
        private final BlockPos pos;
        private final Direction facing;
        private final boolean type2;

        private BrakeMatch(BlockPos pos, Direction facing, boolean type2) {
            this.pos = pos;
            this.facing = facing;
            this.type2 = type2;
        }
    }
}
