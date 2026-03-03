package com.grenadeMod.compat.camera;

import com.grenadeMod.ModBlocks;
import com.grenadeMod.ModEntities;
import com.grenadeMod.compat.ModNetworking;
import com.grenadeMod.compat.ValkyrienSkiesHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;

/**
 * A "remote sight" camera:
 *  - Facing is locked to the opposite of placement direction
 *  - When a player uses it, they are seated on an invisible seat to freeze their body
 *  - POV moves to a CameraEntity located at this block, but view rotation is locked (no free-look)
 *
 * Later milestones will add:
 *  - linker/channel integration with Valkyrien Warium control nodes
 *  - weapon attachment + remote aiming cursor
 */
public class RemoteSightCameraBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    public RemoteSightCameraBlock(BlockBehaviour.Properties props) {
        super(props);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder builder) {
        builder.add(FACING);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        // "Opposite to what it's placed": camera looks away from the player placing it.
        return this.defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RemoteSightCameraBlockEntity(pos, state);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(level instanceof ServerLevel serverLevel)) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;

        // Preserve the player's exact mount context so activating Remote Sight never ejects them.
        Entity originalVehicle = sp.getVehicle();
        Vec3 originalPos = sp.position();
        float originalYaw = sp.getYRot();
        float originalPitch = sp.getXRot();

        // Mark viewing state (server-authoritative). We do *not* teleport/dismount the player.
        if (!CameraViewState.isViewing(sp)) {
            CameraViewState.setViewing(sp, true);
        }
        CameraViewState.setRestoreOnExit(sp, false);
        CameraViewState.clearReturn(sp);

        // If already viewing a camera/missile, exit first (server-authoritative).
        Entity currentCam = sp.getCamera();
        if (currentCam != sp) {
            if (currentCam instanceof CameraEntity cam) {
                sp.setCamera(sp);
                ModNetworking.sendCameraViewTo(sp, sp.getId());
                cam.discard();
            } else {
                sp.setCamera(sp);
                ModNetworking.sendCameraViewTo(sp, sp.getId());
            }
        }

        // IMPORTANT:
        // Do NOT dismount the player or mount them to a dummy seat.
        // Players must remain seated in their existing vehicle (control seat, boat, minecart, etc.)
        // while their POV is switched to the remote camera.

        Direction facing = state.getValue(FACING);

// Spawn at the *world* position of this block (important for VS ships / shipyard transforms).
Vec3 shipyardCenter = Vec3.atCenterOf(pos);
Vec3 worldCenter = shipyardCenter;
if (ModList.get().isLoaded("valkyrienskies")) {
    worldCenter = ValkyrienSkiesHelper.toWorldCoordinates(level, shipyardCenter);
}

        CameraEntity cam = new CameraEntity(ModEntities.CAMERA_ENTITY.get(), serverLevel);
cam.setAnchorPos(pos); // follow this block forever (including on ships)
cam.setPos(worldCenter.x, worldCenter.y, worldCenter.z);

// Locked *base* orientation based on block facing, transformed through VS if needed.
Vec3 localFwd = new Vec3(facing.getStepX(), 0.0, facing.getStepZ());
Vec3 shipyardAhead = shipyardCenter.add(localFwd);
Vec3 worldAhead = shipyardAhead;
if (ModList.get().isLoaded("valkyrienskies")) {
    worldAhead = ValkyrienSkiesHelper.toWorldCoordinates(level, shipyardAhead);
}
Vec3 w = worldAhead.subtract(worldCenter);

double dx = w.x;
double dz = w.z;
if (dx * dx + dz * dz < 1.0e-6) {
    dx = facing.getStepX();
    dz = facing.getStepZ();
}

float lockedYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
float lockedPitch = 0.0f;

cam.setLocked(true, lockedYaw, lockedPitch);
cam.applyLook(lockedYaw, lockedPitch);
cam.setOwner(sp);
        serverLevel.addFreshEntity(cam);

        CameraViewState.setActiveCameraId(sp, cam.getId());
        ModNetworking.sendCameraViewTo(sp, cam.getId());

        // Hard guarantee: no dismount and no body teleport while entering Remote Sight.
        if (originalVehicle != null && sp.getVehicle() != originalVehicle) {
            sp.startRiding(originalVehicle, true);
        }
        if (sp.distanceToSqr(originalPos.x, originalPos.y, originalPos.z) > 1.0e-6) {
            sp.teleportTo(serverLevel, originalPos.x, originalPos.y, originalPos.z, originalYaw, originalPitch);
            sp.setDeltaMovement(0, 0, 0);
        }

        return InteractionResult.SUCCESS;
    }
}
