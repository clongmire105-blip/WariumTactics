package com.grenadeMod.mixin;

import com.grenadeMod.compat.rscamera.RsCameraWeaponAimBridge;
import net.mcreator.crustychunks.procedures.ACFireScriptProcedure;
import net.mcreator.crustychunks.procedures.ArtilleryFireScriptProcedure;
import net.mcreator.crustychunks.procedures.BCFireScriptProcedure;
import net.mcreator.crustychunks.procedures.HMGFireScriptProcedure;
import net.mcreator.crustychunks.procedures.LACFireScriptProcedure;
import net.mcreator.crustychunks.procedures.LMGFireScriptBlockProcedure;
import net.mcreator.crustychunks.procedures.MGFireScriptProcedure;
import net.mcreator.crustychunks.procedures.MinigunFireScriptProcedure;
import net.mcreator.crustychunks.procedures.RACFireScriptProcedure;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Applies the remote weapons computer's wider camera-aim envelope at the point
 * where Warium launches a projectile. Normal Warium aiming is left untouched.
 */
@Mixin(value = {
        MGFireScriptProcedure.class,
        HMGFireScriptProcedure.class,
        LMGFireScriptBlockProcedure.class,
        MinigunFireScriptProcedure.class,
        ACFireScriptProcedure.class,
        LACFireScriptProcedure.class,
        RACFireScriptProcedure.class,
        BCFireScriptProcedure.class,
        ArtilleryFireScriptProcedure.class
}, remap = false)
public abstract class RsCameraWariumProjectileAimMixin {

    @Redirect(
            method = "execute",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/projectile/Projectile;m_6686_(DDDFF)V"),
            remap = false)
    private static void wariumtactics$applyRemoteCameraProjectileAim(
            Projectile projectile,
            double directionX,
            double directionY,
            double directionZ,
            float velocity,
            float inaccuracy,
            LevelAccessor level,
            double x,
            double y,
            double z,
            BlockState state) {
        Vec3 direction = RsCameraWeaponAimBridge.resolveCameraProjectileDirection(
                level, x, y, z, directionX, directionY, directionZ);
        projectile.shoot(direction.x, direction.y, direction.z, velocity, inaccuracy);
    }
}
