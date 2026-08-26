package com.grenadeMod.mixin;

import com.grenadeMod.compat.weapon.QuadAutocannonFireSupport;
import net.mcreator.crustychunks.procedures.LACFireScriptProcedure;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(value = LACFireScriptProcedure.class, remap = false)
public abstract class LACFireScriptQuadVolleyMixin {

    @Redirect(
            method = "execute",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ServerLevel;m_7967_(Lnet/minecraft/world/entity/Entity;)Z"),
            remap = false
    )
    private static boolean wariumtactics$expandQuadVolley(ServerLevel level, Entity entity) {
        return QuadAutocannonFireSupport.addFreshEntity(level, entity);
    }
}
