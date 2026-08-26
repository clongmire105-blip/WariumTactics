package com.grenadeMod.compat.rscamera;

import com.grenadeMod.grenadeMod;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

/**
 * Server-side guardrails for RS camera viewing.
 *
 * Performance-oriented behavior:
 * - Do NOT force chunk tickets around the viewed camera.
 * - If the camera chunk unloads, the camera block disappears, or the remote camera entity is gone,
 *   immediately eject the viewer from camera mode.
 */
@Mod.EventBusSubscriber(modid = grenadeMod.MODID)
public class RsCameraServerEvents {

    private static final double MAX_CAMERA_DISTANCE_SQR = 100.0D * 100.0D;

    private static void stopViewingAndResetAim(ServerPlayer sp, boolean notifyClient) {
        if (sp == null) return;
        RsCameraViewState.Entry entry = RsCameraViewState.get(sp);
        if (entry != null) {
            try {
                com.grenadeMod.compat.laserdesignator.LaserDesignationServerEvents.forceCameraDesignationLost(sp, true);
            } catch (Throwable ignored) {}
            try {
                var lvl = sp.server.getLevel(entry.cameraDim());
                if (lvl != null) {
                    RsCameraWeaponAimBridge.applyNeutral(lvl, entry.cameraPos());
                }
            } catch (Throwable ignored) {}
        }
        if (notifyClient) RsCameraViewState.stopViewing(sp);
        else RsCameraViewState.stopViewingSilently(sp);
        RsCameraAimState.clear(sp.getUUID());
    }

    private static void clearLegacyNoDismount(ServerPlayer sp) {
        if (sp == null) return;
        RsCameraViewState.clearNoDismountGrace(sp);
    }

    private static boolean shouldStopViewingBecauseCameraIsUnavailable(ServerPlayer sp, RsCameraViewState.Entry entry) {
        if (sp == null || entry == null) return true;

        ServerLevel camLevel = sp.server.getLevel(entry.cameraDim());
        if (camLevel == null) return true;

        // Intentionally do NOT keep the camera area loaded.
        // If the chunk unloads naturally, exit camera mode.
        if (!camLevel.isLoaded(entry.cameraPos())) return true;

        // Camera block missing or replaced -> exit.
        try {
            if (!(camLevel.getBlockState(entry.cameraPos()).getBlock() instanceof RsCameraBlock)) {
                return true;
            }
        } catch (Throwable ignored) {
            return true;
        }

        // Remote camera entity missing/removed -> exit.
        try {
            Entity camEnt = camLevel.getEntity(entry.cameraEntityId());
            if (!(camEnt instanceof RsRemoteCameraEntity) || camEnt.isRemoved() || !camEnt.isAlive()) {
                return true;
            }
        } catch (Throwable ignored) {
            return true;
        }

        return false;
    }

    private static boolean shouldDisconnectBecauseTooFar(ServerPlayer sp, RsCameraViewState.Entry entry) {
        if (sp == null || entry == null) return false;

        ServerLevel camLevel = sp.server.getLevel(entry.cameraDim());
        if (camLevel == null) return false;
        if (!sp.level().dimension().equals(entry.cameraDim())) return false;

        try {
            Entity camEnt = camLevel.getEntity(entry.cameraEntityId());
            if (camEnt != null) {
                return sp.distanceToSqr(camEnt) > MAX_CAMERA_DISTANCE_SQR;
            }
        } catch (Throwable ignored) {}

        try {
            return sp.distanceToSqr(
                    entry.cameraPos().getX() + 0.5D,
                    entry.cameraPos().getY() + 0.5D,
                    entry.cameraPos().getZ() + 0.5D
            ) > MAX_CAMERA_DISTANCE_SQR;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean shouldStopViewingBecauseCardWasLost(ServerPlayer sp, RsCameraViewState.Entry entry) {
        if (sp == null || entry == null) return true;

        // If the player drops/moves/loses any Camera Control Card they had when entering,
        // boot them out. Linked status does not matter; the failsafe is item-presence based.
        int currentCount = RsCameraViewState.countCameraControlCards(sp);
        return currentCount < Math.max(1, entry.initialCameraControlCardCount());
    }

    private static boolean shouldStopViewingBecauseSeatIsUnavailable(ServerPlayer sp, RsCameraViewState.Entry entry) {
        if (sp == null || entry == null) return true;
        try {
            Entity vehicle = sp.level().getEntity(entry.vehicleId());
            return vehicle == null || vehicle.isRemoved() || !vehicle.isAlive();
        } catch (Throwable ignored) {
            return true;
        }
    }

    @SubscribeEvent
    public static void onMount(EntityMountEvent e) {
        if (!(e.getEntityMounting() instanceof ServerPlayer sp)) return;
        if (!e.isDismounting()) return;
        if (RsCameraViewState.isViewing(sp)) {
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        if (!(e.player instanceof ServerPlayer sp)) return;

        clearLegacyNoDismount(sp);

        if (!RsCameraViewState.isViewing(sp)) return;

        RsCameraViewState.Entry entry = RsCameraViewState.get(sp);
        if (entry == null) return;

        // Death/removal failsafe. Death events normally handle this, but the tick guard prevents client soft-locks
        // if another mod changes event order or skips the ordinary death path.
        if (sp.isDeadOrDying() || sp.isRemoved() || !sp.isAlive()) {
            stopViewingAndResetAim(sp, true);
            return;
        }

        // If the player dropped/moved/lost a camera control card they had on entry, exit immediately.
        // This prevents the "dropped my card and cannot exit camera mode" soft-lock.
        if (shouldStopViewingBecauseCardWasLost(sp, entry)) {
            stopViewingAndResetAim(sp, true);
            return;
        }

        // If the player's original seat/vehicle vanished, stop viewing.
        if (shouldStopViewingBecauseSeatIsUnavailable(sp, entry)) {
            stopViewingAndResetAim(sp, true);
            return;
        }

        // If the player got dismounted anyway (desync or other mods), remount while camera view is active.
        Entity vehicle = sp.level().getEntity(entry.vehicleId());
        if (vehicle != null && sp.getVehicle() == null) {
            sp.startRiding(vehicle, true);
        }

        // Hard disconnect if the camera drifts too far from the seated viewer.
        if (shouldDisconnectBecauseTooFar(sp, entry)) {
            try {
                var lvl = sp.server.getLevel(entry.cameraDim());
                if (lvl != null) {
                    RsCameraWeaponAimBridge.applyNeutral(lvl, entry.cameraPos());
                }
            } catch (Throwable ignored) {}
            RsCameraAimState.clear(sp.getUUID());
            RsCameraViewState.stopViewing(sp, true);
            return;
        }

        // Intentionally do NOT force-load chunks around the camera.
        // If the camera area unloads or the camera disappears, exit camera view immediately.
        if (shouldStopViewingBecauseCameraIsUnavailable(sp, entry)) {
            stopViewingAndResetAim(sp, true);
        }
    }

    @SubscribeEvent
    public static void onCameraBlockBreak(BlockEvent.BreakEvent e) {
        if (!(e.getLevel() instanceof ServerLevel level)) return;
        if (!(level.getBlockState(e.getPos()).getBlock() instanceof RsCameraBlock)) return;

        for (Map.Entry<java.util.UUID, RsCameraViewState.Entry> me : RsCameraViewState.getViewingEntries()) {
            RsCameraViewState.Entry entry = me.getValue();
            if (entry == null) continue;
            if (!entry.cameraDim().equals(level.dimension())) continue;
            if (!entry.cameraPos().equals(e.getPos())) continue;

            ServerPlayer sp = level.getServer().getPlayerList().getPlayer(me.getKey());
            if (sp != null) {
                stopViewingAndResetAim(sp, true);
            }
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        stopViewingAndResetAim(sp, true);
        clearLegacyNoDismount(sp);
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        stopViewingAndResetAim(sp, true);
        clearLegacyNoDismount(sp);
    }

    @SubscribeEvent
    public static void onRespawn(PlayerRespawnEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        stopViewingAndResetAim(sp, true);
        clearLegacyNoDismount(sp);
    }

    @SubscribeEvent
    public static void onLogin(PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        // Rejoin recovery: if the client disconnected while possessing an RS camera, its JVM-side
        // client state may still think it is viewing. Push a harmless stop packet on login so the
        // camera entity, shader, HUD, and mouse overrides are all reset before normal play resumes.
        RsCameraAimState.clear(sp.getUUID());
        clearLegacyNoDismount(sp);
        RsCameraViewState.stopViewing(sp, false);
    }

    @SubscribeEvent
    public static void onLogout(PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        stopViewingAndResetAim(sp, false);
        clearLegacyNoDismount(sp);
    }

    @SubscribeEvent
    public static void onDimChange(PlayerChangedDimensionEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        stopViewingAndResetAim(sp, true);
        clearLegacyNoDismount(sp);
    }
}
