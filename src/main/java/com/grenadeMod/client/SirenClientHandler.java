package com.grenadeMod.client;

import com.grenadeMod.SirenBlockEntity;
import net.minecraft.core.BlockPos;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import java.util.Map;

@Mod.EventBusSubscriber(value = Dist.CLIENT)
@OnlyIn(Dist.CLIENT)
public final class SirenClientHandler {

    private SirenClientHandler() {}

    // Run once per second to keep overhead low
    private static int scanCooldown = 0;

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;

        // Drop stale sounds every tick (cheap)
        SirenSoundManager.pruneStopped(level);

        // Scan for powered sirens every 20 ticks
        if (--scanCooldown > 0) return;
        scanCooldown = 20;

        // Iterate loaded block entities safely in 1.20.1:
        // The reliable API is to walk loaded chunks around the player
        // (no public "blockEntityList" field on ClientLevel in this version).
        if (mc.player == null) return;

        int radiusChunks = 8; // 8 chunks = 128 blocks in each direction
        int playerChunkX = mc.player.chunkPosition().x;
        int playerChunkZ = mc.player.chunkPosition().z;

        for (int cx = playerChunkX - radiusChunks; cx <= playerChunkX + radiusChunks; cx++) {
            for (int cz = playerChunkZ - radiusChunks; cz <= playerChunkZ + radiusChunks; cz++) {
                var chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;

                for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
                    BlockEntity be = entry.getValue();
                    if (be instanceof SirenBlockEntity siren && siren.isPowered()) {
                        SirenSoundManager.ensurePlaying(siren);
                    }
                }
            }
        }
    }
}
