package com.grenadeMod.compat.tvmissile;

import java.util.Optional;
import java.util.UUID;

/**
 * Shared server-side contract for TV-guided ordnance that can be controlled by
 * the existing TV missile camera/view packet path.
 */
public interface TvGuidedOrdnanceEntity {
    Optional<UUID> getControllerUuid();
    void clearController();
    int getCameraEntityId();
    void setCameraEntityId(int cameraEntityId);
    void setDesiredView(float yaw, float pitch);
    void stopControllerView(boolean removeCamera);
    void selfDestruct();
}
