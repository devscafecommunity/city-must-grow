package com.devscafe.citymustgrow.protocol;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: from the book opened at a village board, the player asks for the village's
 * census ({@link CensusPanel}). The server answers only for the board the player used, still
 * standing and within reach.
 */
public record CensusRequest() implements CustomPacketPayload {

    public static final CensusRequest INSTANCE = new CensusRequest();
    public static final Type<CensusRequest> TYPE = new Type<>(ProtocolVersion.channel("census_request"));
    public static final StreamCodec<ByteBuf, CensusRequest> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<CensusRequest> type() {
        return TYPE;
    }
}
