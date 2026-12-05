package com.devscafe.citymustgrow.protocol;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: the player closed the requests screen. */
public record RequestClose() implements CustomPacketPayload {

    public static final RequestClose INSTANCE = new RequestClose();
    public static final Type<RequestClose> TYPE = new Type<>(ProtocolVersion.channel("request_close"));
    public static final StreamCodec<ByteBuf, RequestClose> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<RequestClose> type() {
        return TYPE;
    }
}
