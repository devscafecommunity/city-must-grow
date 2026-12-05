package com.devscafe.citymustgrow.common.connection;

import com.devscafe.citymustgrow.common.LoaderPlatform;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * Sends this mod's payloads to players whose client takes them. Every real player does (the
 * handshake refuses clients without the mod), but a connection without the channel (a GameTest's
 * fake player, a proxy) must not make the loader throw in the middle of a server tick.
 */
public final class ClientPayloads {

    private static volatile LoaderPlatform platform = () -> "none";

    private ClientPayloads() {
    }

    /** Set once by the mod's composition root. */
    public static void use(LoaderPlatform loader) {
        platform = loader;
    }

    /** Sends the payload if the player's client takes it; returns whether it was sent. */
    public static boolean send(ServerPlayer player, CustomPacketPayload payload) {
        if (!platform.canSend(player, payload.type())) {
            return false;
        }
        player.connection.send(new ClientboundCustomPayloadPacket(payload));
        return true;
    }
}
