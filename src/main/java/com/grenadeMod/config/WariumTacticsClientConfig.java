package com.grenadeMod.config;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Client-side configuration for Warium Tactics.
 *
 * Values live in: config/wariumtactics-client.toml
 */
public final class WariumTacticsClientConfig {
    public static final ForgeConfigSpec SPEC;

    /**
     * Independent GUI scale for the pilot NOSE RADAR HUD panel.
     * 0 follows Minecraft's current GUI scale. 1-8 force that radar-specific GUI scale.
     */
    public static final ForgeConfigSpec.IntValue RADAR_HUD_GUI_SCALE;

    /** When enabled, right-click toggles the SOFLAM optics instead of requiring a held button. */
    public static final ForgeConfigSpec.BooleanValue SOFLAM_TOGGLE_USE;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();

        b.comment("Client-side HUD rendering options").push("hud");

        RADAR_HUD_GUI_SCALE = b
                .comment("Independent GUI scale for the pilot NOSE RADAR HUD panel.",
                         "0 = follow Minecraft's normal GUI scale.",
                         "1-8 = render the radar HUD as if Minecraft's GUI scale were set to that value.",
                         "Example: set this to 3 to keep the radar at GUI scale 3 while Minecraft itself is at GUI scale 4.")
                .defineInRange("radarHudGuiScale", 0, 0, 8);

        b.pop();

        b.comment("SOFLAM input options").push("soflam");

        SOFLAM_TOGGLE_USE = b
                .comment("Use right-click as a toggle for the SOFLAM optics.",
                         "false = hold right-click to use the SOFLAM.",
                         "true = right-click once to enter and again to leave the SOFLAM view.")
                .define("toggleUse", false);

        b.pop();

        SPEC = b.build();
    }

    private WariumTacticsClientConfig() {}
}
