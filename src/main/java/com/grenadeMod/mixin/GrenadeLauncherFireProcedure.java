package com.grenadeMod.mixin;

import com.grenadeMod.FlashbangShellEntity;
import com.grenadeMod.GasGrenadeShellEntity;
import com.grenadeMod.IncendiaryGrenadeShellEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Target is a class inside Warium / crusty_chunks, so method names must not be remapped.
@Mixin(value = net.mcreator.crustychunks.procedures.GrenadeLauncherFireProcedure.class, remap = false)
public class GrenadeLauncherFireProcedure {

    private static final String NBT_LOADED = "Loaded";
    private static final String NBT_AMMO_TYPE = "AmmoType";
    private static final String NBT_WT_SHELL = "WT_ShellType";

    private static final int AMMO_FLASHBANG = 2;
    private static final int AMMO_INCENDIARY = 3;
    private static final int AMMO_GAS = 4;

    private static final float MUZZLE_VELOCITY = 3.5F;

    private static final ResourceLocation BLOOP_SOUND_ID = new ResourceLocation("crusty_chunks", "bloop");
    private static final ResourceLocation SHOT_SOUND_ID = new ResourceLocation("crusty_chunks", "autocannonshot");
    private static final ResourceLocation DISTANT_SOUND_ID = new ResourceLocation("crusty_chunks", "explosionsmallfar");

    @Inject(
            method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private static void wt$fire(LevelAccessor world, double x, double y, double z, Entity entity, ItemStack itemstack, CallbackInfo ci) {
        if (!(world instanceof ServerLevel level)) return;
        if (!(entity instanceof LivingEntity shooter)) return;
        if (itemstack == null || itemstack.isEmpty()) return;

        CompoundTag tag = itemstack.getOrCreateTag();
        if (!tag.getBoolean(NBT_LOADED)) return;

        int ammoType = resolveAmmoType(tag);
        if (ammoType != AMMO_FLASHBANG && ammoType != AMMO_INCENDIARY && ammoType != AMMO_GAS) return;

        // Preserve Warium's two-hand behavior. Loaded launcher only fires when the offhand is clear.
        if (!shooter.getOffhandItem().isEmpty()) {
            if (shooter instanceof Player player) {
                player.displayClientMessage(net.minecraft.network.chat.Component.literal("§4Weapon requires 2 hands to fire."), true);
            }
            ci.cancel();
            return;
        }

        Projectile proj = createProjectile(ammoType, level, shooter);
        if (proj == null) return;

        proj.setPos(shooter.getX(), shooter.getY() - 0.1D + shooter.getEyeHeight(), shooter.getZ());
        var look = shooter.getLookAngle();
        float inaccuracy = shooter.isSprinting() ? 9.0F : 5.0F;
        proj.shoot(look.x, look.y, look.z, MUZZLE_VELOCITY, inaccuracy);
        level.addFreshEntity(proj);

        itemstack.getOrCreateTag().putString("geckoAnim", "fire");
        playFiringSounds(level, x, y, z);
        applyLauncherKick(shooter);

        tag.putBoolean(NBT_LOADED, false);
        tag.putDouble(NBT_AMMO_TYPE, 0.0D);
        tag.putString(NBT_WT_SHELL, "");

        ci.cancel();
    }

    private static int resolveAmmoType(CompoundTag tag) {
        int ammoType = (int) tag.getDouble(NBT_AMMO_TYPE);
        if (ammoType == AMMO_FLASHBANG || ammoType == AMMO_INCENDIARY || ammoType == AMMO_GAS) return ammoType;

        // Compatibility with older patch attempts that stored a string but left AmmoType as base HE.
        String wtShell = tag.getString(NBT_WT_SHELL);
        if ("FB".equals(wtShell)) return AMMO_FLASHBANG;
        if ("IC".equals(wtShell)) return AMMO_INCENDIARY;
        if ("GS".equals(wtShell)) return AMMO_GAS;
        return ammoType;
    }

    private static Projectile createProjectile(int ammoType, ServerLevel level, LivingEntity shooter) {
        if (ammoType == AMMO_FLASHBANG) return new FlashbangShellEntity(level, shooter);
        if (ammoType == AMMO_INCENDIARY) return new IncendiaryGrenadeShellEntity(level, shooter);
        if (ammoType == AMMO_GAS) return new GasGrenadeShellEntity(level, shooter);
        return null;
    }

    private static void playFiringSounds(ServerLevel level, double x, double y, double z) {
        play(level, x, y, z, BLOOP_SOUND_ID, SoundSource.PLAYERS, 5.0F, Mth.nextFloat(level.random, 0.9F, 0.95F));
        play(level, x, y, z, SHOT_SOUND_ID, SoundSource.PLAYERS, 15.0F, Mth.nextFloat(level.random, 0.85F, 0.9F));
        play(level, x, y, z, DISTANT_SOUND_ID, SoundSource.PLAYERS, 40.0F, Mth.nextFloat(level.random, 0.95F, 1.5F));
    }

    private static void play(Level level, double x, double y, double z, ResourceLocation id, SoundSource source, float volume, float pitch) {
        SoundEvent sound = ForgeRegistries.SOUND_EVENTS.getValue(id);
        if (sound == null) return;
        level.playSound(null, BlockPos.containing(x, y, z), sound, source, volume, pitch);
    }

    private static void applyLauncherKick(LivingEntity shooter) {
        shooter.setYRot(shooter.getYRot() + Mth.nextFloat(shooter.getRandom(), -8.0F, 8.0F));
        shooter.setXRot(shooter.getXRot() - Mth.nextFloat(shooter.getRandom(), 12.0F, 14.0F));
        shooter.setYHeadRot(shooter.getYRot());
        shooter.yBodyRot = shooter.getYRot();
        shooter.yRotO = shooter.getYRot();
        shooter.xRotO = shooter.getXRot();
        shooter.yHeadRotO = shooter.getYRot();
    }
}
