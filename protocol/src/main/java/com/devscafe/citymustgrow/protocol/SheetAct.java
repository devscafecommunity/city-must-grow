package com.devscafe.citymustgrow.protocol;

import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: what the player does with their character sheet (decision ficha-do-jogador
 * §6): open it (the identity tag was used), or take a perk ({@code perk}, its id). The server checks
 * the perk against the rules and answers with the sheet as it now is.
 */
public record SheetAct(Action action, String perk) implements CustomPacketPayload {

    public enum Action { OPEN, TAKE }

    public static final Type<SheetAct> TYPE = new Type<>(ProtocolVersion.channel("sheet_act"));

    public static final StreamCodec<FriendlyByteBuf, SheetAct> CODEC = StreamCodec.of(
            (buffer, act) -> {
                buffer.writeVarInt(act.action().ordinal());
                buffer.writeUtf(act.perk(), Wire.MAX_STRING);
            },
            buffer -> new SheetAct(PlayerSheetView.readEnum(buffer, Action.values()), Wire.readString(buffer)));

    public SheetAct {
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(perk, "perk");
    }

    /** Opens the sheet. */
    public static SheetAct open() {
        return new SheetAct(Action.OPEN, "");
    }

    /** Asks for the perk {@code id}. */
    public static SheetAct take(String id) {
        return new SheetAct(Action.TAKE, id);
    }

    @Override
    public Type<SheetAct> type() {
        return TYPE;
    }
}
