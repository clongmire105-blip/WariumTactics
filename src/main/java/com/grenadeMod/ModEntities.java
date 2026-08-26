package com.grenadeMod;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import com.grenadeMod.compat.rscamera.RsRemoteCameraEntity;

import com.grenadeMod.compat.rscamera.RsCameraAnchorSeatEntity;
import com.grenadeMod.compat.tvmissile.TvMissileCameraEntity;
import com.grenadeMod.compat.tvmissile.TvOrdinanceMissileEntity;
import com.grenadeMod.compat.tvmissile.TvOrdinanceBombEntity;
import com.grenadeMod.compat.illumination.IlluminationFlareProjectileEntity;
import com.grenadeMod.compat.illumination.IlluminationMortarShellEntity;
import com.grenadeMod.compat.illumination.IlluminationArtilleryShellEntity;
import com.grenadeMod.compat.laserdesignator.LaserDesignatorGlareEntity;
import com.grenadeMod.compat.MineClusterRocketEntity;
import com.grenadeMod.compat.MineClusterBombEntity;
import com.grenadeMod.compat.MineClusterBombletEntity;
import com.grenadeMod.compat.StrikeOrdinanceMissileEntity;
/**
 * The catalogue of moving or independently simulated objects, such as thrown
 * grenades, missiles, and invisible camera helper entities.
 *
 * <p>An {@code EntityType} describes how Minecraft creates and synchronizes a
 * class of entity.  The implementation class named in each builder contains
 * its movement and gameplay logic; the values here configure its size and how
 * often clients receive updates.</p>
 */
public class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, grenadeMod.MODID);

    public static final RegistryObject<EntityType<FlashbangEntity>> FLASHBANG_ENTITY = ENTITIES.register("flashbang",
            () -> EntityType.Builder.<FlashbangEntity>of(FlashbangEntity::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F)
                    .clientTrackingRange(4)
                    .updateInterval(10)
                    .build("flashbang"));

    public static final RegistryObject<EntityType<FlashbangShellEntity>> FLASHBANG_SHELL_ENTITY = ENTITIES.register("flashbang_shell",
            () -> EntityType.Builder.<FlashbangShellEntity>of(FlashbangShellEntity::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F)
                    .clientTrackingRange(4)
                    .updateInterval(10)
                    .build("flashbang_shell"));

    public static final RegistryObject<EntityType<GasGrenadeEntity>> GAS_GRENADE_ENTITY = ENTITIES.register("gas_grenade",
            () -> EntityType.Builder.<GasGrenadeEntity>of(GasGrenadeEntity::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F)
                    .clientTrackingRange(4)
                    .updateInterval(10)
                    .build("gas_grenade"));

    public static final RegistryObject<EntityType<IncendiaryGrenadeShellEntity>> INCENDIARY_GRENADE_SHELL_ENTITY = ENTITIES.register("incendiary_grenade_shell",
            () -> EntityType.Builder.<IncendiaryGrenadeShellEntity>of(IncendiaryGrenadeShellEntity::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F)
                    .clientTrackingRange(4)
                    .updateInterval(10)
                    .build("incendiary_grenade_shell"));

    public static final RegistryObject<EntityType<GasGrenadeShellEntity>> GAS_GRENADE_SHELL_ENTITY = ENTITIES.register("gas_grenade_shell",
            () -> EntityType.Builder.<GasGrenadeShellEntity>of(GasGrenadeShellEntity::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F)
                    .clientTrackingRange(4)
                    .updateInterval(10)
                    .build("gas_grenade_shell"));

    

    public static final RegistryObject<EntityType<RsRemoteCameraEntity>> RS_REMOTE_CAMERA_ENTITY = ENTITIES.register("rs_remote_camera",
            () -> EntityType.Builder.<RsRemoteCameraEntity>of(RsRemoteCameraEntity::new, MobCategory.MISC)
                    .sized(0.1F, 0.1F)
                    .clientTrackingRange(256)
                    .updateInterval(1)
                    .build("rs_remote_camera"));


    public static final RegistryObject<EntityType<RsCameraAnchorSeatEntity>> RS_CAMERA_SEAT_ENTITY = ENTITIES.register("rs_camera_seat",
            () -> EntityType.Builder.<RsCameraAnchorSeatEntity>of(RsCameraAnchorSeatEntity::new, MobCategory.MISC)
                    .sized(0.01F, 0.01F)
                    .clientTrackingRange(256)
                    .updateInterval(1)
                    .build("rs_camera_seat"));


    public static final RegistryObject<EntityType<TvOrdinanceMissileEntity>> TV_ORDINANCE_MISSILE = ENTITIES.register("tv_ordinance_missile",
            () -> EntityType.Builder.<TvOrdinanceMissileEntity>of(TvOrdinanceMissileEntity::new, MobCategory.MISC)
                    .sized(0.55F, 0.55F)
                    .clientTrackingRange(1024)
                    .updateInterval(1)
                    .build("tv_ordinance_missile"));


    public static final RegistryObject<EntityType<TvOrdinanceBombEntity>> TV_ORDINANCE_BOMB = ENTITIES.register("tv_ordinance_bomb",
            () -> EntityType.Builder.<TvOrdinanceBombEntity>of(TvOrdinanceBombEntity::new, MobCategory.MISC)
                    .sized(0.65F, 0.65F)
                    .clientTrackingRange(1024)
                    .updateInterval(1)
                    .build("tv_ordinance_bomb"));

    public static final RegistryObject<EntityType<TvMissileCameraEntity>> TV_MISSILE_CAMERA = ENTITIES.register("tv_missile_camera",
            () -> EntityType.Builder.<TvMissileCameraEntity>of(TvMissileCameraEntity::new, MobCategory.MISC)
                    .sized(0.05F, 0.05F)
                    .clientTrackingRange(1024)
                    .updateInterval(1)
                    .build("tv_missile_camera"));


    public static final RegistryObject<EntityType<LaserDesignatorGlareEntity>> LASER_DESIGNATOR_GLARE = ENTITIES.register("laser_designator_glare",
            () -> EntityType.Builder.<LaserDesignatorGlareEntity>of(LaserDesignatorGlareEntity::new, MobCategory.MISC)
                    .sized(0.05F, 0.05F)
                    .clientTrackingRange(256)
                    .updateInterval(1)
                    .build("laser_designator_glare"));


    public static final RegistryObject<EntityType<IlluminationFlareProjectileEntity>> ILLUMINATION_FLARE_PROJECTILE = ENTITIES.register("illumination_flare_projectile",
            () -> EntityType.Builder.<IlluminationFlareProjectileEntity>of(IlluminationFlareProjectileEntity::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F)
                    .clientTrackingRange(128)
                    .updateInterval(1)
                    .build("illumination_flare_projectile"));

    public static final RegistryObject<EntityType<IlluminationMortarShellEntity>> ILLUMINATION_MORTAR_SHELL_PROJECTILE = ENTITIES.register("illumination_mortar_shell_projectile",
            () -> EntityType.Builder.<IlluminationMortarShellEntity>of(IlluminationMortarShellEntity::new, MobCategory.MISC)
                    .sized(0.35F, 0.35F)
                    .clientTrackingRange(192)
                    .updateInterval(1)
                    .build("illumination_mortar_shell_projectile"));

    public static final RegistryObject<EntityType<IlluminationArtilleryShellEntity>> ILLUMINATION_ARTILLERY_SHELL_PROJECTILE = ENTITIES.register("illumination_artillery_shell_projectile",
            () -> EntityType.Builder.<IlluminationArtilleryShellEntity>of(IlluminationArtilleryShellEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(256)
                    .updateInterval(1)
                    .build("illumination_artillery_shell_projectile"));

    public static final RegistryObject<EntityType<MineClusterRocketEntity>> MINE_CLUSTER_ROCKET = ENTITIES.register("mine_cluster_rocket",
            () -> EntityType.Builder.<MineClusterRocketEntity>of(MineClusterRocketEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F).clientTrackingRange(192).updateInterval(1).build("mine_cluster_rocket"));

    public static final RegistryObject<EntityType<MineClusterBombEntity>> MINE_CLUSTER_BOMB = ENTITIES.register("mine_cluster_bomb",
            () -> EntityType.Builder.<MineClusterBombEntity>of(MineClusterBombEntity::new, MobCategory.MISC)
                    .sized(0.65F, 0.65F).clientTrackingRange(192).updateInterval(1).build("mine_cluster_bomb"));

    public static final RegistryObject<EntityType<MineClusterBombletEntity>> MINE_CLUSTER_BOMBLET = ENTITIES.register("mine_cluster_bomblet",
            () -> EntityType.Builder.<MineClusterBombletEntity>of(MineClusterBombletEntity::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F).clientTrackingRange(128).updateInterval(1).build("mine_cluster_bomblet"));

    public static final RegistryObject<EntityType<StrikeOrdinanceMissileEntity>> STRIKE_ORDINANCE_MISSILE = ENTITIES.register("strike_ordinance_missile",
            () -> EntityType.Builder.<StrikeOrdinanceMissileEntity>of(StrikeOrdinanceMissileEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F).clientTrackingRange(256).updateInterval(1).build("strike_ordinance_missile"));

public static void register(IEventBus eventBus) {
        ENTITIES.register(eventBus);
    }
}
