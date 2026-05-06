package com.grenadeMod.mixin;

import net.mcreator.valkyrienwarium.ships.ForceInducedShips;
import net.mcreator.valkyrienwarium.ships.ForceMode;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * WariumVS bearing drift fix:
 * When the player stops inputting controls, aggressively damp angular velocity to ~0
 * so the turret doesn't "coast" past where the player released input.
 *
 * WariumVS and VS are hard build-time dependencies here, so use the direct APIs.
 */
@Mixin(targets = "net.mcreator.valkyrienwarium.procedures.BearingOnTickProcedure", remap = false)
public class BearingOnTickProcedureZeroMomentumMixin {

    private static final double STOP_GAIN = 2_500_000.0;
    private static final double MIN_OMEGA = 1.0e-4;

    @Inject(method = "execute", at = @At("TAIL"))
    private static void wariumtactics$zeroMomentum(LevelAccessor world, double x, double y, double z, CallbackInfo ci) {
        if (!ModList.get().isLoaded("valkyrienskies")) return;
        if (!ModList.get().isLoaded("valkyrien_warium")) return;
        if (!(world instanceof ServerLevel level)) return;

        BlockPos bearingPos = BlockPos.containing(x, y, z);
        BlockEntity be = level.getBlockEntity(bearingPos);
        if (be == null) return;

        String key = be.getPersistentData().getString("Key");
        boolean hasInput = "Pitch+".equals(key) || "Pitch-".equals(key) || "Yaw+".equals(key) || "Yaw-".equals(key);
        if (hasInput) return;

        double cx = be.getPersistentData().getDouble("ControlX");
        double cy = be.getPersistentData().getDouble("ControlY");
        double cz = be.getPersistentData().getDouble("ControlZ");
        if (cx == 0 && cy == 0 && cz == 0) return;
        BlockPos controlPos = BlockPos.containing(cx, cy, cz);

        var ship = VSGameUtilsKt.getLoadedShipManagingPos(level, controlPos);
        if (ship == null) return;

        var omegaRaw = ship.getOmega();
        if (omegaRaw == null) return;
        Vec3 omega = new Vec3(omegaRaw.x(), omegaRaw.y(), omegaRaw.z());
        if (omega.lengthSqr() < MIN_OMEGA * MIN_OMEGA) return;

        Vector3d torque = new Vector3d(-omega.x * STOP_GAIN, -omega.y * STOP_GAIN, -omega.z * STOP_GAIN);
        ForceInducedShips fis = ForceInducedShips.getOrCreate(ship);
        if (fis != null) {
            fis.addRotation(torque, ForceMode.GLOBAL);
        }
    }
}
