package com.grenadeMod.compat.camera;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Legacy RemoteSight UI (pre-revamp).
 *
 * The RS Camera revamp no longer uses this screen. It is kept as a no-op stub so that any leftover
 * references in older branches/workspaces do not break compilation.
 */
public class RemoteSightScreen extends Screen {

    public RemoteSightScreen() {
        super(Component.literal("Remote Sight (Legacy)"));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
