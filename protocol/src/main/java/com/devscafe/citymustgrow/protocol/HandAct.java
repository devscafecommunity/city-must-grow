package com.devscafe.citymustgrow.protocol;

import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: an order given with the Cartographer's Hand (decision mao-do-cartografo). The
 * server rules every one against who governs the village and what its plan allows; the client only
 * asks. {@code id}: a building or a need; ({@code x1}, {@code z1}) and ({@code x2}, {@code z2}): the
 * columns pointed at; {@code value}: a zone's kind, how far a need moves, a road's index, or 1 when
 * a pin has a spot.
 */
public record HandAct(Action action, String id, int x1, int z1, int x2, int z2, int value) implements CustomPacketPayload {

    public enum Action {
        /** Sends the plan again (the screen opened, or wants a fresh look). */
        REFRESH,
        MARK_ZONE,
        CLEAR_ZONE,
        PIN,
        UNPIN,
        PRIORITISE,
        RESET_PRIORITIES,
        DEMOLISH,
        UPGRADE,
        DRAW_ROAD,
        CANCEL_ROAD
    }

    public static final Type<HandAct> TYPE = new Type<>(ProtocolVersion.channel("hand_act"));

    public static final StreamCodec<FriendlyByteBuf, HandAct> CODEC = StreamCodec.of(
            (buffer, act) -> {
                buffer.writeVarInt(act.action().ordinal());
                buffer.writeUtf(act.id(), Wire.MAX_STRING);
                buffer.writeInt(act.x1());
                buffer.writeInt(act.z1());
                buffer.writeInt(act.x2());
                buffer.writeInt(act.z2());
                buffer.writeVarInt(act.value());
            },
            buffer -> new HandAct(PlayerSheetView.readEnum(buffer, Action.values()), Wire.readString(buffer), buffer.readInt(),
                    buffer.readInt(), buffer.readInt(), buffer.readInt(), buffer.readVarInt()));

    public HandAct {
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(id, "id");
    }

    public static HandAct refresh() {
        return new HandAct(Action.REFRESH, "", 0, 0, 0, 0, 0);
    }

    public static HandAct markZone(HandView.ZoneKind kind, int x1, int z1, int x2, int z2) {
        return new HandAct(Action.MARK_ZONE, "", x1, z1, x2, z2, kind.ordinal());
    }

    public static HandAct clearZone(int x, int z) {
        return new HandAct(Action.CLEAR_ZONE, "", x, z, x, z, 0);
    }

    /** Pins {@code building}; at ({@code x}, {@code z}) if {@code spot}. */
    public static HandAct pin(String building, boolean spot, int x, int z) {
        return new HandAct(Action.PIN, building, x, z, x, z, spot ? 1 : 0);
    }

    public static HandAct unpin() {
        return new HandAct(Action.UNPIN, "", 0, 0, 0, 0, 0);
    }

    /** Moves {@code need} {@code by} places (below zero: up). */
    public static HandAct prioritise(String need, int by) {
        return new HandAct(Action.PRIORITISE, need, 0, 0, 0, 0, by);
    }

    public static HandAct resetPriorities() {
        return new HandAct(Action.RESET_PRIORITIES, "", 0, 0, 0, 0, 0);
    }

    /** Orders down (or takes the order back for) the building on the lot whose corner is ({@code x}, {@code z}). */
    public static HandAct demolish(int x, int z) {
        return new HandAct(Action.DEMOLISH, "", x, z, x, z, 0);
    }

    public static HandAct upgrade(int x, int z) {
        return new HandAct(Action.UPGRADE, "", x, z, x, z, 0);
    }

    public static HandAct road(int x1, int z1, int x2, int z2) {
        return new HandAct(Action.DRAW_ROAD, "", x1, z1, x2, z2, 0);
    }

    public static HandAct cancelRoad(int index) {
        return new HandAct(Action.CANCEL_ROAD, "", 0, 0, 0, 0, index);
    }

    @Override
    public Type<HandAct> type() {
        return TYPE;
    }
}
