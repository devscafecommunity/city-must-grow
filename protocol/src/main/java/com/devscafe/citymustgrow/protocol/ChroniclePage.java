package com.devscafe.citymustgrow.protocol;

import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

/**
 * A page of the village's chronicle told in prose (decision {@code lore-e-cronicas.md}): one day,
 * or a run of quiet days ({@code from} to {@code to}, the village's own day numbers, the first
 * being 0), in a {@code tone} ({@code thriving}, {@code steady}, {@code struggling},
 * {@code abandoned}). Its phrases are translation keys and facts; the client words them in the
 * player's language.
 */
public record ChroniclePage(long from, long to, String tone, List<Phrase> phrases) {

    /** Pages sent at most, the latest. */
    public static final int MAX_PAGES = 40;

    public ChroniclePage {
        phrases = List.copyOf(phrases);
    }

    /**
     * A fact in a phrase. {@code kind} says how the client words it: {@link Kind#NUMBER} and
     * {@link Kind#LEVEL} read {@code numbers[0]}; {@link Kind#NAMES} lists {@code words} and
     * {@code numbers[0]} more; {@link Kind#FOES} lists each foe id of {@code words} with how many came
     * ({@code numbers}); {@link Kind#CAUSE} is how someone died, an entity id or a word.
     */
    public record Arg(Kind kind, List<String> words, List<Long> numbers) {

        public enum Kind { NUMBER, NAMES, FOES, LEVEL, CAUSE }

        static final StreamCodec<FriendlyByteBuf, Arg> CODEC = StreamCodec.of(
                (buffer, arg) -> {
                    buffer.writeEnum(arg.kind());
                    Wire.writeList(buffer, arg.words(), WORD);
                    Wire.writeList(buffer, arg.numbers(), NUMBER);
                },
                buffer -> new Arg(buffer.readEnum(Kind.class), Wire.readList(buffer, WORD), Wire.readList(buffer, NUMBER)));

        public Arg {
            words = List.copyOf(words);
            numbers = List.copyOf(numbers);
        }

        /** The {@code index}th number, 0 if there is none. */
        public long number(int index) {
            return index < numbers.size() ? numbers.get(index) : 0;
        }
    }

    /** A sentence: the key of its words and its facts. */
    public record Phrase(String key, List<Arg> args) {

        static final StreamCodec<FriendlyByteBuf, Phrase> CODEC = StreamCodec.of(
                (buffer, phrase) -> {
                    buffer.writeUtf(phrase.key(), Wire.MAX_STRING);
                    Wire.writeList(buffer, phrase.args(), Arg.CODEC);
                },
                buffer -> new Phrase(Wire.readString(buffer), Wire.readList(buffer, Arg.CODEC)));

        public Phrase {
            args = List.copyOf(args);
        }
    }

    private static final StreamCodec<FriendlyByteBuf, String> WORD = StreamCodec.of(
            (buffer, word) -> buffer.writeUtf(word, Wire.MAX_STRING), Wire::readString);
    private static final StreamCodec<FriendlyByteBuf, Long> NUMBER = StreamCodec.of(
            (buffer, number) -> buffer.writeVarLong(number), FriendlyByteBuf::readVarLong);

    static final StreamCodec<FriendlyByteBuf, ChroniclePage> CODEC = StreamCodec.of(
            (buffer, page) -> {
                buffer.writeVarLong(page.from());
                buffer.writeVarLong(page.to());
                buffer.writeUtf(page.tone(), Wire.MAX_STRING);
                Wire.writeList(buffer, page.phrases(), Phrase.CODEC);
            },
            buffer -> new ChroniclePage(buffer.readVarLong(), buffer.readVarLong(), Wire.readString(buffer),
                    Wire.readList(buffer, Phrase.CODEC)));

    /** Whether quiet days were folded into it. */
    public boolean folded() {
        return to > from;
    }
}
