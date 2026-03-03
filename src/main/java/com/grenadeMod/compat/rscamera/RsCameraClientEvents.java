package com.grenadeMod.compat.rscamera;

import com.grenadeMod.compat.ValkyrienSkiesHelper;
import com.grenadeMod.grenadeMod;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

/** Client-side camera placement + dismount locking while viewing. */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID, value = Dist.CLIENT)
public class RsCameraClientEvents {

    private static boolean lastViewing;
    private static int postExitNoDismountTicks;

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        boolean viewing = RsCameraClientState.isViewing();

        if (viewing && !lastViewing) {
            // Enter
            FreeCameraApiBridge.begin();
            postExitNoDismountTicks = 0;
        } else if (!viewing && lastViewing) {
            // Exit
            FreeCameraApiBridge.end();
            // Prevent the common "I was holding shift" immediate dismount when re-seating.
            postExitNoDismountTicks = 40;
        }
        lastViewing = viewing;

        // While viewing OR just after exiting, suppress shift to avoid dismount loops.
        if (viewing || postExitNoDismountTicks > 0) {
            try {
                mc.options.keyShift.setDown(false);
            } catch (Throwable ignored) {}
        }
        if (postExitNoDismountTicks > 0) postExitNoDismountTicks--;

        if (!viewing) return;


// Compute camera anchor position (supports VS ships)
BlockPos anchor = RsCameraClientState.getAnchorPos();
if (anchor == null) return;

Vec3 shipyardCenter = Vec3.atCenterOf(anchor);

boolean viewerOnShip = false;
if (ModList.get().isLoaded("valkyrienskies")) {
    try {
        // If the viewer is on a ship, their render space is already ship-relative; don't double-transform.
        viewerOnShip = org.valkyrienskies.mod.common.VSGameUtilsKt.getShipManagingPos(mc.level, mc.player.blockPosition()) != null;
    } catch (Throwable ignored) {
        viewerOnShip = false;
    }
}

// Refresh base yaw each tick so camera facing stays correct on rotating ships.
RsCameraClientState.refreshBaseYaw(mc.level, viewerOnShip);

Vec3 camPos = shipyardCenter;
if (ModList.get().isLoaded("valkyrienskies") && !viewerOnShip) {
    camPos = ValkyrienSkiesHelper.toWorldCoordinates(mc.level, shipyardCenter);
}

// Offset slightly forward/up so the camera is not inside the block
double x = camPos.x;
double y = camPos.y + 0.25;
double z = camPos.z;

        float yaw = RsCameraClientState.getCamYaw();
        float pitch = RsCameraClientState.getCamPitch();

        FreeCameraApiBridge.setTransform(x, y, z, yaw, pitch);
    }
}
