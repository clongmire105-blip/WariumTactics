package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class HydraRocketContent {
    private HydraRocketContent() {}

    public static final DeferredRegister<Block> BLOCKS =
            DeferredRegister.create(ForgeRegistries.BLOCKS, grenadeMod.MODID);
    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, grenadeMod.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, grenadeMod.MODID);
    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, grenadeMod.MODID);
    public static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, grenadeMod.MODID);

    public static final RegistryObject<Block> HYDRA_ROCKET_POD =
            BLOCKS.register("hydra_rocket_pod", HydraRocketPodBlock::new);

    public static final RegistryObject<Block> HYDRA_ROCKET_CHAMBER =
            BLOCKS.register("hydra_rocket_chamber", HydraRocketChamberBlock::new);

    public static final RegistryObject<Item> HYDRA_ROCKET_POD_ITEM =
            ITEMS.register("hydra_rocket_pod",
                    () -> new BlockItem(HYDRA_ROCKET_POD.get(), new Item.Properties()));

    public static final RegistryObject<Item> HYDRA_ROCKET_CHAMBER_ITEM =
            ITEMS.register("hydra_rocket_chamber",
                    () -> new BlockItem(HYDRA_ROCKET_CHAMBER.get(), new Item.Properties()));

    public static final RegistryObject<Item> HYDRA_ROCKET =
            ITEMS.register("hydra_rocket", () -> new Item(new Item.Properties().stacksTo(4)));

    public static final RegistryObject<Item> HYDRA_WP_ROCKET =
            ITEMS.register("hydra_wp_rocket", () -> new Item(new Item.Properties().stacksTo(4)));

    public static final RegistryObject<BlockEntityType<HydraRocketPodBlockEntity>> HYDRA_ROCKET_POD_BLOCK_ENTITY =
            BLOCK_ENTITIES.register("hydra_rocket_pod",
                    () -> BlockEntityType.Builder.of(HydraRocketPodBlockEntity::new, HYDRA_ROCKET_POD.get()).build(null));

    public static final RegistryObject<EntityType<HydraRocketProjectileEntity>> HYDRA_ROCKET_PROJECTILE =
            ENTITIES.register("hydra_rocket_projectile",
                    () -> EntityType.Builder.<HydraRocketProjectileEntity>of(HydraRocketProjectileEntity::new, MobCategory.MISC)
                            .sized(0.5F, 0.5F)
                            .clientTrackingRange(8)
                            .updateInterval(1)
                            .build("hydra_rocket_projectile"));

    public static final RegistryObject<EntityType<HydraWhitePhosphorusRocketProjectileEntity>> HYDRA_WP_ROCKET_PROJECTILE =
            ENTITIES.register("hydra_wp_rocket_projectile",
                    () -> EntityType.Builder.<HydraWhitePhosphorusRocketProjectileEntity>of(HydraWhitePhosphorusRocketProjectileEntity::new, MobCategory.MISC)
                            .sized(0.5F, 0.5F)
                            .clientTrackingRange(8)
                            .updateInterval(1)
                            .build("hydra_wp_rocket_projectile"));


    public static final RegistryObject<SimpleParticleType> HYDRA_WP_SMOKE_SCREEN =
            PARTICLES.register("hydra_wp_smoke_screen", () -> new SimpleParticleType(true));

    public static final RegistryObject<SimpleParticleType> HYDRA_WP_SMOKE_SCREEN_SMALL =
            PARTICLES.register("hydra_wp_smoke_screen_small", () -> new SimpleParticleType(true));

    public static final RegistryObject<EntityType<HydraWhitePhosphorusCloudEntity>> HYDRA_WP_CLOUD =
            ENTITIES.register("hydra_wp_cloud",
                    () -> EntityType.Builder.<HydraWhitePhosphorusCloudEntity>of(HydraWhitePhosphorusCloudEntity::new, MobCategory.MISC)
                            .sized(0.1F, 0.1F)
                            .fireImmune()
                            .clientTrackingRange(8)
                            .updateInterval(1)
                            .build("hydra_wp_cloud"));
}
