package com.grenadeMod.mixin;

import com.grenadeMod.compat.illumination.IlluminationOrdnanceCompat;
import net.mcreator.crustychunks.procedures.FlarePistolFireScriptProcedure;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = FlarePistolFireScriptProcedure.class, remap = false)
public abstract class IlluminationFlarePistolFireMixin {
    @Inject(method = "execute", at = @At("HEAD"), cancellable = true, remap = false)
    private static void wariumtactics$fireIlluminationFlare(LevelAccessor world, double x, double y, double z, Entity entity, ItemStack itemstack, CallbackInfo ci) {
        if (world instanceof Level level && IlluminationOrdnanceCompat.handleFlareFire(level, x, y, z, entity, itemstack)) {
            ci.cancel();
        }
    }
}
