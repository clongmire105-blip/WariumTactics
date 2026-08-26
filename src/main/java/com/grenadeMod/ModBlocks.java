package com.grenadeMod;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The catalogue of placeable blocks and the inventory items that represent
 * them.
 *
 * <p>Minecraft treats a placed block and the item used to place it as separate
 * registered objects.  This is why most block entries have a matching
 * {@link BlockItem} entry below.  {@code BLOCK_ENTITIES} lists blocks that also
 * need per-position saved state or logic.</p>
 */
public class ModBlocks {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, grenadeMod.MODID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, grenadeMod.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, grenadeMod.MODID);

    public static final RegistryObject<Block> AIR_RAID_SIREN = BLOCKS.register("air_raid_siren",
            () -> new SirenBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK).sound(SoundType.METAL).strength(5.0f).requiresCorrectToolForDrops()));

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

    public static final RegistryObject<Block> OFFSET_ERA_STEEL = BLOCKS.register(
            "offset_era_steel",
            com.grenadeMod.compat.OffsetEraBlock::new);

    public static final RegistryObject<Item> OFFSET_ERA_STEEL_ITEM = ITEMS.register(
            "offset_era_steel",
            () -> new BlockItem(OFFSET_ERA_STEEL.get(), new Item.Properties()));

    public static final RegistryObject<Block> OFFSET_ERA_YELLOW = BLOCKS.register(
            "offset_era_yellow",
            com.grenadeMod.compat.OffsetEraBlock::new);

    public static final RegistryObject<Item> OFFSET_ERA_YELLOW_ITEM = ITEMS.register(
            "offset_era_yellow",
            () -> new BlockItem(OFFSET_ERA_YELLOW.get(), new Item.Properties()));

    public static final RegistryObject<Block> OFFSET_ERA_BROWN = BLOCKS.register(
            "offset_era_brown",
            com.grenadeMod.compat.OffsetEraBlock::new);

    public static final RegistryObject<Item> OFFSET_ERA_BROWN_ITEM = ITEMS.register(
            "offset_era_brown",
            () -> new BlockItem(OFFSET_ERA_BROWN.get(), new Item.Properties()));

    public static final RegistryObject<Block> OFFSET_ERA_WHITE = BLOCKS.register(
            "offset_era_white",
            com.grenadeMod.compat.OffsetEraBlock::new);

    public static final RegistryObject<Item> OFFSET_ERA_WHITE_ITEM = ITEMS.register(
            "offset_era_white",
            () -> new BlockItem(OFFSET_ERA_WHITE.get(), new Item.Properties()));

    public static final RegistryObject<Block> OFFSET_ERA_RED = BLOCKS.register(
            "offset_era_red",
            com.grenadeMod.compat.OffsetEraBlock::new);

    public static final RegistryObject<Item> OFFSET_ERA_RED_ITEM = ITEMS.register(
            "offset_era_red",
            () -> new BlockItem(OFFSET_ERA_RED.get(), new Item.Properties()));

    public static final RegistryObject<Block> OFFSET_ERA_BLACK = BLOCKS.register(
            "offset_era_black",
            com.grenadeMod.compat.OffsetEraBlock::new);

    public static final RegistryObject<Item> OFFSET_ERA_BLACK_ITEM = ITEMS.register(
            "offset_era_black",
            () -> new BlockItem(OFFSET_ERA_BLACK.get(), new Item.Properties()));

    public static final RegistryObject<Block> OFFSET_ERA_CYAN = BLOCKS.register(
            "offset_era_cyan",
            com.grenadeMod.compat.OffsetEraBlock::new);

    public static final RegistryObject<Item> OFFSET_ERA_CYAN_ITEM = ITEMS.register(
            "offset_era_cyan",
            () -> new BlockItem(OFFSET_ERA_CYAN.get(), new Item.Properties()));

    public static final RegistryObject<Block> OFFSET_ERA_BLUE = BLOCKS.register(
            "offset_era_blue",
            com.grenadeMod.compat.OffsetEraBlock::new);

    public static final RegistryObject<Item> OFFSET_ERA_BLUE_ITEM = ITEMS.register(
            "offset_era_blue",
            () -> new BlockItem(OFFSET_ERA_BLUE.get(), new Item.Properties()));

    public static final RegistryObject<Block> OFFSET_ERA_ORANGE = BLOCKS.register(
            "offset_era_orange",
            com.grenadeMod.compat.OffsetEraBlock::new);

    public static final RegistryObject<Item> OFFSET_ERA_ORANGE_ITEM = ITEMS.register(
            "offset_era_orange",
            () -> new BlockItem(OFFSET_ERA_ORANGE.get(), new Item.Properties()));

    public static final RegistryObject<Block> OFFSET_ERA_GRAY = BLOCKS.register(
            "offset_era_gray",
            com.grenadeMod.compat.OffsetEraBlock::new);

    public static final RegistryObject<Item> OFFSET_ERA_GRAY_ITEM = ITEMS.register(
            "offset_era_gray",
            () -> new BlockItem(OFFSET_ERA_GRAY.get(), new Item.Properties()));

    public static final RegistryObject<Block> OFFSET_ERA_LIME = BLOCKS.register(
            "offset_era_lime",
            com.grenadeMod.compat.OffsetEraBlock::new);

    public static final RegistryObject<Item> OFFSET_ERA_LIME_ITEM = ITEMS.register(
            "offset_era_lime",
            () -> new BlockItem(OFFSET_ERA_LIME.get(), new Item.Properties()));

    public static final RegistryObject<Block> OFFSET_ERA_LIGHT_GRAY = BLOCKS.register(
            "offset_era_light_gray",
            com.grenadeMod.compat.OffsetEraBlock::new);

    public static final RegistryObject<Item> OFFSET_ERA_LIGHT_GRAY_ITEM = ITEMS.register(
            "offset_era_light_gray",
            () -> new BlockItem(OFFSET_ERA_LIGHT_GRAY.get(), new Item.Properties()));

    public static final RegistryObject<Block> OFFSET_ERA_LIGHT_BLUE = BLOCKS.register(
            "offset_era_light_blue",
            com.grenadeMod.compat.OffsetEraBlock::new);

    public static final RegistryObject<Item> OFFSET_ERA_LIGHT_BLUE_ITEM = ITEMS.register(
            "offset_era_light_blue",
            () -> new BlockItem(OFFSET_ERA_LIGHT_BLUE.get(), new Item.Properties()));

    public static final RegistryObject<Block> OFFSET_ERA_PINK = BLOCKS.register(
            "offset_era_pink",
            com.grenadeMod.compat.OffsetEraBlock::new);

    public static final RegistryObject<Item> OFFSET_ERA_PINK_ITEM = ITEMS.register(
            "offset_era_pink",
            () -> new BlockItem(OFFSET_ERA_PINK.get(), new Item.Properties()));

    public static final RegistryObject<Block> OFFSET_ERA_MAGENTA = BLOCKS.register(
            "offset_era_magenta",
            com.grenadeMod.compat.OffsetEraBlock::new);

    public static final RegistryObject<Item> OFFSET_ERA_MAGENTA_ITEM = ITEMS.register(
            "offset_era_magenta",
            () -> new BlockItem(OFFSET_ERA_MAGENTA.get(), new Item.Properties()));

    public static final RegistryObject<Block> OFFSET_ERA_PURPLE = BLOCKS.register(
            "offset_era_purple",
            com.grenadeMod.compat.OffsetEraBlock::new);

    public static final RegistryObject<Item> OFFSET_ERA_PURPLE_ITEM = ITEMS.register(
            "offset_era_purple",
            () -> new BlockItem(OFFSET_ERA_PURPLE.get(), new Item.Properties()));

    public static final RegistryObject<Block> BLACK_ENCASED_ROTORSHAFT =
            registerColoredEncasedRotorshaft("black_encased_rotorshaft");
    public static final RegistryObject<Item> BLACK_ENCASED_ROTORSHAFT_ITEM =
            registerBlockItem("black_encased_rotorshaft", BLACK_ENCASED_ROTORSHAFT);
    public static final RegistryObject<Block> BROWN_ENCASED_ROTORSHAFT =
            registerColoredEncasedRotorshaft("brown_encased_rotorshaft");
    public static final RegistryObject<Item> BROWN_ENCASED_ROTORSHAFT_ITEM =
            registerBlockItem("brown_encased_rotorshaft", BROWN_ENCASED_ROTORSHAFT);
    public static final RegistryObject<Block> CYAN_ENCASED_ROTORSHAFT =
            registerColoredEncasedRotorshaft("cyan_encased_rotorshaft");
    public static final RegistryObject<Item> CYAN_ENCASED_ROTORSHAFT_ITEM =
            registerBlockItem("cyan_encased_rotorshaft", CYAN_ENCASED_ROTORSHAFT);
    public static final RegistryObject<Block> BLUE_ENCASED_ROTORSHAFT =
            registerColoredEncasedRotorshaft("blue_encased_rotorshaft");
    public static final RegistryObject<Item> BLUE_ENCASED_ROTORSHAFT_ITEM =
            registerBlockItem("blue_encased_rotorshaft", BLUE_ENCASED_ROTORSHAFT);
    public static final RegistryObject<Block> GRAY_ENCASED_ROTORSHAFT =
            registerColoredEncasedRotorshaft("gray_encased_rotorshaft");
    public static final RegistryObject<Item> GRAY_ENCASED_ROTORSHAFT_ITEM =
            registerBlockItem("gray_encased_rotorshaft", GRAY_ENCASED_ROTORSHAFT);
    public static final RegistryObject<Block> GREEN_ENCASED_ROTORSHAFT =
            registerColoredEncasedRotorshaft("green_encased_rotorshaft");
    public static final RegistryObject<Item> GREEN_ENCASED_ROTORSHAFT_ITEM =
            registerBlockItem("green_encased_rotorshaft", GREEN_ENCASED_ROTORSHAFT);
    public static final RegistryObject<Block> LIGHT_GRAY_ENCASED_ROTORSHAFT =
            registerColoredEncasedRotorshaft("light_gray_encased_rotorshaft");
    public static final RegistryObject<Item> LIGHT_GRAY_ENCASED_ROTORSHAFT_ITEM =
            registerBlockItem("light_gray_encased_rotorshaft", LIGHT_GRAY_ENCASED_ROTORSHAFT);
    public static final RegistryObject<Block> LIGHT_BLUE_ENCASED_ROTORSHAFT =
            registerColoredEncasedRotorshaft("light_blue_encased_rotorshaft");
    public static final RegistryObject<Item> LIGHT_BLUE_ENCASED_ROTORSHAFT_ITEM =
            registerBlockItem("light_blue_encased_rotorshaft", LIGHT_BLUE_ENCASED_ROTORSHAFT);
    public static final RegistryObject<Block> LIME_ENCASED_ROTORSHAFT =
            registerColoredEncasedRotorshaft("lime_encased_rotorshaft");
    public static final RegistryObject<Item> LIME_ENCASED_ROTORSHAFT_ITEM =
            registerBlockItem("lime_encased_rotorshaft", LIME_ENCASED_ROTORSHAFT);
    public static final RegistryObject<Block> MAGENTA_ENCASED_ROTORSHAFT =
            registerColoredEncasedRotorshaft("magenta_encased_rotorshaft");
    public static final RegistryObject<Item> MAGENTA_ENCASED_ROTORSHAFT_ITEM =
            registerBlockItem("magenta_encased_rotorshaft", MAGENTA_ENCASED_ROTORSHAFT);
    public static final RegistryObject<Block> ORANGE_ENCASED_ROTORSHAFT =
            registerColoredEncasedRotorshaft("orange_encased_rotorshaft");
    public static final RegistryObject<Item> ORANGE_ENCASED_ROTORSHAFT_ITEM =
            registerBlockItem("orange_encased_rotorshaft", ORANGE_ENCASED_ROTORSHAFT);
    public static final RegistryObject<Block> PINK_ENCASED_ROTORSHAFT =
            registerColoredEncasedRotorshaft("pink_encased_rotorshaft");
    public static final RegistryObject<Item> PINK_ENCASED_ROTORSHAFT_ITEM =
            registerBlockItem("pink_encased_rotorshaft", PINK_ENCASED_ROTORSHAFT);
    public static final RegistryObject<Block> PURPLE_ENCASED_ROTORSHAFT =
            registerColoredEncasedRotorshaft("purple_encased_rotorshaft");
    public static final RegistryObject<Item> PURPLE_ENCASED_ROTORSHAFT_ITEM =
            registerBlockItem("purple_encased_rotorshaft", PURPLE_ENCASED_ROTORSHAFT);
    public static final RegistryObject<Block> RED_ENCASED_ROTORSHAFT =
            registerColoredEncasedRotorshaft("red_encased_rotorshaft");
    public static final RegistryObject<Item> RED_ENCASED_ROTORSHAFT_ITEM =
            registerBlockItem("red_encased_rotorshaft", RED_ENCASED_ROTORSHAFT);
    public static final RegistryObject<Block> WHITE_ENCASED_ROTORSHAFT =
            registerColoredEncasedRotorshaft("white_encased_rotorshaft");
    public static final RegistryObject<Item> WHITE_ENCASED_ROTORSHAFT_ITEM =
            registerBlockItem("white_encased_rotorshaft", WHITE_ENCASED_ROTORSHAFT);
    public static final RegistryObject<Block> YELLOW_ENCASED_ROTORSHAFT =
            registerColoredEncasedRotorshaft("yellow_encased_rotorshaft");
    public static final RegistryObject<Item> YELLOW_ENCASED_ROTORSHAFT_ITEM =
            registerBlockItem("yellow_encased_rotorshaft", YELLOW_ENCASED_ROTORSHAFT);

    public static final RegistryObject<BlockEntityType<com.grenadeMod.compat.ColoredEncasedRotorshaftBlockEntity>>
            COLORED_ENCASED_ROTORSHAFT_BE = BLOCK_ENTITIES.register(
            "colored_encased_rotorshaft",
            () -> BlockEntityType.Builder.of(
                    com.grenadeMod.compat.ColoredEncasedRotorshaftBlockEntity::new,
                    BLACK_ENCASED_ROTORSHAFT.get(),
                    BLUE_ENCASED_ROTORSHAFT.get(),
                    BROWN_ENCASED_ROTORSHAFT.get(),
                    CYAN_ENCASED_ROTORSHAFT.get(),
                    GRAY_ENCASED_ROTORSHAFT.get(),
                    GREEN_ENCASED_ROTORSHAFT.get(),
                    LIGHT_BLUE_ENCASED_ROTORSHAFT.get(),
                    LIGHT_GRAY_ENCASED_ROTORSHAFT.get(),
                    LIME_ENCASED_ROTORSHAFT.get(),
                    MAGENTA_ENCASED_ROTORSHAFT.get(),
                    ORANGE_ENCASED_ROTORSHAFT.get(),
                    PINK_ENCASED_ROTORSHAFT.get(),
                    PURPLE_ENCASED_ROTORSHAFT.get(),
                    RED_ENCASED_ROTORSHAFT.get(),
                    WHITE_ENCASED_ROTORSHAFT.get(),
                    YELLOW_ENCASED_ROTORSHAFT.get()
            ).build(null));

    public static final Map<String, RegistryObject<Block>> COLORED_VERTICAL_STABILIZERS =
            registerColoredFamily("_vertical_stabilizer",
                    com.grenadeMod.compat.ColoredVerticalStabilizerBlock::new);
    public static final Map<String, RegistryObject<Block>> COLORED_HORIZONTAL_STABILIZERS =
            registerColoredFamily("_horizontal_stabilizer",
                    com.grenadeMod.compat.ColoredHorizontalStabilizerBlock::new);
    public static final Map<String, RegistryObject<Block>> COLORED_SLAB_STABILIZERS =
            registerColoredFamily("_slab_stabilizer",
                    com.grenadeMod.compat.ColoredSlabStabilizerBlock::new);
    public static final Map<String, RegistryObject<Block>> COLORED_COUNTERMEASURE_DISPENSERS =
            registerColoredFamily("_countermeasure_dispenser",
                    com.grenadeMod.compat.ColoredCountermeasureDispenserBlock::new);

    public static final RegistryObject<Block> DOUBLE_AUTOCANNON_BARREL_SLAB = BLOCKS.register(
            "double_autocannon_barrel_slab",
            () -> new com.grenadeMod.compat.weapon.DirectionalSlabBlock(
                    BlockBehaviour.Properties.of()
                            .sound(SoundType.METAL)
                            .strength(1.0F, 10.0F)
                            .noOcclusion()
                            .requiresCorrectToolForDrops()
            ));

    public static final RegistryObject<Item> DOUBLE_AUTOCANNON_BARREL_SLAB_ITEM = ITEMS.register(
            "double_autocannon_barrel_slab",
            () -> new BlockItem(DOUBLE_AUTOCANNON_BARREL_SLAB.get(), new Item.Properties()));

    public static final RegistryObject<Block> DOUBLE_AUTOCANNON_SLAB_WING = BLOCKS.register(
            "double_autocannon_slab_wing",
            com.grenadeMod.compat.weapon.DoubleAutocannonSlabWingBlock::new);

    public static final RegistryObject<Item> DOUBLE_AUTOCANNON_SLAB_WING_ITEM = ITEMS.register(
            "double_autocannon_slab_wing",
            () -> new BlockItem(DOUBLE_AUTOCANNON_SLAB_WING.get(), new Item.Properties()));

    public static final RegistryObject<Block> VERTICAL_DOUBLE_AUTOCANNON_BARREL_SLAB = BLOCKS.register(
            "vertical_double_autocannon_barrel_slab",
            () -> new com.grenadeMod.compat.weapon.DirectionalVerticalSlabBlock(
                    BlockBehaviour.Properties.of()
                            .sound(SoundType.METAL)
                            .strength(1.0F, 10.0F)
                            .noOcclusion()
                            .requiresCorrectToolForDrops()));

    public static final RegistryObject<Item> VERTICAL_DOUBLE_AUTOCANNON_BARREL_SLAB_ITEM = ITEMS.register(
            "vertical_double_autocannon_barrel_slab",
            () -> new BlockItem(VERTICAL_DOUBLE_AUTOCANNON_BARREL_SLAB.get(), new Item.Properties()));

    public static final RegistryObject<Block> VERTICAL_DOUBLE_AUTOCANNON_SLAB_WING = BLOCKS.register(
            "vertical_double_autocannon_slab_wing",
            com.grenadeMod.compat.weapon.DoubleAutocannonVerticalSlabWingBlock::new);

    public static final RegistryObject<Item> VERTICAL_DOUBLE_AUTOCANNON_SLAB_WING_ITEM = ITEMS.register(
            "vertical_double_autocannon_slab_wing",
            () -> new BlockItem(VERTICAL_DOUBLE_AUTOCANNON_SLAB_WING.get(), new Item.Properties()));

    public static final RegistryObject<Block> AUTOCANNON_DRUM_SLAB = BLOCKS.register(
            "autocannon_drum_slab",
            com.grenadeMod.compat.weapon.AutocannonDrumSlabBlock::new);

    public static final RegistryObject<Item> AUTOCANNON_DRUM_SLAB_ITEM = ITEMS.register(
            "autocannon_drum_slab",
            () -> new BlockItem(AUTOCANNON_DRUM_SLAB.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<com.grenadeMod.compat.weapon.AutocannonDrumSlabBlockEntity>>
            AUTOCANNON_DRUM_SLAB_BE = BLOCK_ENTITIES.register(
            "autocannon_drum_slab",
            () -> BlockEntityType.Builder.of(
                    com.grenadeMod.compat.weapon.AutocannonDrumSlabBlockEntity::new,
                    AUTOCANNON_DRUM_SLAB.get()
            ).build(null));

    public static final RegistryObject<Block> ALUMINUM_AUTOCANNON_BARREL_SLAB = BLOCKS.register(
            "aluminum_autocannon_barrel_slab",
            () -> new com.grenadeMod.compat.weapon.DirectionalSlabBlock(
                    BlockBehaviour.Properties.of()
                            .sound(SoundType.METAL)
                            .strength(1.0F, 10.0F)
                            .noOcclusion()
                            .requiresCorrectToolForDrops()));

    public static final RegistryObject<Item> ALUMINUM_AUTOCANNON_BARREL_SLAB_ITEM = ITEMS.register(
            "aluminum_autocannon_barrel_slab",
            () -> new BlockItem(ALUMINUM_AUTOCANNON_BARREL_SLAB.get(), new Item.Properties()));

    public static final RegistryObject<Block> ALUMINUM_DOUBLE_AUTOCANNON_BARREL_SLAB = BLOCKS.register(
            "aluminum_double_autocannon_barrel_slab",
            () -> new com.grenadeMod.compat.weapon.DirectionalSlabBlock(
                    BlockBehaviour.Properties.of()
                            .sound(SoundType.METAL)
                            .strength(1.0F, 10.0F)
                            .noOcclusion()
                            .requiresCorrectToolForDrops()));

    public static final RegistryObject<Item> ALUMINUM_DOUBLE_AUTOCANNON_BARREL_SLAB_ITEM = ITEMS.register(
            "aluminum_double_autocannon_barrel_slab",
            () -> new BlockItem(ALUMINUM_DOUBLE_AUTOCANNON_BARREL_SLAB.get(), new Item.Properties()));

    public static final RegistryObject<Block> VERTICAL_ALUMINUM_DOUBLE_AUTOCANNON_BARREL_SLAB = BLOCKS.register(
            "vertical_aluminum_double_autocannon_barrel_slab",
            () -> new com.grenadeMod.compat.weapon.DirectionalVerticalSlabBlock(
                    BlockBehaviour.Properties.of()
                            .sound(SoundType.METAL)
                            .strength(1.0F, 10.0F)
                            .noOcclusion()
                            .requiresCorrectToolForDrops()));

    public static final RegistryObject<Item> VERTICAL_ALUMINUM_DOUBLE_AUTOCANNON_BARREL_SLAB_ITEM = ITEMS.register(
            "vertical_aluminum_double_autocannon_barrel_slab",
            () -> new BlockItem(VERTICAL_ALUMINUM_DOUBLE_AUTOCANNON_BARREL_SLAB.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<SirenBlockEntity>> SIREN_BLOCK_ENTITY = BLOCK_ENTITIES.register("air_raid_siren",
            () -> BlockEntityType.Builder.of(SirenBlockEntity::new, AIR_RAID_SIREN.get()).build(null));

    // RS Camera block (new system)
    public static final RegistryObject<Block> RS_CAMERA = BLOCKS.register("rs_camera",
            () -> new com.grenadeMod.compat.rscamera.RsCameraBlock(BlockBehaviour.Properties.of()
                    .strength(2.0F, 6.0F)
                    .sound(SoundType.METAL)
                    .noOcclusion()
                    .requiresCorrectToolForDrops()
            ));

    public static final RegistryObject<Item> RS_CAMERA_ITEM = ITEMS.register("rs_camera",
            () -> new BlockItem(RS_CAMERA.get(), new Item.Properties()));

    public static final RegistryObject<BlockEntityType<com.grenadeMod.compat.rscamera.RsCameraBlockEntity>> RS_CAMERA_BE = BLOCK_ENTITIES.register(
            "rs_camera",
            () -> BlockEntityType.Builder.of(com.grenadeMod.compat.rscamera.RsCameraBlockEntity::new, RS_CAMERA.get()).build(null)
    );

    private static RegistryObject<Block> registerColoredEncasedRotorshaft(String name) {
        return BLOCKS.register(name, com.grenadeMod.compat.ColoredEncasedRotorshaftBlock::new);
    }

    private static RegistryObject<Item> registerBlockItem(String name, RegistryObject<Block> block) {
        return ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
    }

    private static Map<String, RegistryObject<Block>> registerColoredFamily(
            String suffix, Supplier<? extends Block> factory) {
        Map<String, RegistryObject<Block>> blocks = new LinkedHashMap<>();
        for (String color : new String[]{
                "black", "blue", "brown", "cyan", "gray", "green", "light_blue", "light_gray",
                "lime", "magenta", "orange", "pink", "purple", "red", "white", "yellow"
        }) {
            String name = color + suffix;
            RegistryObject<Block> block = BLOCKS.register(name, factory);
            registerBlockItem(name, block);
            blocks.put(color, block);
        }
        return Map.copyOf(blocks);
    }

    public static void register(IEventBus eventBus) {
        BLOCKS.register(eventBus);
        ITEMS.register(eventBus);
        BLOCK_ENTITIES.register(eventBus);
    }
}
