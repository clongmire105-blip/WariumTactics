package com.grenadeMod;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, grenadeMod.MODID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, grenadeMod.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, grenadeMod.MODID);

    public static final RegistryObject<Block> AIR_RAID_SIREN = BLOCKS.register("air_raid_siren",
            () -> new SirenBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK).sound(SoundType.METAL).strength(5.0f)));

    public static final RegistryObject<Block> FLASHLIGHT_LIGHT = BLOCKS.register("flashlight_light",
            () -> new FlashlightLightBlock(BlockBehaviour.Properties.of().mapColor(net.minecraft.world.level.material.MapColor.NONE)
                    .noOcclusion()
                    .noLootTable()
                    .air()
                    .lightLevel((state) -> 15)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY)
            ));

    public static final RegistryObject<Block> SMOKING_LIGHT = BLOCKS.register("smoking_light",
            () -> new FlashlightLightBlock(BlockBehaviour.Properties.of().mapColor(net.minecraft.world.level.material.MapColor.NONE)
                    .noOcclusion()
                    .noLootTable()
                    .air()
                    .lightLevel((state) -> 7)
                    .pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY)
            ));

    public static final RegistryObject<Item> AIR_RAID_SIREN_ITEM = ITEMS.register("air_raid_siren",
            () -> new BlockItem(AIR_RAID_SIREN.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<SirenBlockEntity>> SIREN_BLOCK_ENTITY = BLOCK_ENTITIES.register("air_raid_siren",
            () -> BlockEntityType.Builder.of(SirenBlockEntity::new, AIR_RAID_SIREN.get()).build(null));

    // CCTV camera block
    public static final RegistryObject<Block> CAMERA = BLOCKS.register("camera",
            () -> new com.grenadeMod.compat.camera.CameraBlock(BlockBehaviour.Properties.of()
                    .strength(2.0F, 6.0F)
                    .sound(SoundType.METAL)
                    .noOcclusion()
            ));

    public static final RegistryObject<Item> CAMERA_ITEM = ITEMS.register("camera",
            () -> new BlockItem(CAMERA.get(), new Item.Properties()));

    // Remote-sight camera block (locked view; later used for remote weapon aiming)
    public static final RegistryObject<Block> REMOTE_SIGHT_CAMERA = BLOCKS.register("remote_sight_camera",
            () -> new com.grenadeMod.compat.camera.RemoteSightCameraBlock(BlockBehaviour.Properties.of()
                    .strength(2.0F, 6.0F)
                    .sound(SoundType.METAL)
                    .noOcclusion()
            ));

    public static final RegistryObject<Item> REMOTE_SIGHT_CAMERA_ITEM = ITEMS.register("remote_sight_camera",
            () -> new BlockItem(REMOTE_SIGHT_CAMERA.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<com.grenadeMod.compat.camera.RemoteSightCameraBlockEntity>> REMOTE_SIGHT_CAMERA_BE = BLOCK_ENTITIES.register(
            "remote_sight_camera",
            () -> BlockEntityType.Builder.of(com.grenadeMod.compat.camera.RemoteSightCameraBlockEntity::new, REMOTE_SIGHT_CAMERA.get()).build(null)
    );

    // Drop Fuel Tank (external drop tank)
    public static final RegistryObject<Block> DROP_FUEL_TANK = BLOCKS.register("drop_fuel_tank",
            () -> new com.grenadeMod.compat.fuel.DropFuelTankBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.METAL)
                    .sound(SoundType.METAL)
                    .strength(2.5F, 6.0F)
                    .noOcclusion()
            ));

    public static final RegistryObject<Item> DROP_FUEL_TANK_ITEM = ITEMS.register("drop_fuel_tank",
            () -> new com.grenadeMod.compat.fuel.DropFuelTankItem(DROP_FUEL_TANK.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<com.grenadeMod.compat.fuel.DropFuelTankBlockEntity>> DROP_FUEL_TANK_BE = BLOCK_ENTITIES.register(
            "drop_fuel_tank",
            () -> BlockEntityType.Builder.of(com.grenadeMod.compat.fuel.DropFuelTankBlockEntity::new, DROP_FUEL_TANK.get()).build(null)
    );


    public static void register(IEventBus eventBus) {
        BLOCKS.register(eventBus);
        ITEMS.register(eventBus);
        BLOCK_ENTITIES.register(eventBus);
    }
}
