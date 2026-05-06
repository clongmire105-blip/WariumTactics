package com.grenadeMod;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, grenadeMod.MODID);

    public static final RegistryObject<SoundEvent> TINNITUS = SOUND_EVENTS.register("tinnitus",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(grenadeMod.MODID, "tinnitus")));

    public static final RegistryObject<SoundEvent> AIR_RAID = SOUND_EVENTS.register("air_raid",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(grenadeMod.MODID, "air_raid")));

    public static final RegistryObject<SoundEvent> BIG_BOSS = SOUND_EVENTS.register("bigboss",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(grenadeMod.MODID, "bigboss")));

    public static final RegistryObject<SoundEvent> SHORTSTOP_SEARCH_N_FIRE = SOUND_EVENTS.register("short_stopsearchnfire",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(grenadeMod.MODID, "shortstop_searchnfire")));


    public static final RegistryObject<SoundEvent> AWS_RU_RADAR_PING = SOUND_EVENTS.register("aws_ru_radar_ping",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(grenadeMod.MODID, "aws_ru_radar_ping")));

    public static final RegistryObject<SoundEvent> AWS_RU_RADAR_LOCK = SOUND_EVENTS.register("aws_ru_radar_lock",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(grenadeMod.MODID, "aws_ru_radar_lock")));

    public static final RegistryObject<SoundEvent> AWS_RU_MISSILE_LAUNCH = SOUND_EVENTS.register("aws_ru_missile_launch",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(grenadeMod.MODID, "aws_ru_missile_launch")));

    public static final RegistryObject<SoundEvent> RAC_DISTANT_SHOT = SOUND_EVENTS.register("rac_distant_shot",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(grenadeMod.MODID, "rac_distant_shot")));

    public static final RegistryObject<SoundEvent> RAC_DISTANT_BRTTT = SOUND_EVENTS.register("rac_distant_brttt",
            () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(grenadeMod.MODID, "rac_distant_brttt")));

    public static void register(IEventBus eventBus) {
        SOUND_EVENTS.register(eventBus);
    }
}
