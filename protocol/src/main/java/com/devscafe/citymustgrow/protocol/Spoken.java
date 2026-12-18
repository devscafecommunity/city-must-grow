package com.devscafe.citymustgrow.protocol;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Function;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * Something one of a village's people says (decision conversas-e-relacoes): a translation key and
 * what goes into it, worded on the client in the player's language. The same words serve the
 * card's conversation ({@link VillagerSays}) and the greetings and talk the server shows in the
 * action bar.
 *
 * @param key      what is said ({@code citymustgrow.talk.news.0})
 * @param fallback said where the language has no words for {@code key}; empty for none
 * @param args     what goes into it, in order
 */
public record Spoken(String key, String fallback, List<Part> args) {

    /** What a part is, for the client to word it. */
    public enum Kind { TEXT, NUMBER, CHRONICLE, JOB, ITEM, BUILDING }

    /** One argument: plain text, a number, or an id worded as its {@link Kind}. */
    public record Part(Kind kind, String value, long amount) {

        static final StreamCodec<FriendlyByteBuf, Part> CODEC = StreamCodec.of(
                (buffer, part) -> {
                    buffer.writeVarInt(part.kind().ordinal());
                    buffer.writeUtf(part.value(), Wire.MAX_STRING);
                    buffer.writeVarLong(part.amount());
                },
                buffer -> {
                    int kind = buffer.readVarInt();
                    if (kind < 0 || kind >= Kind.values().length) {
                        throw new IllegalArgumentException("no such part: " + kind);
                    }
                    return new Part(Kind.values()[kind], Wire.readString(buffer), buffer.readVarLong());
                });

        public Part {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(value, "value");
        }
    }

    /** A line says at most this many things. */
    static final int MAX_ARGS = 8;

    public static final StreamCodec<FriendlyByteBuf, Spoken> CODEC = StreamCodec.of(
            (buffer, spoken) -> {
                buffer.writeUtf(spoken.key(), Wire.MAX_STRING);
                buffer.writeUtf(spoken.fallback(), Wire.MAX_STRING);
                Wire.writeList(buffer, spoken.args(), Part.CODEC);
            },
            buffer -> new Spoken(Wire.readString(buffer), Wire.readString(buffer), Wire.readList(buffer, Part.CODEC)));

    public Spoken {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(fallback, "fallback");
        args = List.copyOf(args);
        if (args.size() > MAX_ARGS) {
            throw new IllegalArgumentException("too much to say: " + args.size());
        }
    }

    /**
     * The words, in the language of whoever reads them: {@code job} words a profession or office id
     * (the client knows the mod's jobs by name).
     */
    public Component component(Function<String, Component> job, boolean hasKey) {
        var words = args.stream().map(part -> (Object) word(part, job)).toArray();
        String said = !hasKey && !fallback.isEmpty() ? fallback : key;
        return Component.translatable(said, words);
    }

    /** As {@link #component(Function, boolean)} with the key known to the language. */
    public Component component(Function<String, Component> job) {
        return component(job, true);
    }

    private static Component word(Part part, Function<String, Component> job) {
        return switch (part.kind()) {
            case TEXT -> Component.literal(part.value());
            case NUMBER -> Component.literal(Long.toString(part.amount()));
            case CHRONICLE -> Component.translatableWithFallback("citymustgrow.chronicle." + part.value(),
                    pretty(path(part.value())) + " (%s)", part.amount());
            case JOB -> job.apply(part.value());
            case ITEM -> {
                var id = Identifier.tryParse(part.value());
                yield id == null ? Component.literal(part.value()) : BuiltInRegistries.ITEM.getOptional(id)
                        .map(item -> item.getName(new ItemStack(item))).orElseGet(() -> Component.literal(pretty(path(part.value()))));
            }
            case BUILDING -> Component.translatableWithFallback("citymustgrow.building." + path(part.value()),
                    pretty(path(part.value())));
        };
    }

    /**
     * A vanilla profession by its own name, the mod's jobs (its own trades, its offices) by their
     * {@code citymustgrow.job.<name>} words with the path as the fallback: for the server, which does
     * not know which job names the client has.
     */
    public static Component plainJob(String id) {
        var parsed = Identifier.tryParse(id);
        if (parsed == null) {
            return Component.literal(pretty(path(id)));
        }
        return parsed.getNamespace().equals("minecraft")
                ? Component.translatableWithFallback("entity.minecraft.villager." + parsed.getPath(), pretty(parsed.getPath()))
                : Component.translatableWithFallback("citymustgrow.job." + parsed.getPath(), pretty(parsed.getPath()));
    }

    private static String path(String id) {
        int colon = id.indexOf(':');
        return colon < 0 ? id : id.substring(colon + 1);
    }

    private static String pretty(String path) {
        var words = path.replace('_', ' ').trim();
        return words.isEmpty() ? words : words.substring(0, 1).toUpperCase(Locale.ROOT) + words.substring(1);
    }
}
