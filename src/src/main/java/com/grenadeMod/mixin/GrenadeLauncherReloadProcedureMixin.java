package com.grenadeMod.mixin;

import com.grenadeMod.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Target is a class inside another mod jar (Warium / crusty_chunks), so we must NOT attempt
// to remap method names via Minecraft's obfuscation mappings.
@Mixin(value = net.mcreator.crustychunks.procedures.GrenadeLauncherReloadProcedure.class, remap = false)
public class GrenadeLauncherReloadProcedureMixin {

    private static final ResourceLocation GRENADE_LAUNCHER_ID =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "grenade_launcher");
    private static final ResourceLocation BASE_GRENADE_SHELL_ID =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "grenade_shell");
    private static final ResourceLocation BASE_SMOKE_SHELL_ID =
            ResourceLocation.fromNamespaceAndPath("crusty_chunks", "smoke_grenade_shell");

    private static final String NBT_LOADED = "Loaded";
    private static final String NBT_AMMO_TYPE = "AmmoType";

    @Inject(
            method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private static void wt$reload(LevelAccessor world, double x, double y, double z, Entity entity, CallbackInfo ci) {
        if (!(entity instanceof LivingEntity living)) return;

        ItemStack launcher = living.getMainHandItem();
        if (!isGrenadeLauncher(launcher)) {
            launcher = living.getOffhandItem();
            if (!isGrenadeLauncher(launcher)) return;
        }

        ItemStack offhand = living.getOffhandItem();
        // Some Crusty weapons use mainhand item as “gun” and offhand as “ammo”.
        // If launcher is in offhand, use mainhand as ammo instead.
        ItemStack ammoStack = (launcher == living.getOffhandItem()) ? living.getMainHandItem() : offhand;

        CompoundTag tag = launcher.getOrCreateTag();

        // If already loaded, do nothing (let base handle unload if it supports it)
        if (tag.getBoolean(NBT_LOADED)) return;

        int ammoType = -1;

        // Base shells
        if (isItem(ammoStack, BASE_GRENADE_SHELL_ID)) ammoType = 0;
        else if (isItem(ammoStack, BASE_SMOKE_SHELL_ID)) ammoType = 1;

            // Your shells
        else if (ammoStack.getItem() == ModItems.FLASHBANG_SHELL.get()) ammoType = 2;
        else if (ammoStack.getItem() == ModItems.INCENDIARY_GRENADE_SHELL.get()) ammoType = 3;
        else if (ammoStack.getItem() == ModItems.GAS_GRENADE_SHELL.get()) ammoType = 4;

        if (ammoType == -1) return; // not our concern

        // Mark loaded + store ammo type
        tag.putBoolean(NBT_LOADED, true);
        tag.putDouble(NBT_AMMO_TYPE, (double) ammoType);

        // Consume one shell
        ammoStack.shrink(1);

        // We handled reload; prevent base procedure from running and potentially undoing this.
        ci.cancel();
    }

    private static boolean isGrenadeLauncher(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        return stack.getItem() == ForgeRegistries.ITEMS.getValue(GRENADE_LAUNCHER_ID);
    }

    private static boolean isItem(ItemStack stack, ResourceLocation id) {
        if (stack == null || stack.isEmpty()) return false;
        return stack.getItem() == ForgeRegistries.ITEMS.getValue(id);
    }
}
