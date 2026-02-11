package com.grenadeMod.compat.tvmissile;

import com.grenadeMod.compat.ModNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class TvMissileControllerItem extends Item {
    public TvMissileControllerItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide) return InteractionResultHolder.success(player.getItemInHand(hand));

        if (!(player instanceof ServerPlayer sp)) return InteractionResultHolder.pass(player.getItemInHand(hand));

        // If already viewing something, stop first
        Entity current = sp.getCamera();
        if (current != sp) {
            // force exit (server-side) via packet path
            sp.setCamera(sp);
            ModNetworking.sendCameraViewTo(sp, sp.getId());
        }

        TvMissileEntity missile = new TvMissileEntity(level, sp);
        // Spawn slightly in front of the player's eyes so it doesn't immediately collide/clip the player.
        var spawn = sp.getEyePosition().add(sp.getLookAngle().normalize().scale(1.2));
        missile.setPos(spawn.x, spawn.y, spawn.z);
        missile.applyLook(sp.getYRot(), sp.getXRot());
        missile.setOwner(sp);
        missile.setDeltaMovement(sp.getLookAngle().normalize().scale(0.5)); // initial push

        level.addFreshEntity(missile);

        // Possess
        sp.setCamera(missile);
        ModNetworking.sendCameraViewTo(sp, missile.getId());

        return InteractionResultHolder.success(player.getItemInHand(hand));
    }
}
