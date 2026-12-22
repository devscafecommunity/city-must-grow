package com.devscafe.citymustgrow.client.guide;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.GsonHelper;
import org.junit.jupiter.api.Test;

/**
 * The shipped guide books are laid out whole in both languages, at the screen's own page sizes
 * (the full window and the small one of a high GUI scale): nothing runs off a page, every link
 * leads somewhere, every fact named is given and every text has words. With {@code GUIDE_PREVIEW}
 * set to a folder, every spread is also painted there as a PNG ({@link GuidePreview}).
 */
class ShippedGuidesTest {

    static final Path ASSETS = Path.of("src/main/resources/assets/citymustgrow");

    static JsonObject lang(String name) throws IOException {
        return GsonHelper.parse(Files.readString(ASSETS.resolve("lang/" + name + ".json")));
    }

    static List<GuideBook> shipped() throws IOException {
        var books = new ArrayList<GuideBook>();
        try (var files = Files.list(ASSETS.resolve(GuideBooks.FOLDER))) {
            for (var file : files.sorted().toList()) {
                String id = file.getFileName().toString().replace(".json", "");
                books.add(GuideBook.parse(id, GsonHelper.parse(Files.readString(file))));
            }
        }
        return books;
    }

    @Test
    void every_shipped_book_is_laid_out_whole_in_both_languages() throws IOException {
        var books = shipped();
        assertThat(books).extracting(GuideBook::id).contains("man_at_forge");
        for (var book : books) {
            assertThat(book.warnings()).as(book.id()).isEmpty();
            for (var language : List.of("en_us", "pt_pt")) {
                var words = lang(language);
                for (var text : book.texts()) {
                    if (text.startsWith("citymustgrow.") || text.startsWith("block.") || text.startsWith("item.")) {
                        assertThat(words.has(text)).as("%s has words for %s", language, text).isTrue();
                    }
                }
                for (var window : List.of(new int[]{404, 236}, new int[]{304, 224})) {
                    var metrics = GuideScreen.metrics(window[0], window[1]);
                    var laid = GuideLayout.lay(book, key -> words.has(key) ? words.get(key).getAsString() : key, GuidePreview.FONT, metrics);
                    assertThat(laid.brokenLinks()).as("%s %s: links to nowhere", book.id(), language).isEmpty();
                    assertThat(laid.missing()).as("%s %s: facts named and not given", book.id(), language).isEmpty();
                    GuideLayoutTest.assertFits(laid, GuidePreview.FONT, metrics);
                }
            }
        }
    }

    @Test
    void the_preview_is_painted_when_asked() throws IOException {
        var folder = System.getenv("GUIDE_PREVIEW");
        if (folder == null || folder.isBlank()) {
            return;
        }
        for (var book : shipped()) {
            for (var language : List.of("en_us", "pt_pt")) {
                var words = lang(language);
                var painted = GuidePreview.paint(book, key -> words.has(key) ? words.get(key).getAsString() : key,
                        Path.of(folder).resolve(book.id()).resolve(language));
                assertThat(painted).isNotEmpty();
            }
        }
    }
}
