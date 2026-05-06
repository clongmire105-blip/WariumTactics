package com.grenadeMod.client;

/**
 * Legacy camera possession handler from the removed CCTV/RemoteSight system.
 * The new RS Camera system lives under com.grenadeMod.compat.rscamera.
 *
 * This class is intentionally left as a no-op to avoid compile errors when
 * older source trees still reference it.
 */
public final class ClientPossessionHandler {
    private ClientPossessionHandler() {}
}
