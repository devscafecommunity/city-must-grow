package com.devscafe.citymustgrow.protocol;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: the player asks the villager whose requests screen they have open to make
 * something ({@link Kind#PLACE}) or to hand over something that is ready ({@link Kind#COLLECT}).
 * Only a wish: the server checks the screen is open and in reach, that the villager makes it at
 * its level, the grade, the rare enchantment, the materials, the fee, the queue and the caps, and
 * that the delivery is the player's own.
 *
 * @param item   what to make (PLACE)
 * @param grade  the quality grade (PLACE)
 * @param rare   the rare enchantment to add, empty for none (PLACE)
 * @param id     the delivery to collect (COLLECT)
 */
public record RequestAction(Kind kind, String item, int grade, String rare, long id) implements CustomPacketPayload {

    public enum Kind {
        PLACE,
        COLLECT
    }

    public static RequestAction place(String item, int grade, String rare) {
        return new RequestAction(Kind.PLACE, item, grade, rare, 0);
    }

    public static RequestAction collect(long id) {
        return new RequestAction(Kind.COLLECT, "", 0, "", id);
    }

    public static final Type<RequestAction> TYPE = new Type<>(ProtocolVersion.channel("request_action"));

    public static final StreamCodec<FriendlyByteBuf, RequestAction> CODEC = StreamCodec.of(
            (buffer, action) -> {
                buffer.writeVarInt(action.kind().ordinal());
                buffer.writeUtf(action.item(), Wire.MAX_STRING);
                buffer.writeVarInt(action.grade());
                buffer.writeUtf(action.rare(), Wire.MAX_STRING);
                buffer.writeVarLong(action.id());
            },
            buffer -> new RequestAction(kind(buffer.readVarInt()), Wire.readString(buffer), buffer.readVarInt(),
                    Wire.readString(buffer), buffer.readVarLong()));

    private static Kind kind(int ordinal) {
        var kinds = Kind.values();
        if (ordinal < 0 || ordinal >= kinds.length) {
            throw new IllegalArgumentException("unknown request action " + ordinal);
        }
        return kinds[ordinal];
    }

    @Override
    public Type<RequestAction> type() {
        return TYPE;
    }
}
