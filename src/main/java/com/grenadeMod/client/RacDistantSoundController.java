package com.grenadeMod.client;

import com.grenadeMod.grenadeMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Replaces Warium's stock RAC far layer with a distance-aware two-stage client sound: 
 * - distant shot loop starts immediately
 * - distant BRRT loop starts after a real speed-of-sound delay based on listener distance
 *
 * We key off the stock crusty_chunks:brtttfar playback, suppress it, and maintain a tiny local
 * firing episode per heard RAC source. This keeps burst duration mirrored for both long sprays and
 * short trigger taps without needing extra packets.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class RacDistantSoundController {
    private static final ResourceLocation STOCK_RAC_FAR = new ResourceLocation("crusty_chunks", "brtttfar");

    /** Only listeners at or beyond this range switch to the distant two-layer soundscape. */
    private static final double MIN_DISTANT_DISTANCE_BLOCKS = 96.0D;

    /** Merge nearby successive far-shot events into one firing episode (helps for ship movement / burst fire). */
    private static final double MERGE_RADIUS_SQR = 12.0D * 12.0D;

    /** Small grace so the loop doesn't stop on the exact tick a burst ends. */
    private static final long END_GRACE_TICKS = 1L;

    private static final Map<Integer, Episode> ACTIVE = new HashMap<>();
    private static int NEXT_ID = 1;

    private RacDistantSoundController() {}

    @SubscribeEvent
    public static void onPlaySound(PlaySoundEvent event) {
        SoundInstance sound = event.getSound();
        if (sound == null) return;

        ResourceLocation id = sound.getLocation();
        if (!STOCK_RAC_FAR.equals(id)) return;

        // Always suppress the stock far layer. Near listeners keep the normal near/crack layers only.
        event.setSound(null);

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || mc.player == null) return;

        Vec3 source = new Vec3(sound.getX(), sound.getY(), sound.getZ());
        LocalPlayer player = mc.player;
        double distance = player.position().distanceTo(source);
        if (distance < MIN_DISTANT_DISTANCE_BLOCKS) return;

        long now = mc.level.getGameTime();
        Episode episode = findOrCreateEpisode(source, now, distance);
        episode.refresh(now, source, distance);
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) {
            ACTIVE.clear();
            return;
        }

        long now = mc.level.getGameTime();
        Iterator<Map.Entry<Integer, Episode>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Episode episode = it.next().getValue();
            episode.tick(mc, now);
            if (episode.isFinished(now)) {
                it.remove();
            }
        }
    }

    private static Episode findOrCreateEpisode(Vec3 source, long now, double distance) {
        for (Episode episode : ACTIVE.values()) {
            if (episode.canMerge(source, now)) {
                return episode;
            }
        }

        Episode episode = new Episode(source, now, distance);
        ACTIVE.put(NEXT_ID++, episode);
        return episode;
    }

    private static int computeDelayTicks(double distanceBlocks) {
        // Speed of sound ~343 m/s. Treat 1 block ~= 1 meter. At 20 ticks/s, ~17.15 blocks per tick.
        return Math.max(1, Mth.floor((distanceBlocks / 17.15D) + 0.5D));
    }

    static final class Episode {
        private long firstShotTick;
        private long lastShotTick;
        private Vec3 source;
        private int delayTicks;
        private boolean shotStarted;
        private boolean muzzleStarted;

        Episode(Vec3 source, long firstShotTick, double distance) {
            this.source = source;
            this.firstShotTick = firstShotTick;
            this.lastShotTick = firstShotTick;
            this.delayTicks = computeDelayTicks(distance);
        }

        boolean canMerge(Vec3 candidateSource, long now) {
            return now - lastShotTick <= 4L && source.distanceToSqr(candidateSource) <= MERGE_RADIUS_SQR;
        }

        void refresh(long now, Vec3 source, double distance) {
            this.source = source;
            this.lastShotTick = now;
            if (!this.muzzleStarted) {
                this.delayTicks = computeDelayTicks(distance);
            }
        }

        void tick(Minecraft mc, long now) {
            if (!shotStarted) {
                shotStarted = true;
                mc.getSoundManager().play(new RacDistantLoopSound(this, RacDistantLoopSound.Layer.SHOT));
            }

            if (!muzzleStarted && now >= firstShotTick + delayTicks) {
                muzzleStarted = true;
                mc.getSoundManager().play(new RacDistantLoopSound(this, RacDistantLoopSound.Layer.MUZZLE));
            }
        }

        boolean shouldPlayShot(long now) {
            return now <= lastShotTick + END_GRACE_TICKS;
        }

        boolean shouldPlayMuzzle(long now) {
            return now >= firstShotTick + delayTicks && now <= lastShotTick + delayTicks + END_GRACE_TICKS;
        }

        boolean isFinished(long now) {
            return now > lastShotTick + delayTicks + END_GRACE_TICKS + 2L;
        }

        Vec3 getSource() {
            return source;
        }
    }
}
