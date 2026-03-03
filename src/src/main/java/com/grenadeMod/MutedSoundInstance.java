package com.grenadeMod;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.Nullable;

public class MutedSoundInstance implements SoundInstance {
    private final SoundInstance original;

    public MutedSoundInstance(SoundInstance original) {
        this.original = original;
    }

    @Override
    public ResourceLocation getLocation() {
        return original.getLocation();
    }

    @Override
    @Nullable
    public WeighedSoundEvents resolve(SoundManager manager) {
        return original.resolve(manager);
    }

    @Override
    public Sound getSound() {
        return original.getSound();
    }

    @Override
    public SoundSource getSource() {
        return original.getSource();
    }

    @Override
    public boolean isLooping() {
        return original.isLooping();
    }

    @Override
    public boolean isRelative() {
        return original.isRelative();
    }

    @Override
    public int getDelay() {
        return original.getDelay();
    }

    @Override
    public float getVolume() {
        float duration = (float) FlashbangClientHandler.getMuteDuration();
        float maxDuration = (float) FlashbangClientHandler.getMaxMuteDuration();
        float strength = FlashbangClientHandler.getFlashStrength();

        float alpha = 0;
        if (maxDuration > 0) {
            alpha = (duration / maxDuration) * strength;
        }
        if (alpha > 1.0f) alpha = 1.0f;
        if (alpha < 0f) alpha = 0f;

        return original.getVolume() * (1.0f - alpha);
    }

    @Override
    public float getPitch() {
        return original.getPitch();
    }

    @Override
    public double getX() {
        return original.getX();
    }

    @Override
    public double getY() {
        return original.getY();
    }

    @Override
    public double getZ() {
        return original.getZ();
    }

    @Override
    public Attenuation getAttenuation() {
        return original.getAttenuation();
    }
}
