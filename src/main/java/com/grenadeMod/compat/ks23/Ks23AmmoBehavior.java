package com.grenadeMod.compat.ks23;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

import net.mcreator.crustychunks.entity.APMediumBulletEntity;
import net.mcreator.crustychunks.entity.BreechingProjectileEntity;
import net.mcreator.crustychunks.entity.TinyprojectileEntity;
import net.mcreator.crustychunks.init.CrustyChunksModEntities;
import net.mcreator.crustychunks.procedures.ProjectileLibsSmallArmsProcedure;

import java.util.List;

/**
 * KS-23 custom ammo behaviors.
 *
 * Type abbreviations:
 * BU = 4-gauge buckshot
 * FC = 4-gauge flechette
 * ZD = 4-gauge zvezda
 * BA = 4-gauge barracuda
 */
public final class Ks23AmmoBehavior {
    private Ks23AmmoBehavior() {}

    public static final class Tuning {
        // Shared
        public static final float BASE_SPEED = 6.0f; // close to Warium pump shotgun
        public static final float BASE_INACCURACY = 6.0f;

        // BU buckshot
        public static final int BU_PELLETS = 10;
        public static final double BU_BASE_DAMAGE = 0.05d; // matches Warium tiny projectile default
        public static final double BU_DAMAGE_MULT = 1.5d;  // +50%
        public static final int BU_PIERCE = 0;

        // FC flechette
        public static final int FC_COUNT = 6;
        public static final float FC_INACCURACY = 6.0f; // slightly tighter spread // wider spread than buckshot
        public static final double FC_DAMAGE = 3.0d;
        public static final int FC_PIERCE = 2;

        // ZD zvezda (visual sparks + flash-only cone)
        public static final int ZD_PARTICLE_BURST = 80;
        public static final float ZD_PARTICLE_SPEED = 0.20f; // "somewhat slowly"
        public static final float ZD_CONE_DEGREES = 90.0f;
        public static final double ZD_RANGE = 12.0d;
        public static final int ZD_FLASH_MAX_TICKS = 20 * 20; // 20s at 1 block
        public static final int ZD_FLASH_MIN_TICKS = 6 * 20;  // 6s at 12 blocks

        // BA barracuda (extra-large bullet like Breech Rifle)
        public static final double BA_DAMAGE_MULT = 1.5d;
        public static final int BA_PIERCE_MULT = 3;
        public static final float BA_INACCURACY = 0.5f;
    }

    public static void fire(ServerLevel level, ServerPlayer shooter, net.minecraft.world.item.ItemStack stack, String typeAbbrev) {
        // Warium shotgun fire sound (matches Pump Action Shotgun)
        try {
            net.mcreator.crustychunks.procedures.ShotgunFireSoundProcedure.execute(level, shooter.getX(), shooter.getY(), shooter.getZ());
        } catch (Throwable ignored) {}

        // RPL/Warium projectile speed multiplier
        double rpl = ProjectileLibsSmallArmsProcedure.execute();
        float speed = (float)(Tuning.BASE_SPEED * rpl);

        String type = normalizeType(typeAbbrev);

        switch (type) {
            case "BU" -> fireBuck(level, shooter, speed);
            case "FC" -> fireFlechette(level, shooter, speed);
            case "ZD" -> fireZvezdaInternal(level, shooter);
            case "BA" -> fireBarracuda(level, shooter, speed);
            default -> {
                // unknown type: do nothing
            }
        }
    }


    /**
     * Back-compat overload: if older call sites don't pass the stack, we still fire.
     * (No animation/sound will be forced in that case.)
     */
    public static void fire(ServerLevel level, ServerPlayer shooter, String typeAbbrev) {
        // Most call sites fire from main hand.
        fire(level, shooter, shooter.getMainHandItem(), typeAbbrev);
    }

    
// === Public entrypoints expected by Ks23AnimatedItem ===
public static void fireBuckshot(ServerLevel level, ServerPlayer shooter) {
    fire(level, shooter, shooter.getMainHandItem(), "BU");
}

public static void fireFlechette(ServerLevel level, ServerPlayer shooter) {
    fire(level, shooter, shooter.getMainHandItem(), "FC");
}

public static void fireZvezda(ServerLevel level, ServerPlayer shooter) {
    fire(level, shooter, shooter.getMainHandItem(), "ZD");
}

public static void fireBarracuda(ServerLevel level, ServerPlayer shooter) {
    fire(level, shooter, shooter.getMainHandItem(), "BA");
}

private static String normalizeType(String raw) {
        if (raw == null) return "";
        String t = raw.trim();
        if (t.isEmpty()) return "";
        // Accept both old and new abbreviations / labels to avoid breaking NBT from older saves.
        if (t.equalsIgnoreCase("BU") || t.equalsIgnoreCase("buck") || t.equalsIgnoreCase("buckshot")) return "BU";
        if (t.equalsIgnoreCase("FC") || t.equalsIgnoreCase("flechette") || t.equalsIgnoreCase("FL")) return "FC";
        if (t.equalsIgnoreCase("ZD") || t.equalsIgnoreCase("zvezda") || t.equalsIgnoreCase("ZV")) return "ZD";
        // Prior patches used "AP" for slug-like; treat as Barracuda
        if (t.equalsIgnoreCase("BA") || t.equalsIgnoreCase("barracuda") || t.equalsIgnoreCase("slug") || t.equalsIgnoreCase("AP")) return "BA";
        return t;
    }

    private static void fireBuck(ServerLevel level, ServerPlayer shooter, float speed) {
        for (int i = 0; i < Tuning.BU_PELLETS; i++) {
            TinyprojectileEntity proj = new TinyprojectileEntity(CrustyChunksModEntities.TINYPROJECTILE.get(), level);
            proj.setOwner(shooter);
            proj.setBaseDamage(Tuning.BU_BASE_DAMAGE * Tuning.BU_DAMAGE_MULT);
            proj.setPierceLevel((byte)Tuning.BU_PIERCE);
            proj.setPos(shooter.getX(), shooter.getEyeY() - 0.1, shooter.getZ());
            proj.shootFromRotation(shooter, shooter.getXRot(), shooter.getYRot(),
                    0.0f, speed + Mth.nextFloat(shooter.getRandom(), -0.1f, 0.1f),
                    Tuning.BASE_INACCURACY);
            level.addFreshEntity(proj);
        }
    }

    private static void fireFlechette(ServerLevel level, ServerPlayer shooter, float speed) {
        for (int i = 0; i < Tuning.FC_COUNT; i++) {
            APMediumBulletEntity proj = new APMediumBulletEntity(CrustyChunksModEntities.AP_MEDIUM_BULLET.get(), level);
            proj.setOwner(shooter);
            proj.setBaseDamage(Tuning.FC_DAMAGE);
            proj.setPierceLevel((byte)Tuning.FC_PIERCE);
            proj.setPos(shooter.getX(), shooter.getEyeY() - 0.1, shooter.getZ());
            proj.shootFromRotation(shooter, shooter.getXRot(), shooter.getYRot(),
                    0.0f, speed, Tuning.FC_INACCURACY);
            level.addFreshEntity(proj);
        }
    }

    private static void fireBarracuda(ServerLevel level, ServerPlayer shooter, float speed) {
    // Match Breech Rifle: ExtraLargeBulletFireEntity
    net.mcreator.crustychunks.entity.ExtraLargeBulletFireEntity proj =
            new net.mcreator.crustychunks.entity.ExtraLargeBulletFireEntity(
                    CrustyChunksModEntities.EXTRA_LARGE_BULLET_FIRE.get(), level);
    proj.setOwner(shooter);

    // Slightly more punch than stock, since this is a KS-23 slug
    double base = proj.getBaseDamage();
    if (base <= 0.0d) base = 3.0d;
    proj.setBaseDamage(base * Tuning.BA_DAMAGE_MULT);

    // Triple penetration power (bounded to byte)
    int pierce = proj.getPierceLevel();
    if (pierce <= 0) pierce = 1;
    int boosted = Math.min(127, pierce * Tuning.BA_PIERCE_MULT);
    proj.setPierceLevel((byte) boosted);

    proj.setPos(shooter.getX(), shooter.getEyeY() - 0.1, shooter.getZ());
    proj.shootFromRotation(shooter, shooter.getXRot(), shooter.getYRot(),
            0.0f, speed, Tuning.BA_INACCURACY);
    level.addFreshEntity(proj);
}

    private static void fireZvezdaInternal(ServerLevel level, ServerPlayer shooter) {
        // Particles: crusty_chunks:aerial_sparks, biased forward away from the player
        var pType = ForgeRegistries.PARTICLE_TYPES.getValue(new ResourceLocation("crusty_chunks", "aerial_sparks"));
        if (pType != null) {
            Vec3 look = shooter.getLookAngle().normalize();
            double ox = look.x * 0.35;
            double oy = look.y * 0.35;
            double oz = look.z * 0.35;

            // sendParticles uses offsets as spread; we bias them forward for "away from player"
            level.sendParticles((net.minecraft.core.particles.ParticleOptions) pType,
                    shooter.getX() + look.x * 0.6, shooter.getEyeY(), shooter.getZ() + look.z * 0.6,
                    Tuning.ZD_PARTICLE_BURST,
                    ox, oy, oz,
                    Tuning.ZD_PARTICLE_SPEED);
        }

        // Flash-only cone (no tinnitus): send client packet to affected players
        applyFlashCone(level, shooter);
    }

    private static void applyFlashCone(ServerLevel level, ServerPlayer shooter) {
        Vec3 origin = shooter.position().add(0, shooter.getEyeHeight(), 0);
        Vec3 forward = shooter.getLookAngle().normalize();

        double range = Tuning.ZD_RANGE;
        AABB box = new AABB(origin, origin).inflate(range);

        List<ServerPlayer> targets = level.getEntitiesOfClass(ServerPlayer.class, box, p -> p != shooter);
        for (ServerPlayer p : targets) {
            Vec3 to = p.position().add(0, p.getEyeHeight(), 0).subtract(origin);
            double dist = to.length();
            if (dist < 0.0001 || dist > range) continue;

            Vec3 dir = to.normalize();
            double dot = forward.dot(dir);
            double angle = Math.toDegrees(Math.acos(Mth.clamp(dot, -1.0, 1.0)));
            if (angle > (Tuning.ZD_CONE_DEGREES / 2.0)) continue;

            // Falloff: 1 block -> max, 12 blocks -> min (linear)
            double t = Mth.clamp((dist - 1.0) / (range - 1.0), 0.0, 1.0);
            int ticks = (int) Mth.lerp(t, Tuning.ZD_FLASH_MAX_TICKS, Tuning.ZD_FLASH_MIN_TICKS);

            // Use your existing visual-only flash packet if present; otherwise fallback to blindness
            try {
                com.grenadeMod.compat.ModNetworking.sendFlashOnly(p, ticks);
            } catch (Throwable ignored) {
                p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, ticks, 0, false, false, true));
            }
        }
    }
}
