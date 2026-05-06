package com.grenadeMod.client;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import com.grenadeMod.ModSounds;
import com.grenadeMod.SirenBlockEntity;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;

import java.util.Iterator;
import java.util.Map;
import java.util.WeakHashMap;

@OnlyIn(Dist.CLIENT)
public final class SirenSoundManager {

    private SirenSoundManager() {}

    // Weak keys so unloaded BEs can be GC'd
    private static final WeakHashMap<SirenBlockEntity, AbstractTickableSoundInstance> ACTIVE = new WeakHashMap<>();

    public static void ensurePlaying(SirenBlockEntity be) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        // If we already track one, keep it (the sound instance stops itself when siren unpowered)
        if (ACTIVE.containsKey(be)) return;

        AbstractTickableSoundInstance sound =
                new SirenSoundInstance(ModSounds.AIR_RAID.get(), be.getBlockPos(), be);

        ACTIVE.put(be, sound);
        mc.getSoundManager().play(sound);
    }

    /**
     * Remove entries whose BE is gone or whose sound is no longer active.
     * This keeps ACTIVE from growing forever.
     */
    public static void pruneStopped(ClientLevel level) {
        Minecraft mc = Minecraft.getInstance();
        var soundManager = mc.getSoundManager();

        Iterator<Map.Entry<SirenBlockEntity, AbstractTickableSoundInstance>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<SirenBlockEntity, AbstractTickableSoundInstance> e = it.next();

            SirenBlockEntity be = e.getKey();
            AbstractTickableSoundInstance inst = e.getValue();

            // BE removed/unloaded OR sound manager no longer has it active
            if (be == null || be.isRemoved() || !soundManager.isActive(inst)) {
                it.remove();
            }
        }
    }
}
