package com.grenadeMod.mixin;

import com.grenadeMod.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Target is a class inside Warium / crusty_chunks, so method names must not be remapped.
@Mixin(value = net.mcreator.crustychunks.procedures.GrenadeLauncherReloadProcedure.class, remap = false)
public class GrenadeLauncherReloadProcedureMixin {

    private static final ResourceLocation GRENADE_LAUNCHER_ID =
            new ResourceLocation("crusty_chunks", "grenade_launcher");
    private static final ResourceLocation RELOAD_SOUND_ID =
            new ResourceLocation("crusty_chunks", "revolverreload");

    private static final String NBT_LOADED = "Loaded";
    private static final String NBT_AMMO_TYPE = "AmmoType";
    private static final String NBT_WT_SHELL = "WT_ShellType";

    private static final int AMMO_FLASHBANG = 2;
    private static final int AMMO_INCENDIARY = 3;
    private static final int AMMO_GAS = 4;

    @Inject(
            method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private static void wt$reload(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (!(entity instanceof LivingEntity living)) return;

        ItemStack launcher = living.getMainHandItem();
        boolean launcherInMain = true;
        if (!isGrenadeLauncher(launcher)) {
            launcher = living.getOffhandItem();
            launcherInMain = false;
            if (!isGrenadeLauncher(launcher)) return;
        }

        ItemStack ammoStack = launcherInMain ? living.getOffhandItem() : living.getMainHandItem();
        CompoundTag tag = launcher.getOrCreateTag();

        if (tag.getBoolean(NBT_LOADED)) {
            Item loadedCustomShell = shellForAmmoType((int) tag.getDouble(NBT_AMMO_TYPE));
            if (loadedCustomShell == null) {
                String wtShell = tag.getString(NBT_WT_SHELL);
                loadedCustomShell = shellForLegacyType(wtShell);
            }

            // Base Warium already knows how to unload its own HE/smoke shell types. Only intercept ours.
            if (loadedCustomShell == null) return;

            // Match Warium's pattern: unload only when the opposite hand is empty.
            if (!ammoStack.isEmpty()) return;

            if (world instanceof ServerLevel server) {
                ItemEntity dropped = new ItemEntity(server, x, y, z, new ItemStack(loadedCustomShell));
                dropped.setPickUpDelay(10);
                server.addFreshEntity(dropped);
            }

            clearLoadedState(tag);
            tag.putString(NBT_WT_SHELL, "");
            tag.putString("geckoAnim", "Reload");
            playReloadSound(world, x, y, z);
            applyCooldown(living, launcher, 40);
            ci.cancel();
            return;
        }

        int ammoType = ammoTypeForStack(ammoStack);
        if (ammoType == -1) return;

        tag.putBoolean(NBT_LOADED, true);
        tag.putDouble(NBT_AMMO_TYPE, (double) ammoType);
        tag.putString(NBT_WT_SHELL, legacyTypeForAmmoType(ammoType));
        tag.putString("geckoAnim", "Reload");

        ammoStack.shrink(1);
        playReloadSound(world, x, y, z);
        applyCooldown(living, launcher, 50);

        // We handled reload; prevent base procedure from rejecting or rewriting the custom ammo type.
        ci.cancel();
    }

    private static int ammoTypeForStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return -1;
        if (stack.getItem() == ModItems.FLASHBANG_SHELL.get()) return AMMO_FLASHBANG;
        if (stack.getItem() == ModItems.INCENDIARY_GRENADE_SHELL.get()) return AMMO_INCENDIARY;
        if (stack.getItem() == ModItems.GAS_GRENADE_SHELL.get()) return AMMO_GAS;
        return -1;
    }

    private static Item shellForAmmoType(int ammoType) {
        if (ammoType == AMMO_FLASHBANG) return ModItems.FLASHBANG_SHELL.get();
        if (ammoType == AMMO_INCENDIARY) return ModItems.INCENDIARY_GRENADE_SHELL.get();
        if (ammoType == AMMO_GAS) return ModItems.GAS_GRENADE_SHELL.get();
        return null;
    }

    private static String legacyTypeForAmmoType(int ammoType) {
        if (ammoType == AMMO_FLASHBANG) return "FB";
        if (ammoType == AMMO_INCENDIARY) return "IC";
        if (ammoType == AMMO_GAS) return "GS";
        return "";
    }

    private static Item shellForLegacyType(String type) {
        if ("FB".equals(type)) return ModItems.FLASHBANG_SHELL.get();
        if ("IC".equals(type)) return ModItems.INCENDIARY_GRENADE_SHELL.get();
        if ("GS".equals(type)) return ModItems.GAS_GRENADE_SHELL.get();
        return null;
    }

    private static void clearLoadedState(CompoundTag tag) {
        tag.putBoolean(NBT_LOADED, false);
        tag.putDouble(NBT_AMMO_TYPE, 0.0D);
    }

    private static void applyCooldown(LivingEntity living, ItemStack launcher, int ticks) {
        if (living instanceof Player player) {
            player.getCooldowns().addCooldown(launcher.getItem(), ticks);
        }
    }

    private static void playReloadSound(LevelAccessor world, double x, double y, double z) {
        if (!(world instanceof Level level)) return;
        SoundEvent sound = ForgeRegistries.SOUND_EVENTS.getValue(RELOAD_SOUND_ID);
        if (sound == null) return;
        if (!level.isClientSide) {
            level.playSound(null, BlockPos.containing(x, y, z), sound, SoundSource.NEUTRAL, 1.0F, 0.8F);
        } else {
            level.playLocalSound(x, y, z, sound, SoundSource.NEUTRAL, 1.0F, 0.8F, false);
        }
    }

    private static boolean isGrenadeLauncher(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        return stack.getItem() == ForgeRegistries.ITEMS.getValue(GRENADE_LAUNCHER_ID);
    }

}
