package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;
import com.wariumapi.ballistics.ImpactContext;
import com.wariumapi.event.ProjectileImpactEvent;
import net.mcreator.crustychunks.entity.RocketEntity;
import net.mcreator.crustychunks.entity.StrikeSpearProjectileEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.Level.ExplosionInteraction;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Heavy Strike Spear impact override.
 *
 * We don't patch Warium's projectile classes directly.
 * Instead we use the Warium API's ballistics impact event to suppress the default
 * warhead explosion and replace it with a larger detonation when the missile is
 * marked as our variant.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class HeavyStrikeWarheadImpactHandler {

    private static final String NBT_FLAG = "WT_HeavyStrike";

    private HeavyStrikeWarheadImpactHandler() {}

    @SubscribeEvent
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        ImpactContext ctx = event.getContext();
        Entity proj = ctx.projectile();

        // Our heavy strike can be either the stock Strike Spear (older route) or a RocketEntity (guided route).
        if (!(proj instanceof StrikeSpearProjectileEntity) && !(proj instanceof RocketEntity)) return;

        if (!proj.getPersistentData().getBoolean(NBT_FLAG)) {
            return;
        }

        Level level = ctx.level();
        if (level.isClientSide) {
            return;
        }

        // Prevent the default Warium explosion from triggering.
        event.getImpactResult().setExplosionTriggered(false);

        Vec3 hit = ctx.hitPos();

        // Heavier detonation than stock strike spear.
        // Two-layer blast: one that breaks blocks and one "visual" blast without block damage.
        level.explode(null, hit.x, hit.y, hit.z, 8.0f, ExplosionInteraction.TNT);
        level.explode(null, hit.x, hit.y, hit.z, 12.0f, ExplosionInteraction.NONE);

        // Ensure the projectile is gone.
        proj.discard();
    }
}
