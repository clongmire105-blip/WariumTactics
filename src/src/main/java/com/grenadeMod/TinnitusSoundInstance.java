package com.grenadeMod;

import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

public class TinnitusSoundInstance extends AbstractTickableSoundInstance {

    public TinnitusSoundInstance(SoundEvent soundEvent) {
        super(soundEvent, SoundSource.PLAYERS, net.minecraft.util.RandomSource.create());
        this.looping = true;
        this.delay = 0;
        this.volume = 1.0F;
        this.pitch = 1.0F;
        this.relative = true; // Relative to player
    }

    @Override
    public void tick() {
        int duration = FlashbangClientHandler.getFlashDuration();
        int maxDuration = FlashbangClientHandler.getMaxFlashDuration();
        float strength = FlashbangClientHandler.getFlashStrength();

        if (duration <= 0) {
            this.stop();
        } else {
            // Match the alpha calculation in FlashbangClientHandler.onRenderGuiOverlay
            float alpha = ((float) duration / (float) maxDuration) * strength;
            if (alpha > 1.0f) alpha = 1.0f;
            this.volume = alpha;
        }
    }
}
