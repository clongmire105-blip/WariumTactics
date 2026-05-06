package com.grenadeMod.mixin;

import com.grenadeMod.compat.fluid.IncineratorFluidHooks;
import net.mcreator.crustychunks.block.entity.ItemIncineratorBlockEntity;
import net.minecraft.core.Direction;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Restricts what fluids may be inserted into Warium's incinerator.
 *
 * Only fluids in the {@code wariumtactics:byebyefluid} tag are accepted.
 */
@Mixin(value = ItemIncineratorBlockEntity.class, remap = false)
public abstract class ItemIncineratorBlockEntityFluidGateMixin {

    @Shadow @Final private FluidTank fluidTank;

    @Inject(method = "getCapability", at = @At("HEAD"), cancellable = true, remap = false)
    private <T> void wariumtactics$restrictIncineratorFluidFill(Capability<T> capability, Direction side, CallbackInfoReturnable<LazyOptional<T>> cir) {
        if (capability == ForgeCapabilities.FLUID_HANDLER) {
            cir.setReturnValue(LazyOptional.of(() -> IncineratorFluidHooks.createRestrictedFillView(this.fluidTank)).cast());
        }
    }
}
