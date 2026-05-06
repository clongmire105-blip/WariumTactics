package com.grenadeMod.client.asval;

import com.grenadeMod.compat.asval.AsValAnimatedItem;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

public final class AsValClientAnimHooks {
    private AsValClientAnimHooks() {}

    public static void onAsValAnim(int entityId, String animKey, long seq) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) return;

        net.minecraft.world.entity.Entity entity = mc.level.getEntity(entityId);
        if (!(entity instanceof net.minecraft.world.entity.LivingEntity livingEntity)) return;

        ItemStack stack = livingEntity.getMainHandItem();
        if (!(stack.getItem() instanceof AsValAnimatedItem)) return;

        var tag = stack.getOrCreateTag();
        long seen = tag.getLong(AsValAnimatedItem.NBT_ANIM_SEQ + "Seen");
        String queued = tag.getString(AsValAnimatedItem.NBT_GECKO_ANIM);
        String playing = tag.getString(AsValAnimatedItem.NBT_GECKO_PLAYING);

        if (entityId == mc.player.getId()) {
            if (seq <= seen) {
                return;
            }

            long localSeq = tag.getLong(AsValAnimatedItem.NBT_ANIM_SEQ);
            if (localSeq == seq && ((animKey != null && animKey.equals(queued)) || (animKey != null && animKey.equals(playing)))) {
                return;
            }
        }

        long now = mc.level.getGameTime();
        tag.putLong(AsValAnimatedItem.NBT_ANIM_SEQ, seq);
        tag.putString(AsValAnimatedItem.NBT_GECKO_ANIM, animKey == null ? "" : animKey);
        tag.putString(AsValAnimatedItem.NBT_GECKO_PLAYING, "empty");
        tag.putString(AsValAnimatedItem.NBT_ACTIVE_LOOP, "");
        tag.putLong(AsValAnimatedItem.NBT_CLIENT_ANIM_END, now + AsValAnimatedItem.durationTicksFor(animKey));
    }
}
