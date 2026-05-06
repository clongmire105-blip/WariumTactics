package com.grenadeMod.mixin;

import com.grenadeMod.compat.weapon.WariumWeaponBarrelHooks;
import net.mcreator.crustychunks.procedures.MinigunFireScriptProcedure;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(value = MinigunFireScriptProcedure.class, remap = false)
public abstract class MinigunFireScriptProcedureBarrelLengthMixin {

    @ModifyConstant(method = "execute", constant = @Constant(intValue = 2), remap = false)
    private static int wariumtactics$extendMinigunBarrelLength(int original,
                                                               LevelAccessor level,
                                                               double x,
                                                               double y,
                                                               double z,
                                                               BlockState state) {
        return WariumWeaponBarrelHooks.minigunBarrelOffsetOrOriginal(original, level, x, y, z, state);
    }
}
