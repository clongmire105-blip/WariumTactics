package com.grenadeMod.config;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Server-side configuration for WariumTactics.
 *
 * Values live in: config/wariumtactics-server.toml
 */
public final class WariumTacticsServerConfig {

    public static final ForgeConfigSpec SPEC;

    /** FE generated per tick by Warium's Solar Generator procedure (crusty_chunks solar generator). */
    public static final ForgeConfigSpec.IntValue SOLAR_FE_PER_TICK;

    /** FE generated per tick by Warium's Power Reactor procedure (crusty_chunks power reactor). */
    public static final ForgeConfigSpec.IntValue POWER_REACTOR_FE_PER_TICK;

    /** Total RAC rounds fired each tick. 1 round/tick = stock Warium behavior. */
    public static final ForgeConfigSpec.IntValue ROTARY_AUTOCANNON_ROUNDS_PER_TICK;

    /** Maximum active flight time, in ticks, for Warium's Large Radar Missile. */
    public static final ForgeConfigSpec.IntValue LARGE_RADAR_MISSILE_MAX_TIME_TICKS;

    /** Maximum active flight time, in ticks, for Warium's Radar Spear missile. */
    public static final ForgeConfigSpec.IntValue RADAR_SPEAR_MISSILE_MAX_TIME_TICKS;

    /** Maximum active flight time, in ticks, for Warium's Seeker Spear missile. */
    public static final ForgeConfigSpec.IntValue SEEKER_SPEAR_MISSILE_MAX_TIME_TICKS;

    /** Maximum active flight time, in ticks, for Warium's IR missile. */
    public static final ForgeConfigSpec.IntValue IR_MISSILE_MAX_TIME_TICKS;

    /** Test-only option: completed handheld laser locks persist until the target uses smoke countermeasures. */
    public static final ForgeConfigSpec.BooleanValue LASER_DESIGNATOR_PERSIST_LOCKS_FOR_TESTING;

    /** Disables WariumVS' server-spawned HeliEffectEntity churn for helicopter rotors. */
    public static final ForgeConfigSpec.BooleanValue DISABLE_HELI_ROTOR_EFFECT_ENTITY;

    /** Disables the obstruction warning particles emitted by heli rotors during the obstruction sweep. */
    public static final ForgeConfigSpec.BooleanValue DISABLE_HELI_ROTOR_OBSTRUCTION_PARTICLES;

    /** How often heli rotors recompute their obstruction sweep, in ticks. */
    public static final ForgeConfigSpec.IntValue HELI_ROTOR_OBSTRUCTION_SCAN_INTERVAL_TICKS;


    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();

        b.comment("Energy generation tweaks").push("energy");

        SOLAR_FE_PER_TICK = b
                .comment("FE/t injected into the block below a Solar Generator when it has sky access (server-side).",
                         "Default is 20 to match WariumTactics' boosted solar output.")
                .defineInRange("solarGeneratorFePerTick", 20, 0, 1_000_000);

        POWER_REACTOR_FE_PER_TICK = b
                .comment("FE/t injected by Warium's Power Reactor into the attached energy storage.",
                         "Stock Warium value is 3000.",
                         "WariumTactics default is 4096.")
                .defineInRange("powerReactorFePerTick", 4096, 0, 1_000_000);

        b.pop();

        b.comment("Weapon behavior tweaks").push("weapons");

        ROTARY_AUTOCANNON_ROUNDS_PER_TICK = b
                .comment("Total RAC rounds fired per game tick.",
                         "1 = stock Warium behavior (1200 RPM).",
                         "5 = 6000 RPM.")
                .defineInRange("rotaryAutocannonRoundsPerTick", 1, 1, 20);

        b.comment("Missile lifetime / active thrust time tweaks").push("missiles");

        LARGE_RADAR_MISSILE_MAX_TIME_TICKS = b
                .comment("Maximum active flight time, in ticks, for crusty_chunks:large_radar_missile_projectile.",
                         "Stock Warium value is 140 ticks.",
                         "The missile remains active while Time <= this value, then self-destructs on the next tick.",
                         "Example: 200 means active through tick 200 and self-destructs on tick 201.")
                .defineInRange("largeRadarMissileMaxTimeTicks", 140, 1, 12000);

        RADAR_SPEAR_MISSILE_MAX_TIME_TICKS = b
                .comment("Maximum active flight time, in ticks, for crusty_chunks:radar_spear_missile_projectile.",
                         "Stock Warium value is 130 ticks.",
                         "The missile remains active while Time <= this value, then self-destructs on the next tick.")
                .defineInRange("radarSpearMissileMaxTimeTicks", 130, 1, 12000);

        SEEKER_SPEAR_MISSILE_MAX_TIME_TICKS = b
                .comment("Maximum active flight time, in ticks, for crusty_chunks:seeker_spear_missile_projectile.",
                         "Stock Warium value is 130 ticks.",
                         "The missile remains active while Time <= this value, then self-destructs on the next tick.")
                .defineInRange("seekerSpearMissileMaxTimeTicks", 130, 1, 12000);

        IR_MISSILE_MAX_TIME_TICKS = b
                .comment("Maximum active flight time, in ticks, for crusty_chunks:ir_missile.",
                         "Stock Warium value is 130 ticks.",
                         "The missile remains active while Time <= this value, then self-destructs on the next tick.")
                .defineInRange("irMissileMaxTimeTicks", 130, 1, 12000);

        b.pop();

        b.pop();

        b.comment("Laser designator testing tweaks").push("laser_designator");

        LASER_DESIGNATOR_PERSIST_LOCKS_FOR_TESTING = b
                .comment("Testing-only convenience option for solo testing.",
                         "false = normal behavior: handheld laser designation must be continuously maintained and is lost when the designator stops painting or loses line-of-sight.",
                         "true = once the 5 second lock is completed, the painted target remains targetable by linked strike ordnance until that target clears it with smoke countermeasures, the designator logs out, or the server restarts.")
                .define("persistCompletedLocksUntilSmokeCountermeasure", false);

        b.pop();

        b.comment("Performance-oriented toggles").push("performance");

        DISABLE_HELI_ROTOR_EFFECT_ENTITY = b
                .comment(
                        "Disables WariumVS' short-lived HeliEffectEntity spam for both normal and large helicopter rotors.",
                        "This removes the rotor wash effect entity and its repeated nearby-entity lookup,",
                        "but keeps the actual rotor lift/force logic intact.")
                .define("disableHeliRotorEffectEntity", true);

        DISABLE_HELI_ROTOR_OBSTRUCTION_PARTICLES = b
                .comment(
                        "Disables the obstruction warning particles from helicopter rotors.",
                        "This does not change whether the rotor detects obstructions; it only suppresses the visual warning effect.")
                .define("disableHeliRotorObstructionParticles", true);

        HELI_ROTOR_OBSTRUCTION_SCAN_INTERVAL_TICKS = b
                .comment(
                        "How often helicopter rotors recompute their 16x16 / 18x18 obstruction sweep.",
                        "1 = stock behavior (every tick).",
                        "5 = recommended performance setting that keeps obstruction behavior while cutting most of the repeated scan cost.")
                .defineInRange("heliRotorObstructionScanIntervalTicks", 5, 1, 200);

        b.pop();

        SPEC = b.build();
    }

    private WariumTacticsServerConfig() {}
}
