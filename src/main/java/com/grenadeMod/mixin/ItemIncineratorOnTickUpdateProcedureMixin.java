package com.grenadeMod.mixin;

import com.grenadeMod.compat.fluid.IncineratorFluidHooks;
import net.mcreator.crustychunks.procedures.ItemIncineratorOnTickUpdateProcedure;
import net.minecraft.core.BlockPos;
import net.minecraftforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Replaces Warium's incinerator tick logic so fluids are only destroyed if they are tagged as incineratable.
 */
@Mixin(value = ItemIncineratorOnTickUpdateProcedure.class, remap = false)
public abstract class ItemIncineratorOnTickUpdateProcedureMixin {

    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wariumtactics$restrictFluidIncineration(net.minecraft.world.level.LevelAccessor world, double x, double y, double z, CallbackInfo ci) {
        BlockPos pos = BlockPos.containing(x, y, z);

        if (IncineratorFluidHooks.getItemAmount(world, pos, 0) > 0) {
            IncineratorFluidHooks.clearItemSlot(world, pos, 0);
            IncineratorFluidHooks.playItemIncinerationEffects(world, pos);
        }

        FluidStack tankFluid = IncineratorFluidHooks.getFluid(world, pos, 0);
        if (IncineratorFluidHooks.isIncineratable(tankFluid) && tankFluid.getAmount() > 0) {
            IncineratorFluidHooks.drainFluid(world, pos, 100);
            IncineratorFluidHooks.playFluidIncinerationEffects(world, pos);
        }

        ci.cancel();
    }
}
