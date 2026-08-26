package com.grenadeMod.compat;

import net.mcreator.crustychunks.entity.TinyprojectileEntity;
import net.mcreator.crustychunks.init.CrustyChunksModEntities;
import net.mcreator.crustychunks.procedures.ProjectileLibsSmallArmsProcedure;
import net.mcreator.crustychunks.procedures.ShotgunFireSoundProcedure;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Directional Claymore block.
 *
 * It is intentionally not a block entity: the block polls a small forward entity trigger box and then
 * fires one Warium-style shotgun pellet cloud before removing itself. It no longer treats placed
 * blocks in front of it as triggers or placement blockers.
 */
public class ClaymoreBlock extends HorizontalDirectionalBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    private static final int INITIAL_ARM_DELAY_TICKS = 10;
    private static final int POLL_TICKS = 2;

    public static final String CLAYMORE_PELLET_NBT = "WT_ClaymorePellet";
    public static final String CLAYMORE_PELLET_LIFETIME_NBT = "WT_ClaymorePelletLife";
    public static final int CLAYMORE_PELLET_LIFETIME_TICKS = 10;

    private static final int TRIGGER_RANGE_BLOCKS = 3;
    private static final double TRIGGER_RANGE = TRIGGER_RANGE_BLOCKS;
    private static final double TRIGGER_HALF_WIDTH = 0.55D;
    private static final double TRIGGER_HEIGHT = 1.85D;

    private static final int PELLET_COUNT = 24;
    private static final double PELLET_DAMAGE = 2.5D;
    private static final int PELLET_KNOCKBACK = 1;
    private static final float PELLET_BASE_SPEED = 3.6F;

    /** Total horizontal cone width for the claymore pellet fan. */
    private static final double PELLET_ARC_DEGREES = 90.0D;
    private static final double PELLET_VERTICAL_SPREAD_DEGREES = 18.0D;
    private static final float PELLET_INACCURACY = 1.5F;

    private static final float CLAYMORE_EXPLOSION_POWER = 2.0F;

    private static final VoxelShape SHAPE_NORTH = makeShape(Direction.NORTH);
    private static final VoxelShape SHAPE_SOUTH = makeShape(Direction.SOUTH);
    private static final VoxelShape SHAPE_EAST = makeShape(Direction.EAST);
    private static final VoxelShape SHAPE_WEST = makeShape(Direction.WEST);

    public ClaymoreBlock() {
        super(BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .strength(1.0F, 6.0F)
                .sound(SoundType.METAL)
                .noOcclusion());
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection();

        // User request: same direction as the player, not facing back at the player.
        return this.defaultBlockState().setValue(FACING, facing);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapeFor(state.getValue(FACING));
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return getShape(state, level, pos, context);
    }

    @Override
    public VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return Shapes.empty();
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }

        ItemStack stack = new ItemStack(this.asItem());
        level.removeBlock(pos, false);

        if (!player.getAbilities().instabuild) {
            if (!player.addItem(stack)) {
                player.drop(stack, false);
            }
        }

        level.playSound(null, pos, state.getSoundType(level, pos, player).getBreakSound(), SoundSource.BLOCKS, 0.55F, 1.15F);
        return InteractionResult.CONSUME;
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        super.onPlace(state, level, pos, oldState, moving);
        if (!level.isClientSide && !state.is(oldState.getBlock())) {
            level.scheduleTick(pos, this, INITIAL_ARM_DELAY_TICKS);
        }
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos, boolean moving) {
        super.neighborChanged(state, level, pos, block, fromPos, moving);
        if (!level.isClientSide) {
            level.scheduleTick(pos, this, POLL_TICKS);
        }
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        Direction facing = state.getValue(FACING);
        if (findTriggerTarget(level, pos, facing) != null) {
            fireAndConsume(level, pos, facing, random);
            return;
        }
        level.scheduleTick(pos, this, POLL_TICKS);
    }

    private static LivingEntity findTriggerTarget(ServerLevel level, BlockPos pos, Direction facing) {
        AABB box = triggerBox(pos, facing);
        List<LivingEntity> entities = level.getEntitiesOfClass(LivingEntity.class, box, entity ->
                entity.isAlive() && !entity.isSpectator());
        if (entities.isEmpty()) {
            return null;
        }

        Vec3 origin = muzzlePos(pos, facing);
        Vec3 forward = Vec3.atLowerCornerOf(facing.getNormal()).normalize();

        LivingEntity closest = null;
        double closestDist = Double.MAX_VALUE;
        for (LivingEntity entity : entities) {
            Vec3 target = entity.getBoundingBox().getCenter();
            Vec3 toTarget = target.subtract(origin);
            double forwardDistance = toTarget.dot(forward);
            if (forwardDistance < 0.0D || forwardDistance > TRIGGER_RANGE + 0.35D) {
                continue;
            }

            double lateralDistance = toTarget.subtract(forward.scale(forwardDistance)).horizontalDistance();
            if (lateralDistance > TRIGGER_HALF_WIDTH + 0.35D) {
                continue;
            }

            if (!hasLineOfSight(level, origin, entity)) {
                continue;
            }

            if (forwardDistance < closestDist) {
                closestDist = forwardDistance;
                closest = entity;
            }
        }
        return closest;
    }

    private static boolean hasLineOfSight(ServerLevel level, Vec3 origin, LivingEntity target) {
        // A Claymore is deliberately conservative: every sampled body point must be clear.
        // Full blocks, slabs, fences, and other collision shapes all block the trigger ray.
        AABB bounds = target.getBoundingBox();
        Vec3[] samples = {
                target.getEyePosition(),
                bounds.getCenter(),
                new Vec3(bounds.getCenter().x, bounds.minY + 0.2D, bounds.getCenter().z)
        };
        for (Vec3 sample : samples) {
            HitResult hit = level.clip(new ClipContext(origin, sample,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, target));
            if (hit.getType() != HitResult.Type.MISS) {
                return false;
            }
        }
        return true;
    }


    public static void triggerClaymoresWatchingBlock(ServerLevel level, BlockPos placedPos) {
        // Only physical obstruction-style blocks should trigger the claymore anti-tamper behavior.
        // Flowers/tall grass/other no-collision plants are ignored; slabs, snow/layer blocks,
        // carpets, trapdoors, and normal full blocks still count because they have collision.
        if (!isClaymoreTriggeringBlock(level, placedPos)) {
            return;
        }

        java.util.LinkedHashSet<BlockPos> toFire = new java.util.LinkedHashSet<>();

        for (Direction facing : Direction.Plane.HORIZONTAL) {
            for (int distance = 1; distance <= TRIGGER_RANGE_BLOCKS; distance++) {
                BlockPos base = placedPos.relative(facing.getOpposite(), distance);

                BlockPos sameY = base;
                BlockState sameYState = level.getBlockState(sameY);
                if (sameYState.getBlock() instanceof ClaymoreBlock && sameYState.getValue(FACING) == facing && isBlockInsideTriggerColumn(sameY, facing, placedPos)) {
                    toFire.add(sameY.immutable());
                }

                BlockPos below = base.below();
                BlockState belowState = level.getBlockState(below);
                if (belowState.getBlock() instanceof ClaymoreBlock && belowState.getValue(FACING) == facing && isBlockInsideTriggerColumn(below, facing, placedPos)) {
                    toFire.add(below.immutable());
                }
            }
        }

        for (BlockPos claymorePos : toFire) {
            BlockState claymoreState = level.getBlockState(claymorePos);
            if (claymoreState.getBlock() instanceof ClaymoreBlock) {
                fireAndConsume(level, claymorePos, claymoreState.getValue(FACING), level.random);
            }
        }
    }

    public static boolean isSolidObstruction(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !state.isAir() && !state.getCollisionShape(level, pos).isEmpty();
    }

    private static boolean isClaymoreTriggeringBlock(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return false;
        // This deliberately uses collision, not material solidity: a slab/layer still blocks enough
        // space to count, while grass/flowers and other decorative plants do not.
        return !state.getCollisionShape(level, pos).isEmpty();
    }

    private static boolean hasBlockObstructionInTriggerZone(BlockGetter level, BlockPos pos, Direction facing) {
        for (int distance = 1; distance <= TRIGGER_RANGE_BLOCKS; distance++) {
            BlockPos base = pos.relative(facing, distance);
            if (isSolidObstruction(level, base) || isSolidObstruction(level, base.above())) {
                return true;
            }
        }
        return false;
    }

    private static boolean isBlockInsideTriggerColumn(BlockPos claymorePos, Direction facing, BlockPos blockPos) {
        int dy = blockPos.getY() - claymorePos.getY();
        if (dy < 0 || dy > 1) {
            return false;
        }

        int dx = blockPos.getX() - claymorePos.getX();
        int dz = blockPos.getZ() - claymorePos.getZ();
        return switch (facing) {
            case NORTH -> dx == 0 && dz <= -1 && dz >= -TRIGGER_RANGE_BLOCKS;
            case SOUTH -> dx == 0 && dz >= 1 && dz <= TRIGGER_RANGE_BLOCKS;
            case WEST -> dz == 0 && dx <= -1 && dx >= -TRIGGER_RANGE_BLOCKS;
            case EAST -> dz == 0 && dx >= 1 && dx <= TRIGGER_RANGE_BLOCKS;
            default -> false;
        };
    }

    private static AABB triggerBox(BlockPos pos, Direction facing) {
        double cx = pos.getX() + 0.5D;
        double cy = pos.getY();
        double cz = pos.getZ() + 0.5D;

        return switch (facing) {
            case NORTH -> new AABB(cx - TRIGGER_HALF_WIDTH, cy, cz - TRIGGER_RANGE - 0.15D,
                    cx + TRIGGER_HALF_WIDTH, cy + TRIGGER_HEIGHT, cz - 0.05D);
            case SOUTH -> new AABB(cx - TRIGGER_HALF_WIDTH, cy, cz + 0.05D,
                    cx + TRIGGER_HALF_WIDTH, cy + TRIGGER_HEIGHT, cz + TRIGGER_RANGE + 0.15D);
            case WEST -> new AABB(cx - TRIGGER_RANGE - 0.15D, cy, cz - TRIGGER_HALF_WIDTH,
                    cx - 0.05D, cy + TRIGGER_HEIGHT, cz + TRIGGER_HALF_WIDTH);
            case EAST -> new AABB(cx + 0.05D, cy, cz - TRIGGER_HALF_WIDTH,
                    cx + TRIGGER_RANGE + 0.15D, cy + TRIGGER_HEIGHT, cz + TRIGGER_HALF_WIDTH);
            default -> new AABB(pos);
        };
    }

    private static void fireAndConsume(ServerLevel level, BlockPos pos, Direction facing, RandomSource random) {
        Vec3 muzzle = muzzlePos(pos, facing);
        Vec3 forward = Vec3.atLowerCornerOf(facing.getNormal()).normalize();

        try {
            ShotgunFireSoundProcedure.execute(level, muzzle.x, muzzle.y, muzzle.z);
        } catch (Throwable ignored) {
        }

        float speed = PELLET_BASE_SPEED;
        try {
            speed *= (float) ProjectileLibsSmallArmsProcedure.execute();
        } catch (Throwable ignored) {
        }

        for (int i = 0; i < PELLET_COUNT; i++) {
            Vec3 direction = pelletDirection(forward, i, random);

            TinyprojectileEntity pellet = new TinyprojectileEntity(CrustyChunksModEntities.TINYPROJECTILE.get(), level);
            pellet.setPos(muzzle.x, muzzle.y, muzzle.z);
            pellet.setBaseDamage(PELLET_DAMAGE);
            pellet.setKnockback(PELLET_KNOCKBACK);
            pellet.getPersistentData().putBoolean(CLAYMORE_PELLET_NBT, true);
            pellet.getPersistentData().putInt(CLAYMORE_PELLET_LIFETIME_NBT, CLAYMORE_PELLET_LIFETIME_TICKS);
            pellet.setCritArrow(true);
            pellet.setNoGravity(true);
            pellet.shoot(
                    direction.x,
                    direction.y,
                    direction.z,
                    speed + random.nextFloat() * 0.25F,
                    PELLET_INACCURACY
            );
            level.addFreshEntity(pellet);
        }

        // Remove the claymore before the blast so the explosion never has to break its own block.
        level.removeBlock(pos, false);
        smallClaymoreExplosion(level, muzzle, random);
    }

    private static Vec3 pelletDirection(Vec3 forward, int pelletIndex, RandomSource random) {
        Vec3 horizontalForward = new Vec3(forward.x, 0.0D, forward.z).normalize();
        Vec3 right = new Vec3(-horizontalForward.z, 0.0D, horizontalForward.x).normalize();

        double arcStart = -PELLET_ARC_DEGREES * 0.5D;
        double arcStep = PELLET_COUNT <= 1 ? 0.0D : PELLET_ARC_DEGREES / (double) (PELLET_COUNT - 1);
        double yawDegrees = arcStart + arcStep * pelletIndex + ((random.nextDouble() - 0.5D) * 4.0D);
        double pitchDegrees = ((random.nextDouble() - 0.5D) * PELLET_VERTICAL_SPREAD_DEGREES) + 2.0D;

        double yaw = Math.toRadians(yawDegrees);
        double pitch = Math.toRadians(pitchDegrees);
        Vec3 horizontal = horizontalForward.scale(Math.cos(yaw)).add(right.scale(Math.sin(yaw))).normalize();

        return new Vec3(
                horizontal.x * Math.cos(pitch),
                Math.sin(pitch),
                horizontal.z * Math.cos(pitch)
        ).normalize();
    }

    private static void smallClaymoreExplosion(ServerLevel level, Vec3 center, RandomSource random) {
        // Use Minecraft's normal explosion damage/knockback/block interaction, but do not spawn Warium fragment entities.
        level.explode(null, center.x, center.y, center.z, CLAYMORE_EXPLOSION_POWER, Level.ExplosionInteraction.TNT);

        level.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y + 0.15D, center.z, 1, 0.12D, 0.08D, 0.12D, 0.0D);
        level.sendParticles(ParticleTypes.SMOKE, center.x, center.y + 0.2D, center.z, 10, 0.35D, 0.2D, 0.35D, 0.04D);

        playWariumExplosionSound(level, center, "crusty_chunks:smallexplosion", 15.0F, 1.05F + random.nextFloat() * 0.15F);
        playWariumExplosionSound(level, center, "crusty_chunks:explosionsmallfar", 45.0F, 0.82F + random.nextFloat() * 0.1F);
    }

    private static void playWariumExplosionSound(ServerLevel level, Vec3 center, String soundId, float volume, float pitch) {
        SoundEvent sound = ForgeRegistries.SOUND_EVENTS.getValue(new ResourceLocation(soundId));
        if (sound != null) {
            level.playSound(null, BlockPos.containing(center), sound, SoundSource.MASTER, volume, pitch);
        }
    }

    private static Vec3 muzzlePos(BlockPos pos, Direction facing) {
        Vec3 forward = Vec3.atLowerCornerOf(facing.getNormal()).normalize();
        return new Vec3(
                pos.getX() + 0.5D + forward.x * 0.42D,
                pos.getY() + 0.42D,
                pos.getZ() + 0.5D + forward.z * 0.42D
        );
    }

    private static VoxelShape shapeFor(Direction facing) {
        return switch (facing) {
            case SOUTH -> SHAPE_SOUTH;
            case EAST -> SHAPE_EAST;
            case WEST -> SHAPE_WEST;
            case NORTH -> SHAPE_NORTH;
            default -> SHAPE_NORTH;
        };
    }

    private static VoxelShape makeShape(Direction facing) {
        // Base shape is the supplied Blockbench model's north-facing bounding geometry.
        VoxelShape shape = Shapes.empty();
        shape = Shapes.or(shape, rotatedBox(4.0D, 2.0D, 9.0D, 12.0D, 6.0D, 10.0D, facing));
        shape = Shapes.or(shape, rotatedBox(5.0D, 2.0D, 8.0D, 11.0D, 6.0D, 9.0D, facing));
        shape = Shapes.or(shape, rotatedBox(6.0D, 5.5D, 8.5D, 10.0D, 6.5D, 9.5D, facing));
        shape = Shapes.or(shape, rotatedBox(4.5D, 0.0D, 8.5D, 5.5D, 2.4D, 10.0D, facing));
        shape = Shapes.or(shape, rotatedBox(10.5D, 0.0D, 8.5D, 11.5D, 2.4D, 10.0D, facing));
        return shape.optimize();
    }

    private static VoxelShape rotatedBox(double x1, double y1, double z1, double x2, double y2, double z2, Direction facing) {
        double[] minMax = rotateAabb(x1, z1, x2, z2, facing);
        return Block.box(minMax[0], y1, minMax[1], minMax[2], y2, minMax[3]);
    }

    private static double[] rotateAabb(double x1, double z1, double x2, double z2, Direction facing) {
        return switch (facing) {
            case NORTH -> new double[]{x1, z1, x2, z2};
            case SOUTH -> new double[]{16.0D - x2, 16.0D - z2, 16.0D - x1, 16.0D - z1};
            case EAST -> new double[]{16.0D - z2, x1, 16.0D - z1, x2};
            case WEST -> new double[]{z1, 16.0D - x2, z2, 16.0D - x1};
            default -> new double[]{x1, z1, x2, z2};
        };
    }
}
