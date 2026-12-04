package com.devscafe.citymustgrow.protocol;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: the player opens the book of the village they stand in. */
public record VillageBookRequest() implements CustomPacketPayload {

    public static final VillageBookRequest INSTANCE = new VillageBookRequest();
    public static final Type<VillageBookRequest> TYPE = new Type<>(ProtocolVersion.channel("village_book_request"));
    public static final StreamCodec<ByteBuf, VillageBookRequest> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<VillageBookRequest> type() {
        return TYPE;
    }
}
