package com.grenadeMod.mixin;

import com.grenadeMod.compat.weapon.WariumWeaponBarrelHooks;
import net.mcreator.crustychunks.procedures.LMGFireScriptBlockProcedure;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(value = LMGFireScriptBlockProcedure.class, remap = false)
public abstract class LMGFireScriptBlockProcedureBarrelLengthMixin {

    @ModifyConstant(method = "execute", constant = @Constant(intValue = 2), remap = false)
    private static int wariumtactics$extendLightMachineGunBarrelLength(int original,
                                                                       LevelAccessor level,
                                                                       double x,
                                                                       double y,
                                                                       double z,
                                                                       BlockState state) {
        return WariumWeaponBarrelHooks.mgBarrelOffsetOrOriginal(original, level, x, y, z, state);
    }
}
