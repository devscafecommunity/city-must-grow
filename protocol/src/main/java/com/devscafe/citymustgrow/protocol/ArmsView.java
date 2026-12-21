package com.devscafe.citymustgrow.protocol;

import java.util.List;
import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: the player's weapon proficiencies as the identity tag's «Armas» tab shows them
 * (decision armas-e-maos §7), sent just before the sheet: each proficiency's level and progress, what
 * it gives now and at the next level, and what the hands hold now. Keys and ids only; the client words them.
 *
 * @param enabled whether the system runs (off: shown, nothing is learned and nothing acts)
 */
public record ArmsView(boolean enabled, List<Line> lines, Hands hands) implements CustomPacketPayload {

    /** How a bonus reads. */
    public enum Unit { PERCENT, POINTS }

    /** {@code value} of an effect, read in {@code unit}. */
    public record Bonus(String effect, Unit unit, int value) {

        static final StreamCodec<FriendlyByteBuf, Bonus> CODEC = StreamCodec.of(
                (buffer, bonus) -> {
                    buffer.writeUtf(bonus.effect(), Wire.MAX_STRING);
                    buffer.writeVarInt(bonus.unit().ordinal());
                    buffer.writeVarInt(bonus.value());
                },
                buffer -> new Bonus(Wire.readString(buffer), PlayerSheetView.readEnum(buffer, Unit.values()), buffer.readVarInt()));

        public Bonus {
            Objects.requireNonNull(effect, "effect");
            Objects.requireNonNull(unit, "unit");
        }
    }

    /** A proficiency: its level, experience into the level under way and what that level asks (0 at the top), and its bonuses now and next. */
    public record Line(String proficiency, int level, long xp, long into, long span, List<Bonus> now, List<Bonus> next) {

        static final StreamCodec<FriendlyByteBuf, Line> CODEC = StreamCodec.of(
                (buffer, line) -> {
                    buffer.writeUtf(line.proficiency(), Wire.MAX_STRING);
                    buffer.writeVarInt(line.level());
                    buffer.writeVarLong(line.xp());
                    buffer.writeVarLong(line.into());
                    buffer.writeVarLong(line.span());
                    Wire.writeList(buffer, line.now(), Bonus.CODEC);
                    Wire.writeList(buffer, line.next(), Bonus.CODEC);
                },
                buffer -> new Line(Wire.readString(buffer), buffer.readVarInt(), buffer.readVarLong(), buffer.readVarLong(),
                        buffer.readVarLong(), Wire.readList(buffer, Bonus.CODEC), Wire.readList(buffer, Bonus.CODEC)));

        public Line {
            Objects.requireNonNull(proficiency, "proficiency");
            now = List.copyOf(now);
            next = List.copyOf(next);
        }

        /** The share of the level done, for a gauge: full at the top. */
        public double fraction() {
            return span == 0 ? 1.0 : Math.clamp((double) into / span, 0.0, 1.0);
        }
    }

    /**
     * What the hands hold: each item's id ({@code ""} for an empty hand) and the proficiency it drills
     * ({@code ""} for none), and the stance they make.
     */
    public record Hands(String mainItem, String mainProficiency, String offItem, String offProficiency, boolean offHandStrike,
                        boolean encumbered, boolean shieldBlocks) {

        public static final Hands EMPTY = new Hands("", "", "", "", false, false, false);

        static final StreamCodec<FriendlyByteBuf, Hands> CODEC = StreamCodec.of(
                (buffer, hands) -> {
                    buffer.writeUtf(hands.mainItem(), Wire.MAX_STRING);
                    buffer.writeUtf(hands.mainProficiency(), Wire.MAX_STRING);
                    buffer.writeUtf(hands.offItem(), Wire.MAX_STRING);
                    buffer.writeUtf(hands.offProficiency(), Wire.MAX_STRING);
                    buffer.writeBoolean(hands.offHandStrike());
                    buffer.writeBoolean(hands.encumbered());
                    buffer.writeBoolean(hands.shieldBlocks());
                },
                buffer -> new Hands(Wire.readString(buffer), Wire.readString(buffer), Wire.readString(buffer), Wire.readString(buffer),
                        buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean()));

        public Hands {
            Objects.requireNonNull(mainItem, "mainItem");
            Objects.requireNonNull(mainProficiency, "mainProficiency");
            Objects.requireNonNull(offItem, "offItem");
            Objects.requireNonNull(offProficiency, "offProficiency");
        }
    }

    public static final Type<ArmsView> TYPE = new Type<>(ProtocolVersion.channel("arms"));

    public static final StreamCodec<FriendlyByteBuf, ArmsView> CODEC = StreamCodec.of(
            (buffer, view) -> {
                buffer.writeBoolean(view.enabled());
                Wire.writeList(buffer, view.lines(), Line.CODEC);
                Hands.CODEC.encode(buffer, view.hands());
            },
            buffer -> new ArmsView(buffer.readBoolean(), Wire.readList(buffer, Line.CODEC), Hands.CODEC.decode(buffer)));

    public ArmsView {
        lines = List.copyOf(lines);
        Objects.requireNonNull(hands, "hands");
    }

    @Override
    public Type<ArmsView> type() {
        return TYPE;
    }
}
