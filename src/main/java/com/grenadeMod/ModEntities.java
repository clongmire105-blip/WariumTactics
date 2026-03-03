package com.grenadeMod;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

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

    public static void register(IEventBus eventBus) {
        ENTITIES.register(eventBus);
    }
}
