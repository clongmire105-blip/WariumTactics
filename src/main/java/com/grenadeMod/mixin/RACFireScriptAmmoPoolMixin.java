package com.grenadeMod.mixin;

import com.grenadeMod.compat.AutocannonDrumAmmoPool;
import com.grenadeMod.compat.SmallFlakAutocannonCompat;
import com.grenadeMod.config.WariumTacticsServerConfig;
import net.mcreator.crustychunks.procedures.RACFireScriptProcedure;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Rotary autocannon support hooks:
 * - consolidates/pipelines adjacent feeder drums before each stock Warium fire call
 * - pushes/pops our small-flak context
 * - re-enters Warium's own fire procedure extra times in the same tick to achieve
 *   configurable multi-shot RPM (e.g. 5 rounds/tick = 6000 RPM)
 *
 * We deliberately re-use Warium's own execute() method for the extra shots instead of
 * hand-spawning custom projectiles. That keeps ammo type handling, tracer choice,
 * muzzle logic, and any other stock side effects aligned with the live Warium code path.
 */
@Mixin(value = RACFireScriptProcedure.class, remap = false)
public class RACFireScriptAmmoPoolMixin {

    /** Guards the extra per-tick burst loop from recursively re-triggering itself. */
    private static final ThreadLocal<Boolean> WARIUMTACTICS_INTERNAL_BURST = ThreadLocal.withInitial(() -> false);

    @Inject(method = "execute", at = @At("HEAD"), remap = false)
    private static void wariumtactics$consolidateDrums(LevelAccessor world, double x, double y, double z, BlockState blockstate, CallbackInfo ci) {
        AutocannonDrumAmmoPool.refillFeeder(world, x, y, z, 200);
        if (world instanceof net.minecraft.world.level.Level level) {
            SmallFlakAutocannonCompat.pushFireContext(level, BlockPos.containing(x, y, z));
        }
    }

    @Inject(method = "execute", at = @At("RETURN"), remap = false)
    private static void wariumtactics$extraRacShots(LevelAccessor world, double x, double y, double z, BlockState blockstate, CallbackInfo ci) {
        boolean startedBurst = false;
        try {
            if (!world.isClientSide() && !WARIUMTACTICS_INTERNAL_BURST.get()) {
                int roundsPerTick = 1;
                try {
                    roundsPerTick = Math.max(1, WariumTacticsServerConfig.ROTARY_AUTOCANNON_ROUNDS_PER_TICK.get());
                } catch (Throwable ignored) {
                }

                if (roundsPerTick > 1) {
                    WARIUMTACTICS_INTERNAL_BURST.set(true);
                    startedBurst = true;

                    for (int i = 1; i < roundsPerTick; i++) {
                        // Re-run Warium's own firing procedure immediately in the same tick.
                        // Stock Warium resets its "fired" latch at the top of execute(), so
                        // each internal call can produce one more real projectile this tick.
                        RACFireScriptProcedure.execute(world, x, y, z, blockstate);
                    }
                }
            }
        } finally {
            if (world instanceof net.minecraft.world.level.Level) {
                SmallFlakAutocannonCompat.popFireContext();
            }
            if (startedBurst) {
                WARIUMTACTICS_INTERNAL_BURST.set(false);
                WARIUMTACTICS_INTERNAL_BURST.remove();
            }
        }
    }
}
