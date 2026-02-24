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

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();

        b.comment("Energy generation tweaks").push("energy");

        SOLAR_FE_PER_TICK = b
                .comment("FE/t injected into the block below a Solar Generator when it has sky access (server-side).",
                         "Default is 20 to match WariumTactics' boosted solar output.")
                .defineInRange("solarGeneratorFePerTick", 20, 0, 1_000_000);

        b.pop();

        SPEC = b.build();
    }

    private WariumTacticsServerConfig() {}
}
