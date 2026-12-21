package com.devscafe.citymustgrow.protocol;

import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: what the player does at a tavern (decision tavernas-e-mercenarios §8, «taberna
 * viva»): hire this week's band {@code band} from the man it sent, ask the companion {@code companion}
 * to join, ask the visitor {@code companion} (the field names them too) for a song or for their wares,
 * at the tavern of the village {@code tavern}. The server checks it all again (the player is in the
 * tavern, the one asked is there today, the companion is free, the purse) and answers with the talk
 * as it now is.
 */
public record TavernAct(Action action, String tavern, int band, String companion) implements CustomPacketPayload {

    public enum Action { HIRE, RECRUIT, LISTEN, TRADE }

    public static final Type<TavernAct> TYPE = new Type<>(ProtocolVersion.channel("tavern_act"));

    public static final StreamCodec<FriendlyByteBuf, TavernAct> CODEC = StreamCodec.of(
            (buffer, act) -> {
                buffer.writeVarInt(act.action().ordinal());
                buffer.writeUtf(act.tavern(), Wire.MAX_STRING);
                buffer.writeVarInt(act.band());
                buffer.writeUtf(act.companion(), Wire.MAX_STRING);
            },
            buffer -> new TavernAct(PlayerSheetView.readEnum(buffer, Action.values()), Wire.readString(buffer), buffer.readVarInt(),
                    Wire.readString(buffer)));

    public TavernAct {
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(tavern, "tavern");
        Objects.requireNonNull(companion, "companion");
    }

    /** Hires band {@code band} of the tavern of village {@code tavern}. */
    public static TavernAct hire(String tavern, int band) {
        return new TavernAct(Action.HIRE, tavern, band, "");
    }

    /** Asks the companion {@code companion} at the tavern of village {@code tavern} to join. */
    public static TavernAct recruit(String tavern, String companion) {
        return new TavernAct(Action.RECRUIT, tavern, -1, companion);
    }

    /** Asks the bard {@code visitor} at the tavern of village {@code tavern} for a song. */
    public static TavernAct listen(String tavern, String visitor) {
        return new TavernAct(Action.LISTEN, tavern, -1, visitor);
    }

    /** Asks the visitor {@code visitor} at the tavern of village {@code tavern} for their wares. */
    public static TavernAct trade(String tavern, String visitor) {
        return new TavernAct(Action.TRADE, tavern, -1, visitor);
    }

    @Override
    public Type<TavernAct> type() {
        return TYPE;
    }
}
