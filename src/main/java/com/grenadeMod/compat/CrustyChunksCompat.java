package com.grenadeMod.compat;

import com.grenadeMod.ModItems;
import com.grenadeMod.grenadeMod;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.server.level.ServerPlayer;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class CrustyChunksCompat {

    private static final String CRUSTY_MODID = "crusty_chunks";

    // Items / Blocks
    private static final ResourceLocation MG_BOX_ID =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "machine_gun_box");
    private static final ResourceLocation GRENADE_SHELL_ID =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "grenade_shell");
    private static final ResourceLocation FLASHBANG_SHELL_ID =
            ResourceLocation.fromNamespaceAndPath(grenadeMod.MODID, "flashbang_shell");
    private static final ResourceLocation INCENDIARY_SHELL_ID =
            ResourceLocation.fromNamespaceAndPath(grenadeMod.MODID, "incendiary_grenade_shell");
    private static final ResourceLocation GAS_SHELL_ID =
            ResourceLocation.fromNamespaceAndPath(grenadeMod.MODID, "gas_grenade_shell");
    private static final ResourceLocation SMOKE_SHELL_ID =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "smoke_grenade_shell");
    private static final ResourceLocation HEAVY_MACHINE_GUN_BLOCK_ID =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "heavy_machine_gun");
    private static final ResourceLocation GRENADE_LAUNCHER_ID =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "grenade_launcher");
    private static final ResourceLocation ERADICATOR_ID =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "eradicator");

    private static final net.minecraft.tags.TagKey<Item> BULLET_ARMOR_TAG =
            net.minecraft.tags.TagKey.create(ForgeRegistries.ITEMS.getRegistryKey(), ResourceLocation.fromNamespaceAndPath("crusty_chunks", "bulletarmor"));
    private static final net.minecraft.tags.TagKey<Item> SUPER_BULLET_ARMOR_TAG =
            net.minecraft.tags.TagKey.create(ForgeRegistries.ITEMS.getRegistryKey(), ResourceLocation.fromNamespaceAndPath(grenadeMod.MODID, "super_bullet_armor"));

    // Projectile to spawn (grenade launcher projectile for grenade_shell)
    private static final ResourceLocation IMPACT_GRENADE_PROJECTILE_ID =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "impact_grenade_projectile");
    private static final ResourceLocation INCENDIARY_GRENADE_PROJECTILE_ID =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "incendiary_grenade_projectile");
    private static final ResourceLocation SMOKE_GRENADE_PROJECTILE_ID =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "smoke_impact_grenade");

    // Launcher NBT (confirmed present in Warium’s procedures)
    private static final String GL_LOADED = "Loaded";
    private static final String GL_AMMO_TYPE = "AmmoType"; // double: 0 (HE) or 1 (smoke)

    // Our own launcher tag
    private static final String GL_WT_SHELL = "WT_GLShell"; // "FB" / "IC" / "GS"


    // Casing item we want to suppress ONLY in grenade mode
    private static final ResourceLocation EXTRA_LARGE_CASING_ID =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "extra_large_casing");

    // HMG projectile(s)
    private static final ResourceLocation HMG_EXTRA_LARGE_BULLET_FIRE_ID =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "extra_large_bullet_fire");
    private static final ResourceLocation HMG_MEDIUM_SHOT_ID =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "distantshotmedium");
    private static final ResourceLocation HMG_LARGE_SHOT_ID =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "largeshot");
    private static final ResourceLocation HMG_XL_SHOT_ID =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "autocannonshot");

    // Ammo box NBT keys
    private static final String TAG_AMMO = "Ammo";          // double
    private static final String TAG_AMMO_SIZE = "AmmoSize"; // double

    // HMG block entity persistent keys (Crusty Chunks)
    private static final String BE_LOADED = "Loaded"; // boolean
    private static final String BE_AMMO = "Ammo";     // double

    // Add-on flag: marks that this HMG is loaded with grenade shells (HE)
    private static final String BE_HE_FLAG = "GrenadeShellHE";
    private static final String BE_FLASHBANG_FLAG = "FlashbangShellHE";
    private static final String BE_INCENDIARY_FLAG = "IncendiaryShellHE";
    private static final String BE_GAS_FLAG = "GasShellHE";
    private static final String BE_SMOKE_FLAG = "SmokeShellHE";

    // HE shells settings
    private static final int MAX_HE_SHELLS = 32;
    private static final double AMMO_SIZE_HE = 2.0; // your HE identifier in the box
    private static final double AMMO_SIZE_FLASHBANG = 3.0;
    private static final double AMMO_SIZE_INCENDIARY = 4.0;
    private static final double AMMO_SIZE_GAS = 5.0;
    private static final double AMMO_SIZE_SMOKE = 6.0;

    // Base mod "XL bullet" machine_gun_box ammo-size identifier
    private static final double AMMO_SIZE_XL = 1.0;

    // Grenade speed (match grenade launcher feel)
    private static final double HMG_GRENADE_SPEED = 5.0D;

    // Grenade-mode ROF limiting (only for HE shells)
    private static final String BE_GRENADE_LAST_FIRE_TICK = "GrenadeShellLastFireTick";
    private static final int GRENADE_TICKS_BETWEEN_SHOTS = 4; // 4 ticks => 300 RPM

    // XL duplicate purge window after GRENADE MODE interactions (load/unload)
    private static final String PLAYER_PURGE_TICKS_TAG = "WariumTactics_HmgPurgeXlTicks";
    private static final String PLAYER_XL_BASELINE_TAG = "WariumTactics_HmgXlBaseline";
    private static final int PURGE_WINDOW_TICKS = 40;

    // Grenade launcher fire sound layers (exactly as your procedure)
    private static final ResourceLocation SND_GL_DISTANT =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "medium_small_explosion_distant");
    private static final ResourceLocation SND_GL_BLOOP =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "bloop");
    private static final ResourceLocation SND_GL_AUTOCANNON =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "autocannonshot");

    // Suppress normal HMG firing sounds briefly when grenade-mode fires
    private static final Map<String, Long> GRENADE_SOUND_SUPPRESS_UNTIL = new ConcurrentHashMap<>();
    private static final int SUPPRESS_RADIUS_BLOCKS = 3;
    private static final int SUPPRESS_WINDOW_TICKS = 3;

    // Delayed grenade sound playback (matches queueServerWork(1))
    private static final List<PendingGrenadeSounds> PENDING_SOUNDS = new ArrayList<>();
    private static final Map<ResourceLocation, Long> LAST_SOUND_FLUSH_TICK = new ConcurrentHashMap<>();

    private static final class PendingGrenadeSounds {
        final ResourceLocation dim;
        final long fireTick;
        final BlockPos pos;

        PendingGrenadeSounds(ResourceLocation dim, long fireTick, BlockPos pos) {
            this.dim = dim;
            this.fireTick = fireTick;
            this.pos = pos;
        }
    }

    private static final class EradicatorTargetState {
        final boolean targeted;
        final int eradicatorId;
        final int healthBits;
        final int maxHealthBits;

        private EradicatorTargetState(boolean targeted, int eradicatorId, int healthBits, int maxHealthBits) {
            this.targeted = targeted;
            this.eradicatorId = eradicatorId;
            this.healthBits = healthBits;
            this.maxHealthBits = maxHealthBits;
        }

        static EradicatorTargetState none() {
            return new EradicatorTargetState(false, -1, 0, 0);
        }

        static EradicatorTargetState of(net.minecraft.world.entity.Mob mob) {
            return new EradicatorTargetState(true, mob.getId(), Float.floatToIntBits(mob.getHealth()), Float.floatToIntBits(mob.getMaxHealth()));
        }
    }

    /**
     * Allow loading our shells into crusty_chunks:grenade_launcher.
     * This must run even if CrustyChunks already canceled the event, so receiveCanceled=true.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onGrenadeLauncherRightClick(PlayerInteractEvent.RightClickItem event) {
        if (!ModList.get().isLoaded(CRUSTY_MODID)) return;

        Level level = event.getLevel();
        if (level.isClientSide) return;

        Player player = event.getEntity();

        Item launcherItem = ForgeRegistries.ITEMS.getValue(GRENADE_LAUNCHER_ID);
        if (launcherItem == null) return;

        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();

        ItemStack launcherStack =
                main.getItem() == launcherItem ? main :
                        off.getItem() == launcherItem ? off :
                                ItemStack.EMPTY;

        if (launcherStack.isEmpty()) return;

        // Offhand is where CrustyChunks expects shells
        ItemStack offhand = player.getOffhandItem();

        // Our shells
        Item flash = ModItems.FLASHBANG_SHELL.get();
        Item inc = ModItems.INCENDIARY_GRENADE_SHELL.get();
        Item gas = ModItems.GAS_GRENADE_SHELL.get();

        CompoundTag tag = launcherStack.getOrCreateTag();

        // UNLOAD: if our custom shell is loaded, and offhand empty, drop it and clear state
        if (tag.getBoolean(GL_LOADED) && offhand.isEmpty()) {
            String wt = tag.getString(GL_WT_SHELL);
            if (!wt.isEmpty()) {
                Item drop = null;
                if ("FB".equals(wt)) drop = flash;
                else if ("IC".equals(wt)) drop = inc;
                else if ("GS".equals(wt)) drop = gas;

                if (drop != null) {
                    ItemStack out = new ItemStack(drop, 1);
                    if (!player.getInventory().add(out)) player.drop(out, false);
                }

                tag.putString(GL_WT_SHELL, "");
                tag.putBoolean(GL_LOADED, false);
                tag.putDouble(GL_AMMO_TYPE, 0.0D); // force HE path
                tag.remove("Smoke");              // defensive: some builds use this

                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
            }
            return;
        }

        // LOAD: if not loaded and offhand has one of our shells, mark launcher as loaded
        if (!tag.getBoolean(GL_LOADED)) {
            Item oi = offhand.getItem();
            String wt = null;

            if (oi == flash) wt = "FB";
            else if (oi == inc) wt = "IC";
            else if (oi == gas) wt = "GS";

            if (wt != null) {
                // Make CrustyChunks think it is HE-loaded so its fire procedure proceeds
                tag.putBoolean(GL_LOADED, true);
                tag.putDouble(GL_AMMO_TYPE, 0.0D);
                tag.remove("Smoke");              // defensive: some builds use this
                tag.putString(GL_WT_SHELL, wt);

                offhand.shrink(1);

                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
            }
        }
    }

    /**
     * Swap the base grenade launcher projectile to our shell projectile.
     * receiveCanceled=true helps in case other mods cancel spawn events.
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    public static void onGrenadeLauncherProjectileSpawn(EntityJoinLevelEvent event) {
        if (!ModList.get().isLoaded(CRUSTY_MODID)) return;
        if (!(event.getLevel() instanceof ServerLevel level)) return;

        Entity spawned = event.getEntity();
        ResourceLocation typeId = ForgeRegistries.ENTITY_TYPES.getKey(spawned.getType());
        if (typeId == null) return;

        // Only the grenade launcher’s two possible projectiles
        if (!typeId.equals(IMPACT_GRENADE_PROJECTILE_ID) && !typeId.equals(SMOKE_GRENADE_PROJECTILE_ID)) return;


        if (!(spawned instanceof Projectile oldProj)) return;
        Entity owner = oldProj.getOwner();
        if (!(owner instanceof LivingEntity shooter)) return;

        Item launcherItem = ForgeRegistries.ITEMS.getValue(GRENADE_LAUNCHER_ID);
        if (launcherItem == null) return;

        // Must be holding the grenade launcher
        ItemStack main = shooter.getMainHandItem();
        ItemStack off = shooter.getOffhandItem();
        ItemStack launcherStack = main.getItem() == launcherItem ? main : (off.getItem() == launcherItem ? off : ItemStack.EMPTY);
        if (launcherStack.isEmpty()) return;

        CompoundTag tag = launcherStack.getOrCreateTag();
        String wt = tag.getString(GL_WT_SHELL);
        if (wt.isEmpty()) return; // not our custom load state

        // Cancel base projectile
        event.setCanceled(true);

        Projectile replacement;
        if ("FB".equals(wt)) {
            replacement = new com.grenadeMod.FlashbangShellEntity(level, spawned.getX(), spawned.getY(), spawned.getZ());
        } else if ("IC".equals(wt)) {
            replacement = new com.grenadeMod.IncendiaryGrenadeShellEntity(level, spawned.getX(), spawned.getY(), spawned.getZ());
        } else if ("GS".equals(wt)) {
            replacement = new com.grenadeMod.GasGrenadeShellEntity(level, spawned.getX(), spawned.getY(), spawned.getZ());
        } else {
            return;
        }

        replacement.setPos(spawned.getX(), spawned.getY(), spawned.getZ());
        replacement.setDeltaMovement(spawned.getDeltaMovement());
        replacement.setYRot(spawned.getYRot());
        replacement.setXRot(spawned.getXRot());
        replacement.setOwner(shooter);

        level.addFreshEntity(replacement);

        // Clear our tag so next reload is required (base will manage Loaded itself)
        tag.putString(GL_WT_SHELL, "");
    }


    @SubscribeEvent
    public static void onLivingHurt(net.minecraftforge.event.entity.living.LivingHurtEvent event) {
        if (!ModList.get().isLoaded(CRUSTY_MODID)) return;

        Entity attacker = event.getSource().getDirectEntity();
        if (attacker == null) return;

        ResourceLocation typeId = ForgeRegistries.ENTITY_TYPES.getKey(attacker.getType());
        if (typeId == null) return;

        // Check if the source is a crusty_chunks projectile (bullet)
        if (typeId.getNamespace().equals(CRUSTY_MODID) && (typeId.getPath().contains("bullet") || typeId.getPath().contains("shot"))) {
            LivingEntity victim = event.getEntity();
            ItemStack helmet = victim.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD);
            
            if (!helmet.isEmpty() && (helmet.is(SUPER_BULLET_ARMOR_TAG) || helmet.is(BULLET_ARMOR_TAG))) {
                float reduction = 0.0f;
                if (helmet.is(SUPER_BULLET_ARMOR_TAG)) {
                    // 60% MORE protection than bulletarmor. 
                    // If bulletarmor provides X reduction, SuperBulletArmor provides X * 1.6 reduction.
                    // However, we don't know X exactly. 
                    // Crusty bullets usually deal high damage.
                    // If we assume standard bullet armor is 50%, 60% more would be 80%.
                    // The prompt says "60% more protection than the crusty_chunks:bulletarmor tag provides".
                    // I will reduce the damage by an additional 60% if the helmet is SuperBulletArmor.
                    reduction = 0.60f;
                }
                
                if (reduction > 0) {
                    event.setAmount(event.getAmount() * (1.0f - reduction));
                }
            }
        }
    }

    // ------------------------------------------------------------
    // 1) Ammo box: load shells / unload shells (RIGHT CLICK ITEM)
    // ------------------------------------------------------------
    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!ModList.get().isLoaded(CRUSTY_MODID)) return;

        Player player = event.getEntity();
        InteractionHand usedHand = event.getHand();

        ItemStack usedStack = player.getItemInHand(usedHand);
        ItemStack otherStack = player.getItemInHand(
                usedHand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND
        );

        Item mgBoxItem = ForgeRegistries.ITEMS.getValue(MG_BOX_ID);
        if (mgBoxItem == null) return;
        if (usedStack.getItem() != mgBoxItem) return;

        Item grenadeShellItem = ForgeRegistries.ITEMS.getValue(GRENADE_SHELL_ID);
        if (grenadeShellItem == null) return;

        Item flashbangShellItem = ModItems.FLASHBANG_SHELL.get();
        Item incendiaryShellItem = ModItems.INCENDIARY_GRENADE_SHELL.get();
        Item gasShellItem = ModItems.GAS_GRENADE_SHELL.get();
        Item smokeShellItem = ForgeRegistries.ITEMS.getValue(SMOKE_SHELL_ID);

        CompoundTag tag = usedStack.getOrCreateTag();
        int ammo = (int) Math.floor(tag.getDouble(TAG_AMMO));
        double ammoSize = tag.getDouble(TAG_AMMO_SIZE);

        // LOAD: other hand holds grenade shells
        if (otherStack.getItem() == grenadeShellItem || otherStack.getItem() == flashbangShellItem || otherStack.getItem() == incendiaryShellItem || otherStack.getItem() == gasShellItem || (smokeShellItem != null && otherStack.getItem() == smokeShellItem)) {
            boolean isFlashbang = otherStack.getItem() == flashbangShellItem;
            boolean isIncendiary = otherStack.getItem() == incendiaryShellItem;
            boolean isGas = otherStack.getItem() == gasShellItem;
            boolean isSmoke = smokeShellItem != null && otherStack.getItem() == smokeShellItem;
            double targetSize = isFlashbang ? AMMO_SIZE_FLASHBANG : (isIncendiary ? AMMO_SIZE_INCENDIARY : (isGas ? AMMO_SIZE_GAS : (isSmoke ? AMMO_SIZE_SMOKE : AMMO_SIZE_HE)));

            boolean isEmptyBox = ammo <= 0;
            boolean isSameType = ammoSize == targetSize;

            // Only allow if empty (convert type) OR already same type (top off).
            if (!isEmptyBox && !isSameType) {
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
                return;
            }

            // Convert empty box
            if (isEmptyBox && !isSameType) {
                tag.putDouble(TAG_AMMO, 0.0);
                tag.putDouble(TAG_AMMO_SIZE, targetSize);
                ammoSize = targetSize;
                ammo = 0;
            } else {
                ammo = (int) Math.floor(tag.getDouble(TAG_AMMO));
            }

            int space = MAX_HE_SHELLS - ammo;
            if (space <= 0) {
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
                return;
            }

            int toLoad = Math.min(space, otherStack.getCount());
            if (toLoad <= 0) {
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
                return;
            }

            otherStack.shrink(toLoad);
            tag.putDouble(TAG_AMMO, ammo + toLoad);

            playAmmoBoxReloadSound(player.level(), player.blockPosition());

            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            return;
        }

        // UNLOAD ONE: other hand empty, box is HE or Flashbang or Incendiary or Gas or Smoke, ammo > 0
        if (otherStack.isEmpty() && (ammoSize == AMMO_SIZE_HE || ammoSize == AMMO_SIZE_FLASHBANG || ammoSize == AMMO_SIZE_INCENDIARY || ammoSize == AMMO_SIZE_GAS || ammoSize == AMMO_SIZE_SMOKE) && ammo > 0) {
            if (!player.level().isClientSide) {
                Item itemToDrop;
                if (ammoSize == AMMO_SIZE_FLASHBANG) {
                    itemToDrop = flashbangShellItem;
                } else if (ammoSize == AMMO_SIZE_INCENDIARY) {
                    itemToDrop = incendiaryShellItem;
                } else if (ammoSize == AMMO_SIZE_GAS) {
                    itemToDrop = gasShellItem;
                } else if (ammoSize == AMMO_SIZE_SMOKE) {
                    itemToDrop = smokeShellItem;
                } else {
                    itemToDrop = grenadeShellItem;
                }
                if (itemToDrop != null) {
                    ItemStack shell = new ItemStack(itemToDrop, 1);
                    if (!player.getInventory().add(shell)) player.drop(shell, false);
                    tag.putDouble(TAG_AMMO, ammo - 1);
                }
            }

            playAmmoBoxReloadSound(player.level(), player.blockPosition());

            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            return;
        }

    }

    // ------------------------------------------------------------
    // 2) Ammo box tooltip: show red HE + x/32
    // ------------------------------------------------------------
    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        if (!ModList.get().isLoaded(CRUSTY_MODID)) return;

        ItemStack stack = event.getItemStack();

        Item mgBoxItem = ForgeRegistries.ITEMS.getValue(MG_BOX_ID);
        if (mgBoxItem == null) return;
        if (stack.getItem() != mgBoxItem) return;

        CompoundTag tag = stack.getOrCreateTag();
        double ammoSize = tag.getDouble(TAG_AMMO_SIZE);
        if (ammoSize != AMMO_SIZE_HE && ammoSize != AMMO_SIZE_FLASHBANG && ammoSize != AMMO_SIZE_INCENDIARY && ammoSize != AMMO_SIZE_GAS && ammoSize != AMMO_SIZE_SMOKE) return;

        int ammo = (int) Math.floor(tag.getDouble(TAG_AMMO));
        List<Component> tip = event.getToolTip();

        String label;
        if (ammoSize == AMMO_SIZE_FLASHBANG) {
            label = "FB";
        } else if (ammoSize == AMMO_SIZE_INCENDIARY) {
            label = "IC";
        } else if (ammoSize == AMMO_SIZE_GAS) {
            label = "GAS";
        } else if (ammoSize == AMMO_SIZE_SMOKE) {
            label = "SMK";
        } else {
            label = "HE";
        }
        Component line = Component.literal(label).withStyle(ChatFormatting.RED)
                .append(Component.literal(" " + ammo + "/" + MAX_HE_SHELLS));

        boolean replaced = false;
        for (int i = 0; i < tip.size(); i++) {
            String s = tip.get(i).getString();
            if (s.contains("/") && (s.contains("Large") || s.contains("XL") || s.contains("Medium") || s.matches(".*\\d+\\s*/\\s*\\d+.*"))) {
                tip.set(i, line);
                replaced = true;
                break;
            }
        }
        if (!replaced) tip.add(line);
    }

    // ------------------------------------------------------------
    // 3) HMG load/unload with HE box (purge baseline to remove duplicate XL box)
    // ------------------------------------------------------------
    @SubscribeEvent
    public static void onRightClickHmg(PlayerInteractEvent.RightClickBlock event) {
        if (!ModList.get().isLoaded(CRUSTY_MODID)) return;
        if (event.getHand() != InteractionHand.MAIN_HAND) return;

        Level level = event.getLevel();
        if (level.isClientSide) return;

        Player player = event.getEntity();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);

        Block hmgBlock = ForgeRegistries.BLOCKS.getValue(HEAVY_MACHINE_GUN_BLOCK_ID);
        if (hmgBlock == null) return;
        if (state.getBlock() != hmgBlock) return;

        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return;

        CompoundTag beTag = be.getPersistentData();

        Item mgBoxItem = ForgeRegistries.ITEMS.getValue(MG_BOX_ID);
        if (mgBoxItem == null) return;

        // UNLOAD: grenade-mode only
        boolean isHe = beTag.getBoolean(BE_HE_FLAG);
        boolean isFlashbang = beTag.getBoolean(BE_FLASHBANG_FLAG);
        boolean isIncendiary = beTag.getBoolean(BE_INCENDIARY_FLAG);
        boolean isGas = beTag.getBoolean(BE_GAS_FLAG);
        boolean isSmoke = beTag.getBoolean(BE_SMOKE_FLAG);
        if (player.getMainHandItem().isEmpty()
                && beTag.getBoolean(BE_LOADED)
                && (isHe || isFlashbang || isIncendiary || isGas || isSmoke)) {

            armBaselinePurge(player, mgBoxItem);

            int ammo = (int) Math.floor(beTag.getDouble(BE_AMMO));
            ammo = Mth.clamp(ammo, 0, MAX_HE_SHELLS);

            ItemStack box = new ItemStack(mgBoxItem, 1);
            CompoundTag boxTag = box.getOrCreateTag();
            boxTag.putDouble(TAG_AMMO, ammo);
            double targetSize = isFlashbang ? AMMO_SIZE_FLASHBANG : (isIncendiary ? AMMO_SIZE_INCENDIARY : (isGas ? AMMO_SIZE_GAS : (isSmoke ? AMMO_SIZE_SMOKE : AMMO_SIZE_HE)));
            boxTag.putDouble(TAG_AMMO_SIZE, targetSize);

            if (!player.getInventory().add(box)) player.drop(box, false);

            beTag.putBoolean(BE_LOADED, false);
            beTag.putDouble(BE_AMMO, 0.0);
            beTag.putBoolean(BE_HE_FLAG, false);
            beTag.putBoolean(BE_FLASHBANG_FLAG, false);
            beTag.putBoolean(BE_INCENDIARY_FLAG, false);
            beTag.putBoolean(BE_GAS_FLAG, false);
            beTag.putBoolean(BE_SMOKE_FLAG, false);
            be.setChanged();

            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            return;
        }

        // LOAD: grenade-mode only (HE or Flashbang box)
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty() || held.getItem() != mgBoxItem) return;

        CompoundTag heldTag = held.getOrCreateTag();

        double ammoSize = heldTag.getDouble(TAG_AMMO_SIZE);
        boolean isHeBox = ammoSize == AMMO_SIZE_HE;
        boolean isFlashbangBox = ammoSize == AMMO_SIZE_FLASHBANG;
        boolean isIncendiaryBox = ammoSize == AMMO_SIZE_INCENDIARY;
        boolean isGasBox = ammoSize == AMMO_SIZE_GAS;
        boolean isSmokeBox = ammoSize == AMMO_SIZE_SMOKE;

        if (!isHeBox && !isFlashbangBox && !isIncendiaryBox && !isGasBox && !isSmokeBox) {
            // normal XL mode: do not arm purge, do not interfere
            return;
        }

        armBaselinePurge(player, mgBoxItem);

        int ammo = (int) Math.floor(heldTag.getDouble(TAG_AMMO));
        if (ammo <= 0) return;
        ammo = Math.min(ammo, MAX_HE_SHELLS);

        if (beTag.getBoolean(BE_LOADED)) return;

        beTag.putDouble(BE_AMMO, ammo);
        beTag.putBoolean(BE_LOADED, true);
        beTag.putBoolean(BE_HE_FLAG, isHeBox);
        beTag.putBoolean(BE_FLASHBANG_FLAG, isFlashbangBox);
        beTag.putBoolean(BE_INCENDIARY_FLAG, isIncendiaryBox);
        beTag.putBoolean(BE_GAS_FLAG, isGasBox);
        beTag.putBoolean(BE_SMOKE_FLAG, isSmokeBox);
        beTag.putLong(BE_GRENADE_LAST_FIRE_TICK, 0L);
        be.setChanged();

        held.shrink(1);
        player.getCooldowns().addCooldown(mgBoxItem, 20);

        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    // ------------------------------------------------------------
    // 4) Projectile swap + grenade-only ROF limiting
    // ALSO: Suppress Extra Large Casings ONLY when the HMG is in grenade mode (HE loaded).
    // ------------------------------------------------------------
    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!ModList.get().isLoaded(CRUSTY_MODID)) return;
        if (!(event.getLevel() instanceof ServerLevel level)) return;

        Entity e = event.getEntity();
        if (e == null) return;


        // ---------- HARD SUPPRESS: casings spawned by HMGFireScriptProcedure ----------
        // This does NOT rely on timing. If the casing spawns at/near an HE-loaded HMG, cancel it.
        if (e instanceof ItemEntity itemEnt) {
            ResourceLocation itemKey = ForgeRegistries.ITEMS.getKey(itemEnt.getItem().getItem());

            if (EXTRA_LARGE_CASING_ID.equals(itemKey)) {
                BlockPos cpos = itemEnt.blockPosition();

                // If on a VS ship, cpos might be in shipyard space.
                // findNearestHeLoadedHmg handles a search radius.
                HmgTarget nearHeHmg = findNearestHeLoadedHmg(level, cpos, 2);
                if (nearHeHmg == null) {
                    // Fallback: check above (where the HMG usually is relative to casing spawn)
                    nearHeHmg = findNearestHeLoadedHmg(level, cpos.above(), 1);
                }

                if (nearHeHmg != null) {
                    event.setCanceled(true);
                    return;
                }
            }
        }
        // ---------------------------------------------------------------------------

        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(e.getType());
        if (key == null) return;

        boolean isHmgShot =
                key.equals(HMG_EXTRA_LARGE_BULLET_FIRE_ID) ||
                        key.equals(HMG_MEDIUM_SHOT_ID) ||
                        key.equals(HMG_LARGE_SHOT_ID) ||
                        key.equals(HMG_XL_SHOT_ID);

        if (!isHmgShot) return;

        // Only grenade-mode: must be near an HE-loaded HMG
        HmgTarget tgt = findHeLoadedHmgByMuzzle(level, e.position(), e.getDeltaMovement(), 8);

        if (tgt == null) return;

        boolean isFlashbang = tgt.tag.getBoolean(BE_FLASHBANG_FLAG);
        boolean isIncendiary = tgt.tag.getBoolean(BE_INCENDIARY_FLAG);
        boolean isGas = tgt.tag.getBoolean(BE_GAS_FLAG);
        boolean isSmoke = tgt.tag.getBoolean(BE_SMOKE_FLAG);

        long now = level.getGameTime();
        long last = tgt.tag.getLong(BE_GRENADE_LAST_FIRE_TICK);

        if (now - last < GRENADE_TICKS_BETWEEN_SHOTS) {
            // Too soon: cancel and refund 1 ammo
            event.setCanceled(true);

            int ammo = (int) Math.floor(tgt.tag.getDouble(BE_AMMO));
            ammo = Mth.clamp(ammo + 1, 0, MAX_HE_SHELLS);
            tgt.tag.putDouble(BE_AMMO, ammo);

            tgt.be.setChanged();
            return;
        }

        // Allowed: mark fire tick
        tgt.tag.putLong(BE_GRENADE_LAST_FIRE_TICK, now);
        tgt.be.setChanged();

        // Suppress HMG shot sounds briefly (grenade mode only)
        markSuppressHmgFireSound(level, tgt.pos);

        // Queue grenade-launcher sound layers at +1 tick
        queueGrenadeLauncherSoundLayers(level, tgt.pos);

        // Swap projectile: cancel bullet, spawn grenade
        event.setCanceled(true);

        Entity created;
        if (isFlashbang) {
            created = new com.grenadeMod.FlashbangShellEntity(level, e.getX(), e.getY(), e.getZ());
        } else if (isIncendiary) {
            created = new com.grenadeMod.IncendiaryGrenadeShellEntity(level, e.getX(), e.getY(), e.getZ());
        } else if (isGas) {
            created = new com.grenadeMod.GasGrenadeShellEntity(level, e.getX(), e.getY(), e.getZ());
        } else if (isSmoke) {
            var smokeType = ForgeRegistries.ENTITY_TYPES.getValue(SMOKE_GRENADE_PROJECTILE_ID);
            if (smokeType == null) return;
            created = smokeType.create(level);
        } else {
            var grenadeType = ForgeRegistries.ENTITY_TYPES.getValue(IMPACT_GRENADE_PROJECTILE_ID);
            if (grenadeType == null) return;
            created = grenadeType.create(level);
        }

        if (!(created instanceof Projectile proj)) return;

        proj.setPos(e.getX(), e.getY(), e.getZ());

        if (created instanceof ThrowableItemProjectile throwProj) {
            throwProj.setOwner(null); // Clear owner to prevent self-collision with HMG/User
        }

        Vec3 v = e.getDeltaMovement();
        if (v.lengthSqr() > 1.0E-6) {
            proj.setDeltaMovement(v.normalize().scale(HMG_GRENADE_SPEED));
        } else {
            proj.setDeltaMovement(v);
        }

        proj.setYRot(e.getYRot());
        proj.setXRot(e.getXRot());

        if (e instanceof Projectile oldProj && oldProj.getOwner() != null) {
            proj.setOwner(oldProj.getOwner());
        }

        level.addFreshEntity(proj);
    }

    // ------------------------------------------------------------
    // 4b) Suppress normal HMG firing sounds ONLY during grenade-mode shots
    // ------------------------------------------------------------
    @SubscribeEvent
    public static void onPlayLevelSoundAtPosition(PlayLevelSoundEvent.AtPosition event) {
        if (!ModList.get().isLoaded(CRUSTY_MODID)) return;
        if (!(event.getLevel() instanceof ServerLevel level)) return;

        BlockPos soundPos = BlockPos.containing(event.getPosition().x, event.getPosition().y, event.getPosition().z);
        if (!shouldSuppressAt(level, soundPos)) return;

        ResourceLocation id = soundIdFromEvent(event.getSound());
        if (id == null) {
            event.setCanceled(true);
            return;
        }

        // Allow ONLY grenade launcher layers through
        if (id.equals(SND_GL_DISTANT) || id.equals(SND_GL_BLOOP) || id.equals(SND_GL_AUTOCANNON)) return;

        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onPlayLevelSoundAtEntity(PlayLevelSoundEvent.AtEntity event) {
        if (!ModList.get().isLoaded(CRUSTY_MODID)) return;
        if (!(event.getLevel() instanceof ServerLevel level)) return;

        Entity ent = event.getEntity();
        if (ent == null) return;

        BlockPos soundPos = ent.blockPosition();
        if (!shouldSuppressAt(level, soundPos)) return;

        ResourceLocation id = soundIdFromEvent(event.getSound());
        if (id == null) {
            event.setCanceled(true);
            return;
        }

        // Allow ONLY grenade launcher layers through
        if (id.equals(SND_GL_DISTANT) || id.equals(SND_GL_BLOOP) || id.equals(SND_GL_AUTOCANNON)) return;

        event.setCanceled(true);
    }

    private static ResourceLocation soundIdFromEvent(net.minecraft.core.Holder<SoundEvent> holder) {
        if (holder == null) return null;
        SoundEvent se = holder.value();
        return ForgeRegistries.SOUND_EVENTS.getKey(se);
    }

    // ------------------------------------------------------------
    // 4c) Server tick: (intentionally empty)
    // ------------------------------------------------------------
    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (!ModList.get().isLoaded(CRUSTY_MODID)) return;
        if (event.phase != TickEvent.Phase.END) return;
        // We flush pending sounds in player tick where we have a concrete ServerLevel.
    }

    // ------------------------------------------------------------
    // 5) Baseline XL-duplicate purge (inventory + nearby drops)
    // Also flush pending grenade sounds here because we have a concrete ServerLevel.
    // ------------------------------------------------------------
    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (!ModList.get().isLoaded(CRUSTY_MODID)) return;
        if (event.phase != TickEvent.Phase.END) return;
        if (event.player.level().isClientSide) return;
        if (!(event.player.level() instanceof ServerLevel sl)) return;

        if (shouldFlushPendingGrenadeSounds(sl)) flushPendingGrenadeSounds(sl);
        updateEradicatorTargeting(sl, event.player);

        int ticksLeft = event.player.getPersistentData().getInt(PLAYER_PURGE_TICKS_TAG);
        if (ticksLeft <= 0) return;

        Item mgBoxItem = ForgeRegistries.ITEMS.getValue(MG_BOX_ID);
        if (mgBoxItem == null) return;

        int baseline = event.player.getPersistentData().getInt(PLAYER_XL_BASELINE_TAG);

        boolean shouldRunPurgeSweep = ticksLeft == PURGE_WINDOW_TICKS || ticksLeft <= 2 || Math.floorMod((int) (sl.getGameTime() + event.player.getId()), 5) == 0;
        if (shouldRunPurgeSweep) {
            int currentInv = countXlAmmoBoxesInInventory(event.player, mgBoxItem);
            int currentDrops = countNearbyDroppedXlBoxes(sl, event.player, mgBoxItem, 4.0);
            int currentTotal = currentInv + currentDrops;

            int toRemove = currentTotal - baseline;
            if (toRemove > 0) {
                toRemove = removeXlAmmoBoxesFromInventory(event.player, mgBoxItem, toRemove);
                if (toRemove > 0) {
                    removeNearbyDroppedXlBoxes(sl, event.player, mgBoxItem, 4.0, toRemove);
                }
            }
        }

        ticksLeft--;
        if (ticksLeft <= 0) {
            event.player.getPersistentData().remove(PLAYER_PURGE_TICKS_TAG);
            event.player.getPersistentData().remove(PLAYER_XL_BASELINE_TAG);
        } else {
            event.player.getPersistentData().putInt(PLAYER_PURGE_TICKS_TAG, ticksLeft);
        }
    }

    // ---------------- Grenade launcher sound layer emulation ----------------

    private static void queueGrenadeLauncherSoundLayers(ServerLevel level, BlockPos pos) {
        long playAt = level.getGameTime() + 1;
        PENDING_SOUNDS.add(new PendingGrenadeSounds(level.dimension().location(), playAt, pos));
    }

    private static boolean shouldFlushPendingGrenadeSounds(ServerLevel level) {
        ResourceLocation dim = level.dimension().location();
        long now = level.getGameTime();
        Long last = LAST_SOUND_FLUSH_TICK.put(dim, now);
        return last == null || last != now;
    }

    private static void flushPendingGrenadeSounds(ServerLevel level) {
        long now = level.getGameTime();
        ResourceLocation dim = level.dimension().location();

        Iterator<PendingGrenadeSounds> it = PENDING_SOUNDS.iterator();
        while (it.hasNext()) {
            PendingGrenadeSounds p = it.next();
            if (!p.dim.equals(dim)) continue;
            if (p.fireTick > now) continue;

            playSoundLayer(level, p.pos, SND_GL_DISTANT, 40.0f,
                    (float) Mth.nextDouble(RandomSource.create(), 0.95, 1.5));
            playSoundLayer(level, p.pos, SND_GL_BLOOP, 5.0f,
                    (float) Mth.nextDouble(RandomSource.create(), 0.9, 0.95));
            playSoundLayer(level, p.pos, SND_GL_AUTOCANNON, 15.0f,
                    (float) Mth.nextDouble(RandomSource.create(), 0.85, 0.9));

            it.remove();
        }
    }

    private static void playSoundLayer(ServerLevel level, BlockPos pos, ResourceLocation soundId, float volume, float pitch) {
        SoundEvent se = ForgeRegistries.SOUND_EVENTS.getValue(soundId);
        if (se == null) return;

        level.playSound(null, pos, se, SoundSource.PLAYERS, volume, pitch);
    }

    private static final Map<java.util.UUID, EradicatorTargetState> PLAYER_TARGETED_ERADICATOR_CACHE = new ConcurrentHashMap<>();

    private static void updateEradicatorTargeting(ServerLevel level, Player player) {
        if (Math.floorMod((int) (level.getGameTime() + player.getId()), 20) != 0) return;

        net.minecraft.world.entity.EntityType<?> eradicatorType = ForgeRegistries.ENTITY_TYPES.getValue(ERADICATOR_ID);
        if (eradicatorType == null) return;

        EradicatorTargetState last = PLAYER_TARGETED_ERADICATOR_CACHE.get(player.getUUID());
        EradicatorTargetState current = resolveEradicatorTargetState(level, player, eradicatorType, last);
        if (sameEradicatorState(last, current)) return;

        if (current.targeted) {
            PLAYER_TARGETED_ERADICATOR_CACHE.put(player.getUUID(), current);
        } else {
            PLAYER_TARGETED_ERADICATOR_CACHE.remove(player.getUUID());
        }

        if (player instanceof ServerPlayer sp) {
            ModNetworking.INSTANCE.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> sp),
                    new ModNetworking.EradicatorTargetPacket(current.targeted, current.eradicatorId));

            if (current.targeted) {
                ModNetworking.INSTANCE.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> sp),
                        new ModNetworking.EradicatorStatsPacket(current.eradicatorId,
                                Float.intBitsToFloat(current.healthBits),
                                Float.intBitsToFloat(current.maxHealthBits)));
            }
        }
    }

    private static EradicatorTargetState resolveEradicatorTargetState(ServerLevel level, Player player,
                                                                      net.minecraft.world.entity.EntityType<?> eradicatorType,
                                                                      EradicatorTargetState cached) {
        if (cached != null && cached.targeted) {
            Entity existing = level.getEntity(cached.eradicatorId);
            if (existing instanceof net.minecraft.world.entity.Mob mob
                    && mob.isAlive()
                    && mob.getType() == eradicatorType
                    && mob.getTarget() == player
                    && mob.distanceToSqr(player) <= 64.0D * 64.0D) {
                return EradicatorTargetState.of(mob);
            }
        }

        AABB box = player.getBoundingBox().inflate(64.0D);
        net.minecraft.world.entity.Mob nearest = null;
        double nearestDist = Double.MAX_VALUE;
        for (net.minecraft.world.entity.Mob mob : level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, box,
                m -> m.isAlive() && m.getType() == eradicatorType && m.getTarget() == player)) {
            double dist = mob.distanceToSqr(player);
            if (dist < nearestDist) {
                nearestDist = dist;
                nearest = mob;
            }
        }

        return nearest != null ? EradicatorTargetState.of(nearest) : EradicatorTargetState.none();
    }

    private static boolean sameEradicatorState(EradicatorTargetState a, EradicatorTargetState b) {
        if (a == b) return true;
        if (a == null || b == null) return false;
        return a.targeted == b.targeted
                && a.eradicatorId == b.eradicatorId
                && a.healthBits == b.healthBits
                && a.maxHealthBits == b.maxHealthBits;
    }

    // ---------------- Helpers: baseline purge arming ----------------

    private static void armBaselinePurge(Player player, Item mgBoxItem) {
        int baseline = countXlAmmoBoxesInInventory(player, mgBoxItem);
        player.getPersistentData().putInt(PLAYER_XL_BASELINE_TAG, baseline);
        player.getPersistentData().putInt(PLAYER_PURGE_TICKS_TAG, PURGE_WINDOW_TICKS);
    }

    // ---------------- Helpers: inventory + drops purge ----------------

    private static int countXlAmmoBoxesInInventory(Player player, Item mgBoxItem) {
        int count = 0;
        for (ItemStack s : player.getInventory().items) if (isXlAmmoBox(s, mgBoxItem)) count += s.getCount();
        for (ItemStack s : player.getInventory().offhand) if (isXlAmmoBox(s, mgBoxItem)) count += s.getCount();
        return count;
    }

    private static int removeXlAmmoBoxesFromInventory(Player player, Item mgBoxItem, int toRemove) {
        for (int i = 0; i < player.getInventory().items.size() && toRemove > 0; i++) {
            ItemStack s = player.getInventory().items.get(i);
            if (!isXlAmmoBox(s, mgBoxItem)) continue;

            int removeHere = Math.min(toRemove, s.getCount());
            s.shrink(removeHere);
            toRemove -= removeHere;

            if (s.getCount() <= 0) player.getInventory().items.set(i, ItemStack.EMPTY);
            player.getInventory().setChanged();
        }
        for (int i = 0; i < player.getInventory().offhand.size() && toRemove > 0; i++) {
            ItemStack s = player.getInventory().offhand.get(i);
            if (!isXlAmmoBox(s, mgBoxItem)) continue;

            int removeHere = Math.min(toRemove, s.getCount());
            s.shrink(removeHere);
            toRemove -= removeHere;

            if (s.getCount() <= 0) player.getInventory().offhand.set(i, ItemStack.EMPTY);
            player.getInventory().setChanged();
        }
        return toRemove;
    }

    private static int countNearbyDroppedXlBoxes(ServerLevel level, Player player, Item mgBoxItem, double radius) {
        AABB box = player.getBoundingBox().inflate(radius);
        List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, box);
        int count = 0;
        for (ItemEntity ie : items) {
            ItemStack s = ie.getItem();
            if (isXlAmmoBox(s, mgBoxItem)) count += s.getCount();
        }
        return count;
    }

    private static void removeNearbyDroppedXlBoxes(ServerLevel level, Player player, Item mgBoxItem, double radius, int toRemove) {
        AABB box = player.getBoundingBox().inflate(radius);
        List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, box);

        for (ItemEntity ie : items) {
            if (toRemove <= 0) return;

            ItemStack s = ie.getItem();
            if (!isXlAmmoBox(s, mgBoxItem)) continue;

            int removeHere = Math.min(toRemove, s.getCount());
            s.shrink(removeHere);
            toRemove -= removeHere;

            if (s.isEmpty() || s.getCount() <= 0) {
                ie.discard();
            } else {
                ie.setItem(s);
            }
        }
    }

    private static boolean isXlAmmoBox(ItemStack stack, Item mgBoxItem) {
        if (stack == null || stack.isEmpty()) return false;
        if (stack.getItem() != mgBoxItem) return false;
        CompoundTag t = stack.getTag();
        if (t == null) return false;
        return t.getDouble(TAG_AMMO_SIZE) == AMMO_SIZE_XL;
    }

    // ---------------- Helpers: identify HE-loaded HMG at a position ----------------

    private static boolean isHeLoadedHmgAt(ServerLevel level, BlockPos pos) {
        Block hmgBlock = ForgeRegistries.BLOCKS.getValue(HEAVY_MACHINE_GUN_BLOCK_ID);
        if (hmgBlock == null) return false;

        BlockState st = level.getBlockState(pos);
        if (st.getBlock() != hmgBlock) return false;

        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) return false;

        CompoundTag t = be.getPersistentData();
        // We only suppress casings if the HMG is currently loaded AND flagged as HE/Flashbang/Incendiary/Gas/Smoke mode.
        return t.getBoolean(BE_LOADED) && (t.getBoolean(BE_HE_FLAG) || t.getBoolean(BE_FLASHBANG_FLAG) || t.getBoolean(BE_INCENDIARY_FLAG) || t.getBoolean(BE_GAS_FLAG) || t.getBoolean(BE_SMOKE_FLAG));
    }

    // ---------------- Helpers: find HE-loaded HMG near projectile ----------------

    private static final class HmgTarget {
        final BlockPos pos;
        final BlockEntity be;
        final CompoundTag tag;

        HmgTarget(BlockPos pos, BlockEntity be, CompoundTag tag) {
            this.pos = pos;
            this.be = be;
            this.tag = tag;
        }
    }

    private static HmgTarget findNearestHeLoadedHmg(ServerLevel level, BlockPos center, int r) {
        Block hmgBlock = ForgeRegistries.BLOCKS.getValue(HEAVY_MACHINE_GUN_BLOCK_ID);
        if (hmgBlock == null) return null;

        HmgTarget best = null;
        int bestDist2 = Integer.MAX_VALUE;

        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    BlockPos p = center.offset(dx, dy, dz);
                    BlockState st = level.getBlockState(p);
                    if (st.getBlock() != hmgBlock) continue;

                    BlockEntity be = level.getBlockEntity(p);
                    if (be == null) continue;

                    CompoundTag t = be.getPersistentData();
                    if (!(t.getBoolean(BE_LOADED) && (t.getBoolean(BE_HE_FLAG) || t.getBoolean(BE_FLASHBANG_FLAG) || t.getBoolean(BE_INCENDIARY_FLAG) || t.getBoolean(BE_GAS_FLAG) || t.getBoolean(BE_SMOKE_FLAG)) && t.getDouble(BE_AMMO) > 0)) continue;

                    int dist2 = dx * dx + dy * dy + dz * dz;
                    if (dist2 < bestDist2) {
                        bestDist2 = dist2;
                        best = new HmgTarget(p, be, t);
                    }
                }
            }
        }
        return best;
    }

    // ---------------- Sound suppression helpers ----------------

    private static String suppressKey(ServerLevel level, BlockPos pos) {
        return level.dimension().location().toString() + "|" + pos.asLong();
    }

    private static void markSuppressHmgFireSound(ServerLevel level, BlockPos hmgPos) {
        long until = level.getGameTime() + SUPPRESS_WINDOW_TICKS;
        GRENADE_SOUND_SUPPRESS_UNTIL.put(suppressKey(level, hmgPos), until);
    }

    private static boolean shouldSuppressAt(ServerLevel level, BlockPos soundPos) {
        long now = level.getGameTime();

        for (int dx = -SUPPRESS_RADIUS_BLOCKS; dx <= SUPPRESS_RADIUS_BLOCKS; dx++) {
            for (int dy = -SUPPRESS_RADIUS_BLOCKS; dy <= SUPPRESS_RADIUS_BLOCKS; dy++) {
                for (int dz = -SUPPRESS_RADIUS_BLOCKS; dz <= SUPPRESS_RADIUS_BLOCKS; dz++) {
                    BlockPos p = soundPos.offset(dx, dy, dz);
                    String key = suppressKey(level, p);
                    Long until = GRENADE_SOUND_SUPPRESS_UNTIL.get(key);
                    if (until != null) {
                        if (until >= now) return true;
                        GRENADE_SOUND_SUPPRESS_UNTIL.remove(key);
                    }
                }
            }
        }
        return false;
    }

    // ---------------- Ammo box load/unload sound helper ----------------

    private static void playAmmoBoxReloadSound(Level level, BlockPos pos) {
        if (level == null) return;

        if (level.isClientSide) {
            level.playLocalSound(
                    pos.getX() + 0.5,
                    pos.getY() + 0.5,
                    pos.getZ() + 0.5,
                    SoundEvents.LANTERN_STEP,
                    SoundSource.PLAYERS,
                    1.0f,
                    1.0f,
                    false
            );
        } else {
            level.playSound(
                    null,
                    pos,
                    SoundEvents.LANTERN_STEP,
                    SoundSource.PLAYERS,
                    1.0f,
                    1.0f
            );
        }
    }
    private static HmgTarget findHeLoadedHmgByMuzzle(ServerLevel level, Vec3 projectileSpawn, Vec3 projectileVel, int r) {
        Block hmgBlock = ForgeRegistries.BLOCKS.getValue(HEAVY_MACHINE_GUN_BLOCK_ID);
        if (hmgBlock == null) return null;

        // Optional: require the HMG facing to roughly match projectile travel direction (horizontal).
        Direction shotDir = horizontalDirFromVelocity(projectileVel);

        BlockPos center = BlockPos.containing(projectileSpawn);
        HmgTarget best = null;
        double bestDist2 = Double.MAX_VALUE;

        // Require that the projectile spawn is close to the muzzle of the HE-loaded HMG.
        // Tune if needed. 1.75 blocks is usually generous enough.
        final double MAX_MUZZLE_DIST2 = 1.75 * 1.75;

        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                for (int dz = -r; dz <= r; dz++) {
                    BlockPos p = center.offset(dx, dy, dz);

                    BlockState st = level.getBlockState(p);
                    if (st.getBlock() != hmgBlock) continue;

                    BlockEntity be = level.getBlockEntity(p);
                    if (be == null) continue;

                    CompoundTag t = be.getPersistentData();
                    // Must be HE or Flashbang or Incendiary or Gas or Smoke mode + loaded + has ammo
                    if (!(t.getBoolean(BE_LOADED) && (t.getBoolean(BE_HE_FLAG) || t.getBoolean(BE_FLASHBANG_FLAG) || t.getBoolean(BE_INCENDIARY_FLAG) || t.getBoolean(BE_GAS_FLAG) || t.getBoolean(BE_SMOKE_FLAG)) && t.getDouble(BE_AMMO) > 0)) continue;

                    Direction facing = getBlockFacingSafe(st);

                    // If we can infer projectile direction, require it matches the HMG facing.
                    // This prevents “other gun nearby” mismatches.
                    if (shotDir != null && facing != null && facing.getAxis().isHorizontal()) {
                        if (facing != shotDir) continue;
                    }

                    // Approximate muzzle position: center of block, slightly above ground, 1 block forward.
                    // This matches typical turret gun placement; adjust offsets if your gun spawns bullets differently.
                    Vec3 muzzle = new Vec3(p.getX() + 0.5, p.getY() + 0.7, p.getZ() + 0.5)
                            .add(facing.getStepX() * 1.0, 0.0, facing.getStepZ() * 1.0);

                    double d2 = muzzle.distanceToSqr(projectileSpawn);
                    if (d2 > MAX_MUZZLE_DIST2) continue;

                    if (d2 < bestDist2) {
                        bestDist2 = d2;
                        best = new HmgTarget(p, be, t);
                    }
                }
            }
        }

        return best;
    }

    private static Direction horizontalDirFromVelocity(Vec3 v) {
        if (v == null) return null;
        double xs = v.x * v.x;
        double zs = v.z * v.z;
        if (xs + zs < 1.0e-8) return null;

        if (Math.abs(v.x) >= Math.abs(v.z)) {
            return v.x >= 0 ? Direction.EAST : Direction.WEST;
        } else {
            return v.z >= 0 ? Direction.SOUTH : Direction.NORTH;
        }
    }

    /**
     * Attempts to find a DirectionProperty on the blockstate (covers blocks that use "facing", "horizontal_facing", etc.).
     * Falls back to NORTH if none found.
     */
    private static Direction getBlockFacingSafe(BlockState st) {
        if (st == null) return Direction.NORTH;

        for (Property<?> p : st.getProperties()) {
            if (p instanceof DirectionProperty dp) {
                Direction d = st.getValue(dp);
                if (d != null && d.getAxis().isHorizontal()) return d;
            }
        }
        return Direction.NORTH;
    }

}
