package com.devscafe.citymustgrow.protocol;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: the player closed the market screen. */
public record MarketClose() implements CustomPacketPayload {

    public static final MarketClose INSTANCE = new MarketClose();
    public static final Type<MarketClose> TYPE = new Type<>(ProtocolVersion.channel("market_close"));
    public static final StreamCodec<ByteBuf, MarketClose> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<MarketClose> type() {
        return TYPE;
    }
}
