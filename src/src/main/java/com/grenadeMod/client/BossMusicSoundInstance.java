package com.grenadeMod.client;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

import net.minecraft.world.entity.Entity;

public class BossMusicSoundInstance extends AbstractTickableSoundInstance {
    private final Entity entity;
    private boolean shouldFadeOut = false;
    private float fadeVolume = 0.01F;
    private static final float FADE_SPEED = 0.005F; // Slow fade
    private static final float MAX_DISTANCE = 100.0F;

    public BossMusicSoundInstance(SoundEvent sound, Entity entity) {
        super(sound, SoundSource.PLAYERS, RandomSource.create());
        this.entity = entity;
        this.looping = true;
        this.delay = 0;
        this.volume = 0.01F; // Start quiet
        this.pitch = 1.0F;
        this.relative = false; // Not relative to player
        this.x = (float) entity.getX();
        this.y = (float) entity.getY();
        this.z = (float) entity.getZ();
    }

    public void startFadeOut() {
        this.shouldFadeOut = true;
    }

    public void stopFadeOut() {
        this.shouldFadeOut = false;
    }

    @Override
    public void tick() {
        if (entity == null || entity.isRemoved() || !entity.isAlive()) {
            this.stop();
            return;
        }

        this.x = (float) entity.getX();
        this.y = (float) entity.getY();
        this.z = (float) entity.getZ();

        if (shouldFadeOut) {
            fadeVolume -= FADE_SPEED;
            if (fadeVolume <= 0) {
                fadeVolume = 0;
                this.stop();
            }
        } else {
            if (fadeVolume < 1.0F) {
                fadeVolume += FADE_SPEED * 2; // Fade in faster than fade out
                if (fadeVolume > 1.0F) fadeVolume = 1.0F;
            }
        }

        // Apply distance attenuation manually for 100 blocks radius
        net.minecraft.client.player.LocalPlayer player = net.minecraft.client.Minecraft.getInstance().player;
        if (player != null) {
            float dist = (float) player.distanceTo(entity);
            float distanceVolume = 1.0F - (dist / MAX_DISTANCE);
            if (distanceVolume < 0) distanceVolume = 0;
            this.volume = fadeVolume * distanceVolume;
        } else {
            this.volume = fadeVolume;
        }
    }
}
