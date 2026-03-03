package com.grenadeMod.client;

import com.grenadeMod.SirenBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

public class SirenSoundInstance extends AbstractTickableSoundInstance {
    private final BlockPos pos;
    private final SirenBlockEntity blockEntity;

    public SirenSoundInstance(SoundEvent sound, BlockPos pos, SirenBlockEntity blockEntity) {
        super(sound, SoundSource.BLOCKS, net.minecraft.util.RandomSource.create());
        this.pos = pos;
        this.blockEntity = blockEntity;
        this.x = pos.getX() + 0.5;
        this.y = pos.getY() + 0.5;
        this.z = pos.getZ() + 0.5;
        this.looping = true;
        this.delay = 0;
        this.volume = 1.0F;
        this.pitch = 1.0F;
        this.relative = false;
    }

    @Override
    public void tick() {
        if (this.blockEntity.isRemoved() || !this.blockEntity.isPowered()) {
            this.stop();
        } else {
            // Update position in case it moves (though unlikely for this block)
            this.x = pos.getX() + 0.5;
            this.y = pos.getY() + 0.5;
            this.z = pos.getZ() + 0.5;
            
            // Manual volume calculation for a steeper drop-off
            net.minecraft.client.player.LocalPlayer player = Minecraft.getInstance().player;
            if (player != null) {
                double distanceSqr = player.distanceToSqr(this.x, this.y, this.z);
                double maxDistance = 400.0;
                double maxDistanceSqr = maxDistance * maxDistance;
                
                if (distanceSqr >= maxDistanceSqr) {
                    this.volume = 0.0F;
                } else {
                    // Linear drop-off: 1.0 at 0 blocks, 0.0 at 400 blocks
                    this.volume = (float) (1.0 - (Math.sqrt(distanceSqr) / maxDistance));
                }
            }
        }
    }
}
