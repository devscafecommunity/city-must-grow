package com.devscafe.citymustgrow.protocol;

import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: what the player does with the caravan master (decision mestre-da-caravana):
 * open the party; tell member {@code target} to follow, hold their ground or be stashed (following
 * again calls a stashed one back beside the player); dismiss them; open a companion's gear; spend a
 * companion's point on skill {@code arg}; promote a mercenary to troop {@code arg}; release, ask to
 * join or ransom prisoner {@code target}; donate member {@code target} to the garrison of the village
 * whose land the player stands on, free (decision guarnicao-doacao-de-tropas). The server checks it
 * all again and answers with the party as it now is ({@link PartyView}) and a line on the action bar.
 */
public record PartyAct(Action action, String target, String arg) implements CustomPacketPayload {

    public enum Action { OPEN, FOLLOW, WAIT, STASH, DISMISS, GEAR, SPEND, PROMOTE, RELEASE, RECRUIT, RANSOM, DONATE }

    public static final Type<PartyAct> TYPE = new Type<>(ProtocolVersion.channel("party_act"));

    public static final StreamCodec<FriendlyByteBuf, PartyAct> CODEC = StreamCodec.of(
            (buffer, act) -> {
                buffer.writeVarInt(act.action().ordinal());
                buffer.writeUtf(act.target(), Wire.MAX_STRING);
                buffer.writeUtf(act.arg(), Wire.MAX_STRING);
            },
            buffer -> new PartyAct(PlayerSheetView.readEnum(buffer, Action.values()), Wire.readString(buffer), Wire.readString(buffer)));

    public PartyAct {
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(arg, "arg");
    }

    /** Opens the party (the caravan master was used). */
    public static PartyAct open() {
        return new PartyAct(Action.OPEN, "", "");
    }

    /** {@code action} on the member or prisoner {@code target}. */
    public static PartyAct on(Action action, String target) {
        return new PartyAct(action, target, "");
    }

    /** {@code action} on {@code target} with {@code arg} (a skill, a troop). */
    public static PartyAct on(Action action, String target, String arg) {
        return new PartyAct(action, target, arg);
    }

    @Override
    public Type<PartyAct> type() {
        return TYPE;
    }
}
