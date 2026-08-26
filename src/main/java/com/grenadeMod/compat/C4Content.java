package com.grenadeMod.compat;

import com.grenadeMod.ModCreativeModeTabs;
import com.grenadeMod.grenadeMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegisterEvent;

/**
 * Self-contained C4 registration so the overlay does not need to overwrite the main
 * ModBlocks/ModItems/ModEntities classes from other Warium Tactics patches.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class C4Content {
    public static final ResourceLocation C4_ID = new ResourceLocation(grenadeMod.MODID, "c4");
    public static final ResourceLocation C4_DETONATOR_ID = new ResourceLocation(grenadeMod.MODID, "c4_detonator");
    public static final ResourceLocation THROWN_C4_ID = new ResourceLocation(grenadeMod.MODID, "thrown_c4");
    public static final ResourceLocation ATTACHED_C4_VISUAL_ID = new ResourceLocation(grenadeMod.MODID, "attached_c4_visual");

    private static C4Block c4Block;
    private static Item c4Item;
    private static Item c4DetonatorItem;
    private static EntityType<ThrownC4Entity> thrownC4EntityType;
    private static EntityType<AttachedC4VisualEntity> attachedC4VisualEntityType;
    private static BlockEntityType<C4BlockEntity> c4BlockEntityType;

    private C4Content() {
    }

    @SubscribeEvent
    public static void registerContent(RegisterEvent event) {
        event.register(ForgeRegistries.Keys.BLOCKS, helper -> {
            c4Block = new C4Block();
            helper.register(C4_ID, c4Block);
        });

        event.register(ForgeRegistries.Keys.ITEMS, helper -> {
            c4Item = new C4Item(new Item.Properties().stacksTo(1));
            c4DetonatorItem = new C4DetonatorItem(new Item.Properties().stacksTo(1));
            helper.register(C4_ID, c4Item);
            helper.register(C4_DETONATOR_ID, c4DetonatorItem);
        });

        event.register(ForgeRegistries.Keys.ENTITY_TYPES, helper -> {
            thrownC4EntityType = EntityType.Builder.<ThrownC4Entity>of(ThrownC4Entity::new, MobCategory.MISC)
                    .sized(0.35F, 0.20F)
                    .clientTrackingRange(64)
                    .updateInterval(2)
                    .build("thrown_c4");
            helper.register(THROWN_C4_ID, thrownC4EntityType);

            attachedC4VisualEntityType = EntityType.Builder
                    .<AttachedC4VisualEntity>of(AttachedC4VisualEntity::new, MobCategory.MISC)
                    .sized(0.05F, 0.05F)
                    .clientTrackingRange(64)
                    .updateInterval(1)
                    .noSave()
                    .build("attached_c4_visual");
            helper.register(ATTACHED_C4_VISUAL_ID, attachedC4VisualEntityType);
        });

        event.register(ForgeRegistries.Keys.BLOCK_ENTITY_TYPES, helper -> {
            Block block = c4Block != null ? c4Block : ForgeRegistries.BLOCKS.getValue(C4_ID);
            if (block instanceof C4Block c4) {
                c4BlockEntityType = BlockEntityType.Builder.of(C4BlockEntity::new, c4).build(null);
                helper.register(C4_ID, c4BlockEntityType);
            }
        });
    }

    @SubscribeEvent
    public static void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        // Hidden from the Warium Tactics creative tab. Content remains registered for existing worlds and command access.
    }

    public static C4Block c4Block() {
        return c4Block;
    }

    public static Item c4Item() {
        return c4Item;
    }

    public static EntityType<ThrownC4Entity> thrownC4EntityType() {
        return thrownC4EntityType;
    }

    public static EntityType<AttachedC4VisualEntity> attachedC4VisualEntityType() {
        return attachedC4VisualEntityType;
    }

    public static BlockEntityType<C4BlockEntity> c4BlockEntityType() {
        return c4BlockEntityType;
    }
}
