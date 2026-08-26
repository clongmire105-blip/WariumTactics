package com.grenadeMod.mixin;

import com.grenadeMod.compat.illumination.IlluminationOrdnanceCompat;
import net.mcreator.crustychunks.procedures.FlareReloadScriptProcedure;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = FlareReloadScriptProcedure.class, remap = false)
public abstract class IlluminationFlareReloadMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wariumtactics$illuminationFlareReload(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (!(world instanceof Level level) || !(entity instanceof LivingEntity living)) {
            return;
        }
        ItemStack mainhand = living.getItemInHand(InteractionHand.MAIN_HAND);
        ItemStack offhand = living.getItemInHand(InteractionHand.OFF_HAND);
        if (IlluminationOrdnanceCompat.handleFlareReload(level, entity, mainhand, offhand)) {
            ci.cancel();
        }
    }
}
