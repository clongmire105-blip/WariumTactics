package com.grenadeMod.compat;

import com.grenadeMod.GasGrenadeShellEntity;
import com.grenadeMod.FlashbangShellEntity;
import com.grenadeMod.IncendiaryGrenadeShellEntity;
import com.grenadeMod.ModItems;
import com.grenadeMod.grenadeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class GrenadeLauncherCompat {

    // Base mod
    private static final String CRUSTY_MODID = "crusty_chunks";

    private static final ResourceLocation GRENADE_LAUNCHER_ID =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "grenade_launcher");
    private static final ResourceLocation BASE_GRENADE_SHELL_ID =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "grenade_shell");

    // Base projectile types spawned by the launcher (we'll swap these)
    private static final ResourceLocation IMPACT_GRENADE_PROJECTILE_ID =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "impact_grenade_projectile");
    private static final ResourceLocation SMOKE_IMPACT_GRENADE_PROJECTILE_ID =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "smoke_impact_grenade");

    // Launcher NBT (base mod)
    private static final String NBT_LOADED = "Loaded";
    private static final String NBT_AMMO_TYPE = "AmmoType"; // double, base expects 0 or 1

    // Our own NBT for shell selection
    private static final String NBT_WT_SHELL = "WT_ShellType"; // "FB" / "IC" / "GS"

    // ------------------------------------------------------------
    // 1) Reload support: allow loading our shells into grenade launcher
    // ------------------------------------------------------------
    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!ModList.get().isLoaded(CRUSTY_MODID)) return;

        Level level = event.getLevel();
        if (level.isClientSide) return;

        Item launcherItem = ForgeRegistries.ITEMS.getValue(GRENADE_LAUNCHER_ID);
        if (launcherItem == null) return;

        ItemStack used = event.getItemStack();
        if (used.getItem() != launcherItem) return;

        // Offhand is how Crusty Chunks does ammo for the launcher
        ItemStack offhand = event.getEntity().getOffhandItem();
        if (event.getHand() != InteractionHand.MAIN_HAND) return;

        Item flash = ModItems.FLASHBANG_SHELL.get();
        Item inc = ModItems.INCENDIARY_GRENADE_SHELL.get();
        Item gas = ModItems.GAS_GRENADE_SHELL.get();

        CompoundTag tag = used.getOrCreateTag();

        // If loaded and offhand is empty -> unload our shell item (base only unloads HE/smoke)
        if (tag.getBoolean(NBT_LOADED) && offhand.isEmpty()) {
            String wt = tag.getString(NBT_WT_SHELL);
            if (!wt.isEmpty()) {
                Item drop;
                if ("FB".equals(wt)) drop = flash;
                else if ("IC".equals(wt)) drop = inc;
                else if ("GS".equals(wt)) drop = gas;
                else drop = null;

                if (drop != null && level instanceof ServerLevel server) {
                    ItemEntity it = new ItemEntity(server,
                            event.getEntity().getX(), event.getEntity().getY(), event.getEntity().getZ(),
                            new ItemStack(drop, 1));
                    it.setPickUpDelay(10);
                    server.addFreshEntity(it);
                }

                // Clear our state; base reload proc will also clear Loaded when it runs, but we must handle our own tag.
                tag.putString(NBT_WT_SHELL, "");
                tag.putBoolean(NBT_LOADED, false);
                tag.putDouble(NBT_AMMO_TYPE, 0.0D);

                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
            }
            return;
        }

        // If not loaded and offhand holds our shell -> mark as loaded and remember type
        if (!tag.getBoolean(NBT_LOADED)) {
            Item oi = offhand.getItem();
            String wt = null;
            if (oi == flash) wt = "FB";
            else if (oi == inc) wt = "IC";
            else if (oi == gas) wt = "GS";

            if (wt != null) {
                // Base launcher only knows AmmoType 0 or 1. Use 0 so the fire proc proceeds.
                tag.putBoolean(NBT_LOADED, true);
                tag.putDouble(NBT_AMMO_TYPE, 0.0D);
                tag.putString(NBT_WT_SHELL, wt);

                offhand.shrink(1);

                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
            }
        }
    }

    // ------------------------------------------------------------
    // 2) Fire support: swap the base projectile to our projectile
    // ------------------------------------------------------------
    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!ModList.get().isLoaded(CRUSTY_MODID)) return;
        if (!(event.getLevel() instanceof ServerLevel level)) return;

        Entity spawned = event.getEntity();
        ResourceLocation typeId = ForgeRegistries.ENTITY_TYPES.getKey(spawned.getType());
        if (typeId == null) return;

        // Only care about the launcher-spawned projectile types
        if (!typeId.equals(IMPACT_GRENADE_PROJECTILE_ID) && !typeId.equals(SMOKE_IMPACT_GRENADE_PROJECTILE_ID)) return;

        // We need the shooter to decide what to swap to
        if (!(spawned instanceof Projectile proj)) return;
        Entity owner = proj.getOwner();
        if (!(owner instanceof LivingEntity shooter)) return;

        Item launcherItem = ForgeRegistries.ITEMS.getValue(GRENADE_LAUNCHER_ID);
        if (launcherItem == null) return;

        ItemStack main = shooter.getMainHandItem();
        if (main.getItem() != launcherItem) return;

        CompoundTag tag = main.getOrCreateTag();
        String wt = tag.getString(NBT_WT_SHELL);
        if (wt.isEmpty()) return; // not our custom loaded state

        // Cancel base projectile
        event.setCanceled(true);

        // Spawn our shell projectile with the same velocity and position
        Projectile replacement;
        if ("FB".equals(wt)) {
            replacement = new FlashbangShellEntity(level, spawned.getX(), spawned.getY(), spawned.getZ());
        } else if ("IC".equals(wt)) {
            replacement = new IncendiaryGrenadeShellEntity(level, spawned.getX(), spawned.getY(), spawned.getZ());
        } else if ("GS".equals(wt)) {
            replacement = new GasGrenadeShellEntity(level, spawned.getX(), spawned.getY(), spawned.getZ());
        } else {
            return;
        }

        replacement.setPos(spawned.getX(), spawned.getY(), spawned.getZ());

        Vec3 v = spawned.getDeltaMovement();
        replacement.setDeltaMovement(v);

        level.addFreshEntity(replacement);

        // Clear our shell selection; base fire proc will clear Loaded shortly, but we must clear our own tag now.
        tag.putString(NBT_WT_SHELL, "");
    }
}
