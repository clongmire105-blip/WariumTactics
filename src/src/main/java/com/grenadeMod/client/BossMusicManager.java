package com.grenadeMod.client;

import com.grenadeMod.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.SoundManager;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import com.grenadeMod.grenadeMod;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public class BossMusicManager {
    private static BossMusicSoundInstance activeInstance = null;
    private static boolean isBeingTargeted = false;
    private static int targetTimeout = 0;

    private static int activeEradicatorId = -1;
    private static float eradicatorHealth = 0;
    private static float eradicatorMaxHealth = 0;
    private static int statsTimeout = 0;

    public static void setTargeted(boolean targeted, int eradicatorId) {
        isBeingTargeted = targeted;
        if (targeted) {
            activeEradicatorId = eradicatorId;
            targetTimeout = 100; // Reset timeout (5 seconds)
        } else {
            // Don't immediately clear activeEradicatorId to allow fade out and health bar to persist briefly
        }
    }

    public static void updateEradicatorStats(int entityId, float health, float maxHealth) {
        if (isBeingTargeted && entityId == activeEradicatorId) {
            eradicatorHealth = health;
            eradicatorMaxHealth = maxHealth;
            statsTimeout = 100; // 5 seconds
        }
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        if (targetTimeout > 0) {
            targetTimeout--;
            if (targetTimeout == 0) {
                isBeingTargeted = false;
            }
        }

        if (statsTimeout > 0) {
            statsTimeout--;
            if (statsTimeout == 0) {
                activeEradicatorId = -1;
                eradicatorHealth = 0;
                eradicatorMaxHealth = 0;
            }
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            if (activeInstance != null) {
                mc.getSoundManager().stop(activeInstance);
                activeInstance = null;
            }
            activeEradicatorId = -1;
            isBeingTargeted = false;
            return;
        }

        if (isBeingTargeted && activeEradicatorId != -1) {
            net.minecraft.world.entity.Entity eradicator = mc.level.getEntity(activeEradicatorId);
            if (activeInstance == null || !mc.getSoundManager().isActive(activeInstance)) {
                if (eradicator != null && eradicator.isAlive()) {
                    activeInstance = new BossMusicSoundInstance(ModSounds.BIG_BOSS.get(), eradicator);
                    mc.getSoundManager().play(activeInstance);
                }
            } else {
                activeInstance.stopFadeOut();
            }
        } else {
            if (activeInstance != null) {
                activeInstance.startFadeOut();
                if (!mc.getSoundManager().isActive(activeInstance)) {
                    activeInstance = null;
                }
            }
        }
    }

    @SubscribeEvent
    public static void onRenderGui(net.minecraftforge.client.event.RenderGuiOverlayEvent.Post event) {
        if (statsTimeout > 0 && activeEradicatorId != -1 && eradicatorMaxHealth > 0) {
            renderBossBar(event.getGuiGraphics(), event.getWindow().getGuiScaledWidth(), event.getWindow().getGuiScaledHeight());
        }
    }

    private static void renderBossBar(net.minecraft.client.gui.GuiGraphics graphics, int width, int height) {
        int barWidth = 182;
        int barHeight = 5;
        int x = (width - barWidth) / 2;
        int y = 12;

        float healthPercent = eradicatorHealth / eradicatorMaxHealth;
        int filledWidth = (int) (healthPercent * barWidth);

        // Background (gray/black)
        graphics.fill(x, y, x + barWidth, y + barHeight, 0xFF000000);
        // Foreground (red)
        graphics.fill(x, y, x + filledWidth, y + barHeight, 0xFFFF0000);

        // Label
        String text = "Eradicator";
        int textWidth = Minecraft.getInstance().font.width(text);
        graphics.drawString(Minecraft.getInstance().font, text, (width - textWidth) / 2, y - 10, 0xFFFF0000, true);
    }
}
