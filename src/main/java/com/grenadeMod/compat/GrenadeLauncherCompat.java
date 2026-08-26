package com.grenadeMod.compat;

import com.grenadeMod.FlashbangShellEntity;
import com.grenadeMod.GasGrenadeShellEntity;
import com.grenadeMod.IncendiaryGrenadeShellEntity;
import com.grenadeMod.grenadeMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Legacy safety net for older saves/patches that loaded a Tactics grenade shell with WT_ShellType but
 * left Warium's AmmoType as a vanilla value. The primary path is now the Warium reload/fire mixins.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class GrenadeLauncherCompat {

    private static final String CRUSTY_MODID = "crusty_chunks";

    private static final ResourceLocation GRENADE_LAUNCHER_ID =
            new ResourceLocation("crusty_chunks", "grenade_launcher");

    private static final ResourceLocation IMPACT_GRENADE_PROJECTILE_ID =
            new ResourceLocation("crusty_chunks", "impact_grenade_projectile");
    private static final ResourceLocation SMOKE_IMPACT_GRENADE_PROJECTILE_ID =
            new ResourceLocation("crusty_chunks", "smoke_impact_grenade");

    private static final String NBT_WT_SHELL = "WT_ShellType"; // "FB" / "IC" / "GS"

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!ModList.get().isLoaded(CRUSTY_MODID)) return;
        if (!(event.getLevel() instanceof ServerLevel level)) return;

        Entity spawned = event.getEntity();
        ResourceLocation typeId = ForgeRegistries.ENTITY_TYPES.getKey(spawned.getType());
        if (typeId == null) return;
        if (!typeId.equals(IMPACT_GRENADE_PROJECTILE_ID) && !typeId.equals(SMOKE_IMPACT_GRENADE_PROJECTILE_ID)) return;
        if (!(spawned instanceof Projectile projectile)) return;
        if (!(projectile.getOwner() instanceof LivingEntity shooter)) return;

        Item launcherItem = ForgeRegistries.ITEMS.getValue(GRENADE_LAUNCHER_ID);
        if (launcherItem == null) return;

        ItemStack launcher = shooter.getMainHandItem();
        if (launcher.getItem() != launcherItem) launcher = shooter.getOffhandItem();
        if (launcher.getItem() != launcherItem) return;

        CompoundTag tag = launcher.getOrCreateTag();
        String shell = tag.getString(NBT_WT_SHELL);
        if (shell.isEmpty()) return;

        Projectile replacement = createReplacement(shell, level, shooter);
        if (replacement == null) return;

        event.setCanceled(true);
        replacement.setPos(spawned.getX(), spawned.getY(), spawned.getZ());
        Vec3 velocity = spawned.getDeltaMovement();
        replacement.setDeltaMovement(velocity);
        level.addFreshEntity(replacement);

        tag.putString(NBT_WT_SHELL, "");
    }

    private static Projectile createReplacement(String shell, ServerLevel level, LivingEntity shooter) {
        if ("FB".equals(shell)) return new FlashbangShellEntity(level, shooter);
        if ("IC".equals(shell)) return new IncendiaryGrenadeShellEntity(level, shooter);
        if ("GS".equals(shell)) return new GasGrenadeShellEntity(level, shooter);
        return null;
    }
}
