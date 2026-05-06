package com.grenadeMod.client;

import com.grenadeMod.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** Local looping sound bound to a remote RAC firing episode. */
public final class RacDistantLoopSound extends AbstractTickableSoundInstance {
    public enum Layer { SHOT, MUZZLE }

    private final RacDistantSoundController.Episode episode;
    private final Layer layer;

    public RacDistantLoopSound(RacDistantSoundController.Episode episode, Layer layer) {
        super(resolveSound(layer), SoundSource.BLOCKS, net.minecraft.util.RandomSource.create());
        this.episode = episode;
        this.layer = layer;
        this.looping = true;
        this.delay = 0;
        this.volume = 1.0F;
        this.pitch = 1.0F;
        this.relative = false;
        syncPosition();
    }

    private static SoundEvent resolveSound(Layer layer) {
        return switch (layer) {
            case SHOT -> ModSounds.RAC_DISTANT_SHOT.get();
            case MUZZLE -> ModSounds.RAC_DISTANT_BRTTT.get();
        };
    }

    @Override
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) {
            stop();
            return;
        }

        syncPosition();
        long now = mc.level.getGameTime();
        boolean active = switch (layer) {
            case SHOT -> episode.shouldPlayShot(now);
            case MUZZLE -> episode.shouldPlayMuzzle(now);
        };

        if (!active) {
            stop();
        }
    }

    private void syncPosition() {
        Vec3 src = episode.getSource();
        this.x = src.x;
        this.y = src.y;
        this.z = src.z;
    }
}
