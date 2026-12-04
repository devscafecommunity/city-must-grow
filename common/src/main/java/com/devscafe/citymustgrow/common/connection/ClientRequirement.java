package com.devscafe.citymustgrow.common.connection;

import com.devscafe.citymustgrow.protocol.ProtocolVersion;
import net.minecraft.network.chat.Component;

/**
 * The mod is required on both sides: custom entities, blocks, items and screens need it on the
 * client. A client that cannot receive {@link com.devscafe.citymustgrow.protocol.Handshake} on
 * this build's versioned channel is missing the mod or runs another version, and is refused.
 */
public final class ClientRequirement {

    public static final String MISSING_CLIENT_KEY = "citymustgrow.connection.missing_client";

    private ClientRequirement() {
    }

    /**
     * Disconnect reason. A client without the mod has no translation for the key, so the English
     * fallback is what it shows; a client on another version shows its own translation.
     */
    public static Component missingClient() {
        return Component.translatableWithFallback(
                MISSING_CLIENT_KEY,
                "This server runs City Must Grow (protocol v%s). Install the same version of the mod to join.",
                ProtocolVersion.CURRENT);
    }
}
