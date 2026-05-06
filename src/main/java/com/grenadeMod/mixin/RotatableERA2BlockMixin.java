package com.grenadeMod.mixin;

import com.grenadeMod.compat.era.ERA2FaceRotation;
import com.grenadeMod.compat.era.RotatableEra2Properties;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Adds an in-face rotation property to Warium's existing crusty_chunks:era_2 block.
 * This keeps the original Warium ERA2 block and behavior; it only adds extra orientation states.
 */
@Mixin(targets = "net.mcreator.crustychunks.block.ERA2Block", remap = false)
public abstract class RotatableERA2BlockMixin extends Block {
    @Shadow public static DirectionProperty FACING;

    protected RotatableERA2BlockMixin(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Inject(method = "m_7926_", at = @At("TAIL"))
    private void wariumtactics$addFaceRotationProperty(StateDefinition.Builder<Block, BlockState> builder, CallbackInfo ci) {
        builder.add(RotatableEra2Properties.FACE_ROTATION);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void wariumtactics$defaultFaceRotation(CallbackInfo ci) {
        if (this.defaultBlockState().hasProperty(RotatableEra2Properties.FACE_ROTATION)) {
            this.registerDefaultState(this.defaultBlockState().setValue(RotatableEra2Properties.FACE_ROTATION, ERA2FaceRotation.BOTTOM));
        }
    }

    @Inject(method = "m_5573_", at = @At("RETURN"), cancellable = true)
    private void wariumtactics$placementRotation(BlockPlaceContext context, CallbackInfoReturnable<BlockState> cir) {
        BlockState state = cir.getReturnValue();
        if (state == null || !state.hasProperty(RotatableEra2Properties.FACE_ROTATION)) return;

        // Preserve Warium's original FACING placement convention.
        Direction facing = state.getValue(FACING);
        ERA2FaceRotation faceRotation = chooseFaceRotation(context, facing);
        cir.setReturnValue(state.setValue(RotatableEra2Properties.FACE_ROTATION, faceRotation));
    }

    @Inject(method = "m_5940_", at = @At("HEAD"), cancellable = true)
    private void wariumtactics$rotatedShape(BlockState state, BlockGetter world, BlockPos pos,
                                            CollisionContext context, CallbackInfoReturnable<VoxelShape> cir) {
        if (!state.hasProperty(RotatableEra2Properties.FACE_ROTATION)) return;

        Direction facing = state.getValue(FACING);
        ERA2FaceRotation rotation = state.getValue(RotatableEra2Properties.FACE_ROTATION);
        cir.setReturnValue(makeShape(facing, rotation));
    }

    @Inject(method = "m_6843_", at = @At("RETURN"), cancellable = true)
    private void wariumtactics$rotateKeepsFaceRotation(BlockState state, Rotation rot, CallbackInfoReturnable<BlockState> cir) {
        BlockState result = cir.getReturnValue();
        if (state.hasProperty(RotatableEra2Properties.FACE_ROTATION) && result.hasProperty(RotatableEra2Properties.FACE_ROTATION)) {
            cir.setReturnValue(result.setValue(RotatableEra2Properties.FACE_ROTATION, state.getValue(RotatableEra2Properties.FACE_ROTATION)));
        }
    }

    @Inject(method = "m_6943_", at = @At("RETURN"), cancellable = true)
    private void wariumtactics$mirrorKeepsFaceRotation(BlockState state, Mirror mirror, CallbackInfoReturnable<BlockState> cir) {
        BlockState result = cir.getReturnValue();
        if (state.hasProperty(RotatableEra2Properties.FACE_ROTATION) && result.hasProperty(RotatableEra2Properties.FACE_ROTATION)) {
            cir.setReturnValue(result.setValue(RotatableEra2Properties.FACE_ROTATION, state.getValue(RotatableEra2Properties.FACE_ROTATION)));
        }
    }

    private static ERA2FaceRotation chooseFaceRotation(BlockPlaceContext context, Direction facing) {
        Vec3 hit = context.getClickLocation();
        BlockPos pos = context.getClickedPos();
        double lx = hit.x - pos.getX();
        double ly = hit.y - pos.getY();
        double lz = hit.z - pos.getZ();

        double u;
        double v;
        switch (facing) {
            case NORTH, SOUTH -> {
                u = lx;
                v = ly;
            }
            case EAST, WEST -> {
                u = lz;
                v = ly;
            }
            case UP -> {
                u = lx;
                v = lz;
            }
            case DOWN -> {
                u = lx;
                v = 1.0D - lz;
            }
            default -> {
                u = lx;
                v = ly;
            }
        }

        // Edge clicks allow left/right vertical placement; otherwise use bottom/top.
        if (u < 0.28D) return ERA2FaceRotation.LEFT;
        if (u > 0.72D) return ERA2FaceRotation.RIGHT;
        return v >= 0.50D ? ERA2FaceRotation.TOP : ERA2FaceRotation.BOTTOM;
    }

    private static VoxelShape makeShape(Direction facing, ERA2FaceRotation rotation) {
        double[][] tiles = switch (rotation) {
            case BOTTOM -> new double[][]{{0, 8, 0, 8}, {8, 16, 0, 8}};
            case TOP -> new double[][]{{0, 8, 8, 16}, {8, 16, 8, 16}};
            case LEFT -> new double[][]{{0, 8, 0, 8}, {0, 8, 8, 16}};
            case RIGHT -> new double[][]{{8, 16, 0, 8}, {8, 16, 8, 16}};
        };

        VoxelShape a = boxOnFace(facing, tiles[0][0], tiles[0][1], tiles[0][2], tiles[0][3]);
        VoxelShape b = boxOnFace(facing, tiles[1][0], tiles[1][1], tiles[1][2], tiles[1][3]);
        return Shapes.or(a, b);
    }

    /**
     * u/v are face-local coordinates from 0..16. Depth matches Warium ERA2's original 4-pixel outline.
     */
    private static VoxelShape boxOnFace(Direction facing, double u0, double u1, double v0, double v1) {
        return switch (facing) {
            case NORTH -> Block.box(u0, v0, 12.0D, u1, v1, 16.0D);
            case SOUTH -> Block.box(u0, v0, 0.0D, u1, v1, 4.0D);
            case EAST -> Block.box(0.0D, v0, u0, 4.0D, v1, u1);
            case WEST -> Block.box(12.0D, v0, u0, 16.0D, v1, u1);
            case UP -> Block.box(u0, 0.0D, v0, u1, 4.0D, v1);
            case DOWN -> Block.box(u0, 12.0D, 16.0D - v1, u1, 16.0D, 16.0D - v0);
        };
    }
}
