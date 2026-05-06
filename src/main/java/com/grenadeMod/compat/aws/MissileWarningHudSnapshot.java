package com.grenadeMod.compat.aws;

public record MissileWarningHudSnapshot(
        int urgency,
        double distance,
        String label,
        long lastSeenTick
) {
    public static MissileWarningHudSnapshot none() {
        return new MissileWarningHudSnapshot(0, 0.0D, "", -9999L);
    }

    public boolean active() {
        return urgency > 0;
    }
}
