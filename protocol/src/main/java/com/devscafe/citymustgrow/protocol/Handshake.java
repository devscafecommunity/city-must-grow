package com.devscafe.citymustgrow.protocol;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * First payload of every connection, sent server to client during the configuration phase.
 *
 * <p>Its channel carries the protocol version, so being able to receive it is the server's proof
 * that the client has this mod at this version; receiving it is the client's proof that the
 * server does. Clients without it are refused before they reach the world.
 */
public record Handshake(int protocolVersion) implements CustomPacketPayload {

    public static final Type<Handshake> TYPE = new Type<>(ProtocolVersion.channel("handshake"));

    public static final StreamCodec<FriendlyByteBuf, Handshake> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, Handshake::protocolVersion, Handshake::new);

    /** What this build's server sends. */
    public static Handshake current() {
        return new Handshake(ProtocolVersion.CURRENT);
    }

    @Override
    public Type<Handshake> type() {
        return TYPE;
    }
}
