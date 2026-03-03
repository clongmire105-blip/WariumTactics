package com.grenadeMod.client.ks23;

import com.grenadeMod.compat.ks23.Ks23AnimatedItem;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

public final class Ks23ClientAnimHooks {
    private Ks23ClientAnimHooks() {}

    private static int durationTicks(String key) {
        if (key == null) return 0;
        return switch (key) {
            case "rack" -> 20;   // 1.0s :contentReference[oaicite:1]{index=1}
            case "reload" -> 15; // 0.75s :contentReference[oaicite:2]{index=2}
            case "fire" -> 5;    // 0.25s :contentReference[oaicite:3]{index=3}
            default -> 10;
        };
    }

    public static void onKs23Anim(int entityId, String animKey, long seq) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) return;

        net.minecraft.world.entity.Entity e = mc.level.getEntity(entityId);
        if (!(e instanceof net.minecraft.world.entity.LivingEntity le)) return;

        ItemStack stack = le.getMainHandItem();
        if (!(stack.getItem() instanceof Ks23AnimatedItem)) return;

        var tag = stack.getOrCreateTag();

        // Record “play this one-shot until client time reaches end tick”
        long now = mc.level.getGameTime();
        tag.putLong(Ks23AnimatedItem.NBT_ANIM_SEQ, seq);
        tag.putString(Ks23AnimatedItem.NBT_GECKO_ANIM, animKey == null ? "" : animKey);
        tag.putString(Ks23AnimatedItem.NBT_GECKO_PLAYING, "empty");
        tag.putLong(Ks23AnimatedItem.NBT_CLIENT_ANIM_END, now + durationTicks(animKey));
    }
}