package com.devscafe.citymustgrow.protocol;

import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: the answer of the person on the player's card ({@link VillagerCard}) to what
 * they asked ({@link VillagerAsk}), and how they stand with the player now.
 *
 * @param entity   the person's entity id, as the card has it
 * @param line     what they say
 * @param relation their relation with the player now, −100 to 100
 * @param band     its band ({@code friendly})
 */
public record VillagerSays(int entity, Spoken line, int relation, String band) implements CustomPacketPayload {

    public static final Type<VillagerSays> TYPE = new Type<>(ProtocolVersion.channel("villager_says"));

    public static final StreamCodec<FriendlyByteBuf, VillagerSays> CODEC = StreamCodec.of(
            (buffer, says) -> {
                buffer.writeVarInt(says.entity());
                Spoken.CODEC.encode(buffer, says.line());
                buffer.writeVarInt(says.relation());
                buffer.writeUtf(says.band(), Wire.MAX_STRING);
            },
            buffer -> new VillagerSays(buffer.readVarInt(), Spoken.CODEC.decode(buffer), buffer.readVarInt(), Wire.readString(buffer)));

    public VillagerSays {
        Objects.requireNonNull(line, "line");
        Objects.requireNonNull(band, "band");
    }

    @Override
    public Type<VillagerSays> type() {
        return TYPE;
    }
}
