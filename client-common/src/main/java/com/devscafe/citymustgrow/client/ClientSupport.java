package com.devscafe.citymustgrow.client;

import net.minecraft.client.Minecraft;

/** Small client-side checks and helpers shared by every screen and overlay. */
public final class ClientSupport {

    private ClientSupport() {
    }

    /** Whether this client is the host of its own integrated (singleplayer) server. */
    public static boolean isHostingLocally(Minecraft client) {
        return client.hasSingleplayerServer();
    }

    /** Pure, testable without a running client: screens use it to keep layouts in bounds. */
    public static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
