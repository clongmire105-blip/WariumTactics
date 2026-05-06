package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;
import net.mcreator.crustychunks.entity.SmallFlakShellProjectileEntity;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class SmallFlakImpactHandler {
    private SmallFlakImpactHandler() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (!(event.getProjectile() instanceof SmallFlakShellProjectileEntity projectile)) {
            return;
        }

        if (!SmallFlakBurstSupport.isMarked(projectile)) {
            return;
        }

        if (SmallFlakBurstSupport.handlePreciseImpact(projectile.level(), event.getRayTraceResult().getLocation(), projectile, event.getRayTraceResult())) {
            event.setCanceled(true);
        }
    }
}
