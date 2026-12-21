package com.devscafe.citymustgrow.common.reading;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.core.reading.Book;
import com.devscafe.citymustgrow.core.reading.Rarity;
import com.devscafe.citymustgrow.protocol.ReadingView;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.util.GsonHelper;
import org.junit.jupiter.api.Test;

/** The books the mod ships (decision livros §2), read through vanilla, their words in both languages, and the bookseller's stock. */
class ShippedBooksTest {

    private static final Path LANG = Path.of("..", "client-common", "src", "main", "resources", "assets", "citymustgrow", "lang");
    private static final Pattern ENTRY = Pattern.compile("^\\s*\"([^\"]+)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"", Pattern.MULTILINE);
    private static final String UI = "citymustgrow.reading.";
    /** The reading's own words: the facade's messages, the item's lore, the sheet's tab and the quote's page. */
    private static final Set<String> SAID = Set.of("lore.author", "lore.teaches", "blank", "off", "started", "resumed", "progress",
            "ready", "closed", "unlocked", "stolen", "tab", "now", "none", "days", "read", "read.none", "perks", "perks.none",
            "teaches", "quote.title", "quote.again", "quote.gain", "quote.unlocked", "quote.known", "state.book");

    private static MultiPackResourceManager resources() throws URISyntaxException {
        var anyFile = ShippedBooksTest.class.getResource("/data/minecraft/citymustgrow/job/farmer.json");
        var root = Path.of(anyFile.toURI()).getParent().getParent().getParent().getParent().getParent();
        var pack = new PathPackResources(new PackLocationInfo("citymustgrow", Component.literal("test"), PackSource.BUILT_IN,
                Optional.empty()), root);
        return new MultiPackResourceManager(PackType.SERVER_DATA, List.of(pack));
    }

    private static Map<String, Book> shipped() throws URISyntaxException {
        var problems = new ArrayList<String>();
        try (var resources = resources()) {
            var books = BookFiles.load(resources, problems::add);
            assertThat(problems).isEmpty();
            return books;
        }
    }

    private static Map<String, String> words(String language) throws IOException {
        var words = new TreeMap<String, String>();
        var matcher = ENTRY.matcher(Files.readString(LANG.resolve(language + ".json")));
        while (matcher.find()) {
            words.put(matcher.group(1), matcher.group(2));
        }
        return words;
    }

    @Test
    void every_skill_has_books_and_every_book_is_slow_and_sane() throws URISyntaxException {
        var books = shipped();
        assertThat(books).hasSize(14);
        for (var skill : Skill.values()) {
            assertThat(books.values().stream().filter(book -> book.skill() == skill).count()).as(skill.key()).isGreaterThanOrEqualTo(2);
        }
        // The user's words: books take a long while to read; one day of the game at the least.
        assertThat(books.values()).allMatch(book -> book.readingTicks() >= 24_000);
        assertThat(books.values()).allMatch(book -> book.perkChance() > 0 && book.perkChance() < 100);
        assertThat(books.get("mircilium_the_great").skill()).isEqualTo(Skill.LEADERSHIP);
        // The rarer, the longer, the more it teaches and the dearer.
        for (var book : books.values()) {
            var common = books.values().stream().filter(other -> other.rarity() == Rarity.COMMON).findFirst().orElseThrow();
            if (book.rarity() != Rarity.COMMON) {
                assertThat(book.xp()).isGreaterThan(common.xp());
                assertThat(book.readingTicks()).isGreaterThan(common.readingTicks());
                assertThat(book.price()).isGreaterThan(common.price());
            }
        }
    }

    @Test
    void every_book_has_its_title_author_and_quote_in_both_languages_and_the_quotes_are_told_apart() throws Exception {
        var books = shipped();
        for (var language : new String[] {"en_us", "pt_pt"}) {
            var words = words(language);
            for (var book : books.values()) {
                for (var key : List.of(book.title(), book.author(), book.quote())) {
                    assertThat(words.get(key)).as(language + " " + key).isNotBlank();
                }
            }
            var quotes = new TreeSet<String>();
            books.values().forEach(book -> quotes.add(words.get(book.quote())));
            assertThat(quotes).as(language).hasSize(books.size());
            assertThat(words).as(language).containsKey("item.citymustgrow.skill_book");
            var skillBookWords = new TreeSet<String>();
            words.keySet().stream().filter(key -> key.startsWith("citymustgrow.skillbook.")).forEach(skillBookWords::add);
            var expected = new TreeSet<String>();
            books.values().forEach(book -> expected.addAll(List.of(book.title(), book.author(), book.quote())));
            assertThat(skillBookWords).as(language + ": no book words left over").isEqualTo(expected);
        }
    }

    @Test
    void every_word_the_reading_says_is_in_both_languages_and_none_is_left_over() throws IOException {
        var expected = new TreeSet<String>();
        SAID.forEach(key -> expected.add(UI + key));
        Arrays.stream(Rarity.values()).forEach(rarity -> expected.add(UI + "rarity." + rarity.key()));
        Arrays.stream(ReadingView.Where.values()).forEach(where -> expected.add(UI + "where." + where.name().toLowerCase(java.util.Locale.ROOT)));
        for (var language : new String[] {"en_us", "pt_pt"}) {
            var found = new TreeSet<String>();
            words(language).keySet().stream().filter(key -> key.startsWith(UI)).forEach(found::add);
            assertThat(found).as(language).isEqualTo(expected);
        }
    }

    @Test
    void the_booksellers_stock_lists_every_shipped_book_and_nothing_else() throws Exception {
        var books = shipped();
        var file = Path.of(ShippedBooksTest.class.getResource("/data/citymustgrow/loot_table/books/bookseller_stock.json").toURI());
        var json = GsonHelper.parse(Files.readString(file));
        var stocked = new TreeSet<String>();
        json.getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries").forEach(entry -> {
            assertThat(entry.getAsJsonObject().get("name").getAsString()).isEqualTo("citymustgrow:skill_book");
            stocked.add(entry.getAsJsonObject().getAsJsonArray("functions").get(0).getAsJsonObject().getAsJsonObject("components")
                    .get("citymustgrow:book").getAsString());
        });
        assertThat(stocked).isEqualTo(new TreeSet<>(books.keySet()));
    }

    @Test
    void a_book_the_rules_refuse_is_told_and_skipped_and_plain_words_stand_in_for_lang_lines() {
        var problems = new ArrayList<String>();
        var quick = new BookFiles.Spec("trade", 100, 10, 0.5, "common", 4, Optional.empty(), Optional.empty(), Optional.empty());
        var plain = new BookFiles.Spec("speech", 100, 10, 1, "rare", 4, Optional.of("A Plain Book"), Optional.of("Nobody"),
                Optional.of("Plain words."));
        var books = BookFiles.assemble(Map.of(Identifier.fromNamespaceAndPath("pack", "quick"), quick,
                Identifier.fromNamespaceAndPath("pack", "plain"), plain), problems::add);
        assertThat(books).containsOnlyKeys("plain");
        assertThat(problems).singleElement().asString().contains("quick").contains("a day at least");
        var book = books.get("plain");
        assertThat(book.title()).isEqualTo("A Plain Book");
        assertThat(book.quote()).isEqualTo("Plain words.");
        assertThat(book.rarity()).isEqualTo(Rarity.RARE);
        assertThat(book.readingTicks()).isEqualTo(24_000);
    }

    @Test
    void every_skill_has_a_cover_of_its_own() {
        assertThat(BookLooks.COVERS).containsOnlyKeys(Skill.values());
        assertThat(new TreeSet<>(BookLooks.COVERS.values())).hasSize(Skill.values().length);
    }
}
