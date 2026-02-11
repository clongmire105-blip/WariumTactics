package com.grenadeMod.compat;

import com.grenadeMod.grenadeMod;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Forces Valkyrien Skies explosionBlastForce in the *world* serverconfig
 * so VS 2.4 actually uses 50.0 instead of its ridiculous default.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class VsExplosionForcePatcher {

    private static final String VS_SERVER_FILE_NAME = "vs_server.json";
    private static final String VS_SUBFOLDER = "valkyrienskies";
    private static final double TARGET_FORCE = 50.0D;

    public static void onCommonSetup(final net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent event) {
        // This is a placeholder if we want to do something in common setup
        // But the actual patching happens when the server starts.
    }

    @SubscribeEvent
    public static void onServerAboutToStart(ServerAboutToStartEvent event) {
        MinecraftServer server = event.getServer();

        // Root of the save: .minecraft/saves/<world> on SP, or the dedicated world dir
        Path worldRoot = server.getWorldPath(LevelResource.ROOT);
        Path serverConfigDir = worldRoot.resolve("serverconfig");

        // Common layouts:
        //  1) <world>/serverconfig/vs_server.json
        //  2) <world>/serverconfig/valkyrienskies/vs_server.json
        patchVsConfig(serverConfigDir.resolve(VS_SERVER_FILE_NAME));
        patchVsConfig(serverConfigDir.resolve(VS_SUBFOLDER).resolve(VS_SERVER_FILE_NAME));
    }

    private static void patchVsConfig(Path configPath) {
        try {
            if (!Files.exists(configPath)) {
                grenadeMod.LOGGER.debug("[VS Explosion Forcer] VS config not found at {}", configPath);
                return;
            }

            Gson gson = new GsonBuilder().setPrettyPrinting().create();
            JsonObject root;

            try (Reader reader = Files.newBufferedReader(configPath, StandardCharsets.UTF_8)) {
                root = gson.fromJson(reader, JsonObject.class);
            }

            if (root == null) {
                root = new JsonObject();
            }

            // Force the actual VS key
            root.addProperty("explosionBlastForce", TARGET_FORCE);

            // If we ever wrote some custom key before, clean it up
            root.remove("adjustedexplosionBlastForce");

            try (Writer writer = Files.newBufferedWriter(
                    configPath,
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING
            )) {
                gson.toJson(root, writer);
            }

            grenadeMod.LOGGER.info(
                    "[VS Explosion Forcer] Set explosionBlastForce={} in {}",
                    TARGET_FORCE, configPath
            );
        } catch (Exception e) {
            grenadeMod.LOGGER.error(
                    "[VS Explosion Forcer] Failed to patch VS config at {}",
                    configPath,
                    e
            );
        }
    }
}
