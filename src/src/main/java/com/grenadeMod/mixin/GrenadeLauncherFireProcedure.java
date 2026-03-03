package com.grenadeMod.mixin;

import com.grenadeMod.FlashbangShellEntity;
import com.grenadeMod.GasGrenadeShellEntity;
import com.grenadeMod.IncendiaryGrenadeShellEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Target is a class inside another mod jar (Warium / crusty_chunks), so we must NOT attempt
// to remap method names via Minecraft's obfuscation mappings.
@Mixin(value = net.mcreator.crustychunks.procedures.GrenadeLauncherFireProcedure.class, remap = false)
public class GrenadeLauncherFireProcedure {

    private static final String NBT_LOADED = "Loaded";
    private static final String NBT_AMMO_TYPE = "AmmoType";

    // Matches base: velocity constant is 3.5f (seen in bytecode)
    private static final float MUZZLE_VELOCITY = 3.5F;

    @Inject(
            method = "execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD"),
            cancellable = true,
            remap = false
    )
    private static void wt$fire(LevelAccessor world, double x, double y, double z, Entity entity, ItemStack itemstack, CallbackInfo ci) {
        if (!(world instanceof ServerLevel level)) return;
        if (!(entity instanceof LivingEntity shooter)) return;

        CompoundTag tag = itemstack.getOrCreateTag();
        if (!tag.getBoolean(NBT_LOADED)) return;

        int ammoType = (int) tag.getDouble(NBT_AMMO_TYPE);

        // Let base handle 0 and 1 (impact + smoke)
        if (ammoType == 0 || ammoType == 1) return;

        // Our custom shells (2/3/4)
        Projectile proj;
        if (ammoType == 2) {
            proj = new FlashbangShellEntity(level, shooter);
        } else if (ammoType == 3) {
            proj = new IncendiaryGrenadeShellEntity(level, shooter);
        } else if (ammoType == 4) {
            proj = new GasGrenadeShellEntity(level, shooter);
        } else {
            return;
        }

        // Spawn near shooter like base does (base uses y-0.1); this is a safe approximation
        proj.setPos(shooter.getX(), shooter.getY() - 0.1D + shooter.getEyeHeight(), shooter.getZ());

        // Shoot along look vector (base uses Projectile.shoot(x,y,z, 3.5f, inaccuracy))
        var look = shooter.getLookAngle();
        proj.shoot(look.x, look.y, look.z, MUZZLE_VELOCITY, 5.0F);

        level.addFreshEntity(proj);

        // Clear loaded state after firing (base queues reload animation + particles; we’re only doing ammo function here)
        tag.putBoolean(NBT_LOADED, false);
        // Keep AmmoType value; optional to clear:
        // tag.putDouble(NBT_AMMO_TYPE, 0.0D);

        ci.cancel(); // prevent base from also firing
    }
}
