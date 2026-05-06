package com.grenadeMod.mixin;

import com.grenadeMod.compat.RotorPerformanceHooks;
import net.mcreator.valkyrienwarium.entity.HeliEffectEntity;
import net.mcreator.valkyrienwarium.procedures.LargeHeliRotorScriptProcedure;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

@Mixin(value = LargeHeliRotorScriptProcedure.class, remap = false)
public abstract class LargeHeliRotorScriptProcedureMixin {

    @Redirect(
            method = "execute",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/LevelAccessor;m_8055_(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;", ordinal = 0),
            require = 0,
            remap = false
    )
    private static BlockState wariumtactics$cacheLargeRotorObstructionScan(LevelAccessor level, net.minecraft.core.BlockPos pos, LevelAccessor world, double x, double y, double z, BlockState state) {
        return RotorPerformanceHooks.largeRotorScanState(level, x, y, z, pos);
    }

    @Redirect(
            method = "execute",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;m_8767_(Lnet/minecraft/core/particles/ParticleOptions;DDDIDDDD)I"),
            require = 0,
            remap = false
    )
    private static int wariumtactics$maybeSkipRotorObstructionParticles(ServerLevel level, ParticleOptions particle, double x, double y, double z, int count, double dx, double dy, double dz, double speed) {
        if (!RotorPerformanceHooks.shouldEmitObstructionParticle()) {
            return 0;
        }
        return level.sendParticles(particle, x, y, z, count, dx, dy, dz, speed);
    }

    @Redirect(
            method = "execute",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;m_7967_(Lnet/minecraft/world/entity/Entity;)Z"),
            require = 0,
            remap = false
    )
    private static boolean wariumtactics$maybeSkipHeliEffectSpawn(ServerLevel level, Entity entity) {
        if (RotorPerformanceHooks.disableHeliEffectEntity() && entity instanceof HeliEffectEntity) {
            return false;
        }
        return level.addFreshEntity(entity);
    }

    @Redirect(
            method = "execute",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/LevelAccessor;m_6443_(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"),
            require = 0,
            remap = false
    )
    private static <T extends Entity> List<T> wariumtactics$maybeSkipHeliEffectLookup(LevelAccessor level, Class<T> entityClass, AABB area, Predicate<? super T> predicate) {
        if (RotorPerformanceHooks.disableHeliEffectEntity()) {
            return Collections.emptyList();
        }
        if (level instanceof Level actualLevel) {
            return actualLevel.getEntitiesOfClass(entityClass, area, predicate);
        }
        return Collections.emptyList();
    }
}
