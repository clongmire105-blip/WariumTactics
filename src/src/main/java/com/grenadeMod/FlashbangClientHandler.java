package com.grenadeMod;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public class FlashbangClientHandler {
    private static int flashDuration = 0;
    private static int maxFlashDuration = 0;
    private static int muteDuration = 0;
    private static int maxMuteDuration = 0;
    private static float flashStrength = 1.0f;
    private static SoundInstance tinnitusSoundInstance = null;
    private static boolean isMutingActive = false;

    public static void receiveFlashbang(int duration, float strength) {
        flashDuration = duration;
        maxFlashDuration = duration;
        muteDuration = (int) (duration * 1.5f);
        maxMuteDuration = muteDuration;
        flashStrength = strength;
        isMutingActive = true;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            SoundManager soundManager = mc.getSoundManager();
            if (tinnitusSoundInstance != null) {
                soundManager.stop(tinnitusSoundInstance);
            }

            // Mute all current sounds
            soundManager.stop(null, null); // This stops everything, maybe too aggressive

            tinnitusSoundInstance = new TinnitusSoundInstance(ModSounds.TINNITUS.get());
            soundManager.play(tinnitusSoundInstance);
        }
    }
/**
 * Flash-only (no tinnitus / no muting). Used by 4-Gauge Zvezda.
 */
public static void receiveFlashOnly(int duration, float strength) {
    flashDuration = duration;
    maxFlashDuration = duration;
    muteDuration = 0;
    maxMuteDuration = 0;
    flashStrength = strength;
    isMutingActive = false;
    // intentionally no sound changes
}



    public static int getFlashDuration() {
        return flashDuration;
    }

    public static int getMaxFlashDuration() {
        return maxFlashDuration;
    }

    public static int getMuteDuration() {
        return muteDuration;
    }

    public static int getMaxMuteDuration() {
        return maxMuteDuration;
    }

    public static float getFlashStrength() {
        return flashStrength;
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            if (flashDuration > 0) {
                flashDuration--;
                if (flashDuration == 0) {
                    if (tinnitusSoundInstance != null) {
                        Minecraft.getInstance().getSoundManager().stop(tinnitusSoundInstance);
                        tinnitusSoundInstance = null;
                    }
                }
            }

            if (muteDuration > 0) {
                muteDuration--;
                if (muteDuration == 0) {
                    isMutingActive = false;
                }
            } else if (isMutingActive) {
                isMutingActive = false;
            }
        }
    }

    @SubscribeEvent
    public static void onPlaySound(PlaySoundEvent event) {
        if (isMutingActive && event.getSound() != null) {
            // Don't mute the tinnitus sound
            ResourceLocation soundLoc = event.getSound().getLocation();
            if (soundLoc != null && soundLoc.getNamespace().equals(grenadeMod.MODID) && soundLoc.getPath().equals("tinnitus")) {
                return;
            }

            // In 1.20.1, PlaySoundEvent has setSound(SoundInstance)
            // We can wrap the sound to adjust its volume.
            event.setSound(new MutedSoundInstance(event.getSound()));
        }
    }

    @SubscribeEvent
    public static void onRenderGuiOverlay(RenderGuiOverlayEvent.Post event) {
        if (flashDuration > 0) {
            float alpha = ((float) flashDuration / (float) maxFlashDuration) * flashStrength;
            // Cap alpha to 1.0
            if (alpha > 1.0f) alpha = 1.0f;
            
            int color = ((int) (alpha * 255) << 24) | 0xFFFFFF;
            int width = event.getWindow().getGuiScaledWidth();
            int height = event.getWindow().getGuiScaledHeight();
            
            event.getGuiGraphics().fill(0, 0, width, height, color);
        }
    }
}
