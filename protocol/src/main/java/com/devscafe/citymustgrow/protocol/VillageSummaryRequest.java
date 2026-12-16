package com.devscafe.citymustgrow.protocol;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: the player asks for a summary of the village they stand in (its book is read
 * at its board, {@code VillageBook}).
 */
public record VillageSummaryRequest() implements CustomPacketPayload {

    public static final VillageSummaryRequest INSTANCE = new VillageSummaryRequest();
    public static final Type<VillageSummaryRequest> TYPE = new Type<>(ProtocolVersion.channel("village_summary_request"));
    public static final StreamCodec<ByteBuf, VillageSummaryRequest> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<VillageSummaryRequest> type() {
        return TYPE;
    }
}
