package com.grenadeMod.compat.fuel;

import net.minecraft.core.BlockPos;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Client-only cache for the last fuel summary received from the server.
 */
public class FuelClientState {

    // last control seat / control node we queried for
    public static BlockPos lastControlPos = null;

    // fluid display name -> (amount, capacity)
    public static Map<String, long[]> lastSummary = new LinkedHashMap<>();
    public static long totalCapacityAll = 0L;

    // External (drop) tank aggregate (if any)
    // externalFluidId is a registry id string (e.g. "crusty_chunks:kerosene") or "empty".
    public static String externalFluidId = null;
    public static long externalAmount = 0L;
    public static long externalCapacity = 0L;

    public static String transponderCode = "";

    public static long lastUpdateGameTime = 0;

    public static void clear() {
        lastControlPos = null;
        lastSummary.clear();
        totalCapacityAll = 0L;
        externalFluidId = null;
        externalAmount = 0L;
        externalCapacity = 0L;
        transponderCode = "";
        lastUpdateGameTime = 0;
    }
}
