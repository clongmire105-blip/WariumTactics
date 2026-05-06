package com.grenadeMod.mixin;

import net.mcreator.valkyrienwarium.ships.ForceInducedShips;
import net.mcreator.valkyrienwarium.ships.ForceMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Patch WariumVS turret bearings so they don't "droop" under gravity when player input stops.
 *
 * WariumVS and VS are hard build-time dependencies here, so use the direct APIs.
 */
@Mixin(targets = "net.mcreator.valkyrienwarium.procedures.BearingOnTickProcedure", remap = false)
public class BearingOnTickProcedureHoldMixin {

    private static final double BRAKE_GAIN = 2_000_000.0;
    private static final double MIN_OMEGA  = 1.0e-4;

    @Inject(method = "execute", at = @At("TAIL"))
    private static void wariumtactics$applyIdleBrake(LevelAccessor world, double x, double y, double z, CallbackInfo ci) {
        if (!ModList.get().isLoaded("valkyrienskies")) return;
        if (!ModList.get().isLoaded("valkyrien_warium")) return;
        if (!(world instanceof ServerLevel level)) return;

        final BlockPos bearingPos = BlockPos.containing(x, y, z);
        final BlockEntity be = level.getBlockEntity(bearingPos);
        if (be == null) return;

        final String key = be.getPersistentData().getString("Key");
        final boolean hasInput =
                "Pitch+".equals(key) || "Pitch-".equals(key) || "Yaw+".equals(key) || "Yaw-".equals(key);
        if (hasInput) return;

        final double cx = be.getPersistentData().getDouble("ControlX");
        final double cy = be.getPersistentData().getDouble("ControlY");
        final double cz = be.getPersistentData().getDouble("ControlZ");
        if (cx == 0 && cy == 0 && cz == 0) return;

        final BlockPos controlPos = BlockPos.containing(cx, cy, cz);
        final var turretShip = VSGameUtilsKt.getLoadedShipManagingPos(level, controlPos);
        if (turretShip == null) return;

        final Vec3 axisWorld = computeAxisWorld(level, bearingPos, key);
        if (axisWorld == null) return;

        final var omega = turretShip.getOmega();
        if (omega == null) return;
        final Vec3 omegaMc = new Vec3(omega.x(), omega.y(), omega.z());

        final double omegaAxis = omegaMc.dot(axisWorld);
        if (Math.abs(omegaAxis) < MIN_OMEGA) return;

        final Vec3 brake = axisWorld.scale(-omegaAxis * BRAKE_GAIN);
        final Vector3d jBrake = new Vector3d(brake.x, brake.y, brake.z);

        ForceInducedShips fis = ForceInducedShips.getOrCreate(turretShip);
        if (fis != null) {
            fis.addRotation(jBrake, ForceMode.POSITION);
        }
    }

    private static Vec3 computeAxisWorld(ServerLevel level, BlockPos bearingPos, String key) {
        final boolean pitchMode = key != null && key.startsWith("Pitch");
        if (!pitchMode) {
            return new Vec3(0, 1, 0);
        }

        final BlockState state = level.getBlockState(bearingPos);
        Direction facing = null;
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        } else if (state.hasProperty(BlockStateProperties.FACING)) {
            facing = state.getValue(BlockStateProperties.FACING);
        }

        if (facing == null) return new Vec3(1, 0, 0);

        return switch (facing) {
            case NORTH, SOUTH -> new Vec3(1, 0, 0);
            case EAST, WEST   -> new Vec3(0, 0, 1);
            default           -> new Vec3(1, 0, 0);
        };
    }
}
