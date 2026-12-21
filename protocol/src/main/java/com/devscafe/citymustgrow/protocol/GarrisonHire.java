package com.devscafe.citymustgrow.protocol;

import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: at a strategist's table ({@link GarrisonPanel}), the player pays emeralds out
 * of their own purse to hire a guard of {@code archetype} outright, when the village lacks one but
 * has none to spare on its own (decision muralhas-e-guardas). The server checks the table still
 * stands in a village with room and the player's purse, then sends the panel again.
 *
 * @param archetype the troop to hire (a persona id, one of {@link GarrisonPanel.Recruit#archetype})
 */
public record GarrisonHire(String archetype) implements CustomPacketPayload {

    public static final Type<GarrisonHire> TYPE = new Type<>(ProtocolVersion.channel("garrison_hire"));

    public static final StreamCodec<FriendlyByteBuf, GarrisonHire> CODEC = StreamCodec.of(
            (buffer, hire) -> buffer.writeUtf(hire.archetype(), Wire.MAX_STRING),
            buffer -> new GarrisonHire(Wire.readString(buffer)));

    public GarrisonHire {
        Objects.requireNonNull(archetype, "archetype");
    }

    @Override
    public Type<GarrisonHire> type() {
        return TYPE;
    }
}
