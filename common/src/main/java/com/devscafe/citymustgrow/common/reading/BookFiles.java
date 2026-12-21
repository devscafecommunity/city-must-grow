package com.devscafe.citymustgrow.common.reading;

import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.core.reading.Book;
import com.devscafe.citymustgrow.core.reading.Rarity;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Consumer;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;

/**
 * The world's skill books from data packs (decision livros §2):
 * {@code data/<ns>/citymustgrow/book/<id>.json}, the file's name their id:
 * <pre>{@code
 * {"skill": "leadership", "xp": 500, "perk_chance": 25, "days": 1.5, "rarity": "uncommon", "price": 12}
 * }</pre>
 * Their words are lang lines ({@code citymustgrow.skillbook.<id>.title|author|quote}); a data pack
 * without a resource pack may write {@code "title"}, {@code "author"} and {@code "quote"} as plain text
 * (an unknown lang key is shown as it is written). A file that does not parse is logged and skipped by
 * vanilla; one the rules refuse (a book of less than a day, a chance over a hundred) is logged and skipped here.
 */
public final class BookFiles {

    public static final FileToIdConverter BOOKS = FileToIdConverter.json("citymustgrow/book");

    /** A book's file before it gets its id. */
    record Spec(String skill, int xp, int perkChance, double days, String rarity, int price, Optional<String> title,
                Optional<String> author, Optional<String> quote) {

        Book withId(String id) {
            var skill = Skill.valueOf(this.skill.toUpperCase(Locale.ROOT));
            var rarity = Rarity.valueOf(this.rarity.toUpperCase(Locale.ROOT));
            return new Book(id, skill, xp, perkChance, Book.ticks(days), rarity, price, title.orElse(Book.words(id, "title")),
                    author.orElse(Book.words(id, "author")), quote.orElse(Book.words(id, "quote")));
        }
    }

    static final Codec<Spec> SPEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("skill").forGetter(Spec::skill),
            Codec.INT.fieldOf("xp").forGetter(Spec::xp),
            Codec.INT.fieldOf("perk_chance").forGetter(Spec::perkChance),
            Codec.DOUBLE.fieldOf("days").forGetter(Spec::days),
            Codec.STRING.optionalFieldOf("rarity", "common").forGetter(Spec::rarity),
            Codec.INT.fieldOf("price").forGetter(Spec::price),
            Codec.STRING.optionalFieldOf("title").forGetter(Spec::title),
            Codec.STRING.optionalFieldOf("author").forGetter(Spec::author),
            Codec.STRING.optionalFieldOf("quote").forGetter(Spec::quote)
    ).apply(instance, Spec::new));

    private BookFiles() {
    }

    /** Every book the data packs give, by id. */
    public static Map<String, Book> load(ResourceManager resources, Consumer<String> problems) {
        var files = new HashMap<Identifier, Spec>();
        SimpleJsonResourceReloadListener.scanDirectory(resources, BOOKS, JsonOps.INSTANCE, SPEC, files);
        return assemble(files, problems);
    }

    static Map<String, Book> assemble(Map<Identifier, Spec> files, Consumer<String> problems) {
        var books = new TreeMap<String, Book>();
        new TreeMap<>(files).forEach((file, spec) -> {
            try {
                books.put(file.getPath(), spec.withId(file.getPath()));
            } catch (IllegalArgumentException refused) {
                problems.accept("book " + file + ": " + refused.getMessage());
            }
        });
        return books;
    }
}
