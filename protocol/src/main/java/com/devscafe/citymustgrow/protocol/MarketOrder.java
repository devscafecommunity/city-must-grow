package com.devscafe.citymustgrow.protocol;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: the player asks to sell or buy a good at the market they have open. Only a
 * wish: the server checks the market is open and in reach, and trades what it can.
 *
 * @param stacks how many stacks; 0 to sell everything held (buying 0 stacks buys nothing)
 */
public record MarketOrder(String item, boolean selling, int stacks) implements CustomPacketPayload {

    /** The most stacks one order may ask to buy. */
    public static final int MAX_STACKS = 10;

    public static final Type<MarketOrder> TYPE = new Type<>(ProtocolVersion.channel("market_order"));

    public static final StreamCodec<FriendlyByteBuf, MarketOrder> CODEC = StreamCodec.of(
            (buffer, order) -> {
                buffer.writeUtf(order.item(), Wire.MAX_STRING);
                buffer.writeBoolean(order.selling());
                buffer.writeVarInt(order.stacks());
            },
            buffer -> new MarketOrder(Wire.readString(buffer), buffer.readBoolean(), buffer.readVarInt()));

    @Override
    public Type<MarketOrder> type() {
        return TYPE;
    }
}
