package com.devscafe.citymustgrow.protocol;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: from the village book opened at a village board ({@link VillageBook#market}),
 * the player asks for the market there. The server checks the board the player last used.
 */
public record BoardMarketRequest() implements CustomPacketPayload {

    public static final BoardMarketRequest INSTANCE = new BoardMarketRequest();
    public static final Type<BoardMarketRequest> TYPE = new Type<>(ProtocolVersion.channel("board_market_request"));
    public static final StreamCodec<ByteBuf, BoardMarketRequest> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<BoardMarketRequest> type() {
        return TYPE;
    }
}
