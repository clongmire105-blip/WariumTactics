package com.grenadeMod.mixin;

import com.grenadeMod.compat.ColoredCountermeasureDispenserBlock;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockEntityType.class)
public abstract class CountermeasureBlockEntityTypeMixin {
    private static final ResourceLocation COUNTERMEASURE_TYPE =
            new ResourceLocation("crusty_chunks", "countermeasure_dispenser");

    @Inject(method = "isValid", at = @At("RETURN"), cancellable = true)
    private void wariumTactics$acceptColoredCountermeasures(
            BlockState state, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue() || !(state.getBlock() instanceof ColoredCountermeasureDispenserBlock)) return;

        @SuppressWarnings("unchecked")
        BlockEntityType<?> self = (BlockEntityType<?>)(Object)this;
        ResourceLocation id = ForgeRegistries.BLOCK_ENTITY_TYPES.getKey(self);
        if (COUNTERMEASURE_TYPE.equals(id)) {
            cir.setReturnValue(true);
        }
    }
}
