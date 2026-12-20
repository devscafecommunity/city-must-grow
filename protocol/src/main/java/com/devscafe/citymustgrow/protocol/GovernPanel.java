package com.devscafe.citymustgrow.protocol;

import java.util.List;
import java.util.Objects;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: a royal village as its king governs it (decision direito-de-reinar §7), sent
 * when the king asks for it (sneak + use of the identity tag in his village) and after each thing he
 * does there. Ids and numbers, not text.
 *
 * @param village     the village's name
 * @param king        the king's name
 * @param reignDays   days since the realm was founded
 * @param young       whether the realm is still in its first, spared days
 * @param contentment the people's contentment, 0 to 100
 * @param stage       how they take it ({@code content}, {@code calm}, {@code complaining}, {@code rioting}, {@code revolt})
 * @param factors     what moves it each day, by factor ({@code food}, {@code safety}, {@code taxes}, {@code wages}, {@code decree})
 * @param tax         the tax in force ({@code none}, {@code low}, {@code medium}, {@code high})
 * @param decree      the decree in force ({@code feast}, {@code rationing}, {@code martial_law}); empty for none
 * @param decreeDays  the days it still holds
 * @param purse       emeralds taxed and not yet collected
 * @param soldiers    its people in its defense; {@code cap} the most it may field
 * @param cap         the most guards it may field now
 * @param population  its people
 * @param foodDays    whole days its food lasts
 * @param emeralds    the emeralds in its stock
 * @param lately      what its reign brought lately, newest first
 */
public record GovernPanel(String village, String king, long reignDays, boolean young, int contentment, String stage,
                          List<Mood> factors, String tax, String decree, int decreeDays, long purse, int soldiers, int cap,
                          int population, long foodDays, long emeralds, List<Line> lately) implements CustomPacketPayload {

    /** What a factor does to contentment each day. */
    public record Mood(String factor, int value) {

        static final StreamCodec<FriendlyByteBuf, Mood> CODEC = StreamCodec.of(
                (buffer, mood) -> {
                    buffer.writeUtf(mood.factor(), Wire.MAX_STRING);
                    buffer.writeVarInt(mood.value());
                },
                buffer -> new Mood(Wire.readString(buffer), buffer.readVarInt()));

        public Mood {
            Objects.requireNonNull(factor, "factor");
        }
    }

    /** A chronicle entry of the reign: its day, key and amount. */
    public record Line(long day, String key, long amount) {

        static final StreamCodec<FriendlyByteBuf, Line> CODEC = StreamCodec.of(
                (buffer, line) -> {
                    buffer.writeVarLong(line.day());
                    buffer.writeUtf(line.key(), Wire.MAX_STRING);
                    buffer.writeVarLong(line.amount());
                },
                buffer -> new Line(buffer.readVarLong(), Wire.readString(buffer), buffer.readVarLong()));

        public Line {
            Objects.requireNonNull(key, "key");
        }
    }

    public static final Type<GovernPanel> TYPE = new Type<>(ProtocolVersion.channel("govern_panel"));

    public static final StreamCodec<FriendlyByteBuf, GovernPanel> CODEC = StreamCodec.of(
            (buffer, panel) -> {
                buffer.writeUtf(panel.village(), Wire.MAX_STRING);
                buffer.writeUtf(panel.king(), Wire.MAX_STRING);
                buffer.writeVarLong(panel.reignDays());
                buffer.writeBoolean(panel.young());
                buffer.writeVarInt(panel.contentment());
                buffer.writeUtf(panel.stage(), Wire.MAX_STRING);
                Wire.writeList(buffer, panel.factors(), Mood.CODEC);
                buffer.writeUtf(panel.tax(), Wire.MAX_STRING);
                buffer.writeUtf(panel.decree(), Wire.MAX_STRING);
                buffer.writeVarInt(panel.decreeDays());
                buffer.writeVarLong(panel.purse());
                buffer.writeVarInt(panel.soldiers());
                buffer.writeVarInt(panel.cap());
                buffer.writeVarInt(panel.population());
                buffer.writeVarLong(panel.foodDays());
                buffer.writeVarLong(panel.emeralds());
                Wire.writeList(buffer, panel.lately(), Line.CODEC);
            },
            buffer -> new GovernPanel(Wire.readString(buffer), Wire.readString(buffer), buffer.readVarLong(), buffer.readBoolean(),
                    buffer.readVarInt(), Wire.readString(buffer), Wire.readList(buffer, Mood.CODEC), Wire.readString(buffer),
                    Wire.readString(buffer), buffer.readVarInt(), buffer.readVarLong(), buffer.readVarInt(), buffer.readVarInt(),
                    buffer.readVarInt(), buffer.readVarLong(), buffer.readVarLong(), Wire.readList(buffer, Line.CODEC)));

    public GovernPanel {
        Objects.requireNonNull(village, "village");
        Objects.requireNonNull(king, "king");
        Objects.requireNonNull(stage, "stage");
        Objects.requireNonNull(tax, "tax");
        Objects.requireNonNull(decree, "decree");
        factors = List.copyOf(factors);
        lately = List.copyOf(lately);
    }

    /** The day's change: the sum of the factors. */
    public int trend() {
        return factors.stream().mapToInt(Mood::value).sum();
    }

    @Override
    public Type<GovernPanel> type() {
        return TYPE;
    }
}
