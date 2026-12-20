package com.devscafe.citymustgrow.protocol;

import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: what the player does with a mission (decision missoes §6). From a villager's
 * card ({@code entity}, the person on it): take what they offer, ask them about a mission, settle one
 * with them. From the board ({@code entity} {@link #BOARD_ENTITY}): take what the village offers.
 * Anywhere: give one up, open the journal or the board's list. The server checks it all.
 *
 * @param quest the mission's id ({@link Action#ASK}, {@link Action#CHOOSE}, {@link Action#ABANDON})
 * @param key   the offer's origin ({@link Action#ACCEPT}) or the choice ({@link Action#CHOOSE})
 */
public record QuestAct(Action action, int entity, long quest, String key) implements CustomPacketPayload {

    /** The entity of an act at the village board the player has open. */
    public static final int BOARD_ENTITY = -1;

    public enum Action { ACCEPT, ASK, CHOOSE, ABANDON, JOURNAL, BOARD }

    public static final Type<QuestAct> TYPE = new Type<>(ProtocolVersion.channel("quest_act"));

    public static final StreamCodec<FriendlyByteBuf, QuestAct> CODEC = StreamCodec.of(
            (buffer, act) -> {
                buffer.writeVarInt(act.action().ordinal());
                buffer.writeVarInt(act.entity());
                buffer.writeVarLong(act.quest());
                buffer.writeUtf(act.key(), Wire.MAX_STRING);
            },
            buffer -> {
                int action = buffer.readVarInt();
                if (action < 0 || action >= Action.values().length) {
                    throw new IllegalArgumentException("no such act: " + action);
                }
                return new QuestAct(Action.values()[action], buffer.readVarInt(), buffer.readVarLong(), Wire.readString(buffer));
            });

    public QuestAct {
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(key, "key");
    }

    /** Opens the player's journal. */
    public static QuestAct journal() {
        return new QuestAct(Action.JOURNAL, BOARD_ENTITY, 0, "");
    }

    /** Opens the list of what the village of the board the player used offers. */
    public static QuestAct board() {
        return new QuestAct(Action.BOARD, BOARD_ENTITY, 0, "");
    }

    @Override
    public Type<QuestAct> type() {
        return TYPE;
    }
}
