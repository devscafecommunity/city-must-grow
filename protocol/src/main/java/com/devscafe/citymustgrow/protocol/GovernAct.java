package com.devscafe.citymustgrow.protocol;

import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: what a king does with his village (decision direito-de-reinar §7): open its
 * governance ({@link GovernPanel}), set the tax ({@code arg}: {@code none}, {@code low},
 * {@code medium}, {@code high}), decree ({@code arg}: {@code feast}, {@code rationing},
 * {@code martial_law}), collect his purse, raise or dismiss a guard, or open its garrison panel. The
 * server checks that the player governs the village they stand in (the {@code Governors} port) and
 * answers with the panel as it now is.
 */
public record GovernAct(Action action, String arg) implements CustomPacketPayload {

    public enum Action { OPEN, TAX, DECREE, COLLECT, RECRUIT, DISMISS, GARRISON }

    public static final Type<GovernAct> TYPE = new Type<>(ProtocolVersion.channel("govern_act"));

    public static final StreamCodec<FriendlyByteBuf, GovernAct> CODEC = StreamCodec.of(
            (buffer, act) -> {
                buffer.writeVarInt(act.action().ordinal());
                buffer.writeUtf(act.arg(), Wire.MAX_STRING);
            },
            buffer -> new GovernAct(PlayerSheetView.readEnum(buffer, Action.values()), Wire.readString(buffer)));

    public GovernAct {
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(arg, "arg");
    }

    /** Asks for the governance of the village the player stands in. */
    public static GovernAct open() {
        return new GovernAct(Action.OPEN, "");
    }

    public static GovernAct of(Action action) {
        return new GovernAct(action, "");
    }

    @Override
    public Type<GovernAct> type() {
        return TYPE;
    }
}
