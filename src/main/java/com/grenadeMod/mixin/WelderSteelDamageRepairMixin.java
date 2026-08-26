package com.grenadeMod.mixin;

import com.grenadeMod.compat.SteelDamageSavedData;
import com.grenadeMod.compat.WariumExplosionCompat;
import net.mcreator.crustychunks.procedures.WelderRightclickedOnBlockProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashMap;
import java.util.Map;

@Mixin(value = WelderRightclickedOnBlockProcedure.class, remap = false)
public abstract class WelderSteelDamageRepairMixin {
    @Unique
    private static final ThreadLocal<Map<Long, Integer>> WARIUMTACTICS$DAMAGE_BEFORE =
            ThreadLocal.withInitial(HashMap::new);

    @Inject(method = "execute", at = @At("HEAD"), remap = false)
    private static void wariumtactics$captureSteelDamage(LevelAccessor world,
                                                         double x,
                                                         double y,
                                                         double z,
                                                         Entity entity,
                                                         ItemStack itemstack,
                                                         CallbackInfo ci) {
        Map<Long, Integer> before = WARIUMTACTICS$DAMAGE_BEFORE.get();
        before.clear();
        if (!(world instanceof ServerLevel level)) return;

        for (int offsetY = -1; offsetY <= 1; offsetY++) {
            for (int offsetX = -1; offsetX <= 1; offsetX++) {
                for (int offsetZ = -1; offsetZ <= 1; offsetZ++) {
                    BlockPos pos = BlockPos.containing(x + offsetX, y + offsetY, z + offsetZ);
                    BlockState state = level.getBlockState(pos);
                    if (!WariumExplosionCompat.isWariumSteel(state)) continue;
                    Integer damage = wariumtactics$getDamage(state);
                    if (damage != null) {
                        before.put(pos.asLong(), damage);
                    }
                }
            }
        }
    }

    @Inject(method = "execute", at = @At("RETURN"), remap = false)
    private static void wariumtactics$repairSteelOverlay(LevelAccessor world,
                                                         double x,
                                                         double y,
                                                         double z,
                                                         Entity entity,
                                                         ItemStack itemstack,
                                                         CallbackInfo ci) {
        Map<Long, Integer> before = WARIUMTACTICS$DAMAGE_BEFORE.get();
        try {
            if (!(world instanceof ServerLevel level) || before.isEmpty()) return;

            before.forEach((key, oldDamage) -> {
                BlockPos pos = BlockPos.of(key);
                BlockState repairedState = level.getBlockState(pos);
                if (!WariumExplosionCompat.isWariumSteel(repairedState)) return;
                Integer newDamage = wariumtactics$getDamage(repairedState);
                if (newDamage != null && newDamage < oldDamage) {
                    SteelDamageSavedData.syncFromBlock(level, pos);
                }
            });
        } finally {
            before.clear();
            WARIUMTACTICS$DAMAGE_BEFORE.remove();
        }
    }

    @Unique
    private static Integer wariumtactics$getDamage(BlockState state) {
        Property<?> property = state.getBlock().getStateDefinition().getProperty("damage");
        if (property instanceof IntegerProperty damageProperty) {
            return state.getValue(damageProperty);
        }
        return null;
    }
}
