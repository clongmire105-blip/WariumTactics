package com.grenadeMod.compat.camera;

import com.grenadeMod.ModEntities;
import com.grenadeMod.compat.ModNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class CameraBlock extends HorizontalDirectionalBlock {
    public CameraBlock(BlockBehaviour.Properties props) {
        super(props);
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder builder) {
        builder.add(FACING);
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(level instanceof ServerLevel serverLevel)) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;

        // Record where the player was when they entered camera view so we can reliably restore it on exit.
        // (Some client-side camera/viewentity transitions can cause the player to drift/teleport.)
        if (!CameraViewState.isViewing(sp)) {
            CameraViewState.storeReturn(sp);
            CameraViewState.setViewing(sp, true);
        }

        // If already viewing a camera/missile, exit first (server-authoritative).
        Entity currentCam = sp.getCamera();
        if (currentCam != sp) {
            if (currentCam instanceof CameraEntity cam) {
                sp.setCamera(sp);
                ModNetworking.sendCameraViewTo(sp, sp.getId());
                cam.discard();
            } else {
                // Fallback: let the normal packet handler take care of anything else.
                // (We can't call sendToServer from the dedicated server thread.)
                sp.setCamera(sp);
                ModNetworking.sendCameraViewTo(sp, sp.getId());
            }
        }

        // If the player is already sitting on a seat from a prior session, clean it up.
        if (sp.getVehicle() instanceof CameraSeatEntity seat) {
            sp.stopRiding();
            seat.discard();
        }

        // Seat the player on an invisible seat entity to keep their physical position fixed.
        CameraSeatEntity seat = new CameraSeatEntity(ModEntities.CAMERA_SEAT_ENTITY.get(), serverLevel);
        seat.setPos(sp.getX(), sp.getY(), sp.getZ());
        seat.setYRot(sp.getYRot());
        seat.setXRot(sp.getXRot());
        seat.setOwner(sp);
        serverLevel.addFreshEntity(seat);
        sp.startRiding(seat, true);

        Direction facing = state.getValue(FACING);
        // Put the camera POV at the camera block. If you later add a model offset, this is the place.
        Vec3 spawn = Vec3.atCenterOf(pos);

        CameraEntity cam = new CameraEntity(ModEntities.CAMERA_ENTITY.get(), serverLevel);
        cam.setPos(spawn.x, spawn.y, spawn.z);
        cam.setYRot(facing.toYRot());
        cam.setXRot(0f);
        cam.setOwner(sp);
        serverLevel.addFreshEntity(cam);

        // Server sets camera to entity + S2C switches rendered POV
        sp.setCamera(cam);
        ModNetworking.sendCameraViewTo(sp, cam.getId());

        return InteractionResult.SUCCESS;
    }
}
