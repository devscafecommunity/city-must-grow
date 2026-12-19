package com.devscafe.citymustgrow.protocol;

import java.util.List;
import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: a list of missions to show (decision missoes §6), the village board's (what a
 * village offers, taken from it) or the player's journal (what they took, and how it went).
 *
 * @param title the village's name, for the board; empty for the journal
 */
public record QuestList(Kind kind, String title, List<QuestView> quests) implements CustomPacketPayload {

    public enum Kind { BOARD, JOURNAL }

    public static final Type<QuestList> TYPE = new Type<>(ProtocolVersion.channel("quest_list"));

    public static final StreamCodec<FriendlyByteBuf, QuestList> CODEC = StreamCodec.of(
            (buffer, list) -> {
                buffer.writeVarInt(list.kind().ordinal());
                buffer.writeUtf(list.title(), Wire.MAX_STRING);
                Wire.writeList(buffer, list.quests(), QuestView.CODEC);
            },
            buffer -> {
                int kind = buffer.readVarInt();
                if (kind < 0 || kind >= Kind.values().length) {
                    throw new IllegalArgumentException("no such list: " + kind);
                }
                return new QuestList(Kind.values()[kind], Wire.readString(buffer), Wire.readList(buffer, QuestView.CODEC));
            });

    public QuestList {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(title, "title");
        quests = List.copyOf(quests);
    }

    @Override
    public Type<QuestList> type() {
        return TYPE;
    }
}
