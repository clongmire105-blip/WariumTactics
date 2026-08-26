package com.grenadeMod.mixin;

import com.grenadeMod.compat.WariumExplosionCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Warium's blast routine directly reads and replaces blocks instead of using a
 * vanilla Explosion instance. Track all steel it reaches, then hide selected
 * steel during C4 blasts to preserve C4's reduced steel effectiveness.
 */
@Mixin(targets = "net.mcreator.crustychunks.procedures.WariumExplosionServerProcedure", remap = false)
public abstract class C4SteelBlastResistanceMixin {
    @Redirect(
            method = "execute",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/LevelAccessor;m_8055_(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
            ),
            remap = false
    )
    private static BlockState wariumtactics$trackAndReduceC4SteelDamage(LevelAccessor level, BlockPos pos) {
        return WariumExplosionCompat.trackAndFilterSteelBlock(level, pos, level.getBlockState(pos));
    }
}
