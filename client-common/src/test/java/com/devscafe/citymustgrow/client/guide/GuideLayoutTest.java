package com.devscafe.citymustgrow.client.guide;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.util.GsonHelper;
import org.junit.jupiter.api.Test;

/** Pages are cut by what fits: any length of words wraps and runs on, and nothing is left hanging. */
class GuideLayoutTest {

    private static final GuideLayout.Measure SIX = text -> text.length() * 6;
    private static final GuideLayout.Metrics PAGE = new GuideLayout.Metrics(160, 150, 10);

    private static GuideBook book(String... elements) {
        return GuideBook.parse("test", GsonHelper.parse("{\"title\":\"The Book\",\"subtitle\":\"of tests\",\"facts\":{\"n\":\"4\"},\"chapters\":["
                + "{\"id\":\"a\",\"title\":\"First\",\"pages\":[{\"id\":\"one\",\"elements\":[" + String.join(",", elements) + "]}]},"
                + "{\"id\":\"b\",\"title\":\"Second\",\"pages\":[{\"id\":\"one\",\"elements\":[{\"type\":\"paragraph\",\"text\":\"end\"}]},"
                + "{\"id\":\"two\",\"elements\":[{\"type\":\"paragraph\",\"text\":\"more\"}]}]}]}"));
    }

    private static String paragraph(String text) {
        return "{\"type\":\"paragraph\",\"text\":\"" + text + "\"}";
    }

    private static List<GuideLayout.Words> words(GuideLayout.Page page) {
        var words = new ArrayList<GuideLayout.Words>();
        page.marks().forEach(mark -> {
            if (mark instanceof GuideLayout.Words written) {
                words.add(written);
            }
        });
        return words;
    }

    /** Nothing drawn outside the page: the rule every layout must keep. */
    static void assertFits(GuideLayout.Laid laid, GuideLayout.Measure measure, GuideLayout.Metrics page) {
        for (int index = 0; index < laid.pages().size(); index++) {
            for (var mark : laid.pages().get(index).marks()) {
                int right = switch (mark) {
                    case GuideLayout.Words written -> written.x() + measure.width(written.text());
                    case GuideLayout.Bar bar -> bar.x() + bar.width();
                    case GuideLayout.Stack stack -> stack.x() + 16;
                    case GuideLayout.Picture picture -> picture.x() + picture.width();
                };
                int bottom = switch (mark) {
                    case GuideLayout.Words written -> written.y() + page.lineHeight() - 1;
                    case GuideLayout.Bar bar -> bar.y() + bar.height();
                    case GuideLayout.Stack stack -> stack.y() + 16;
                    case GuideLayout.Picture picture -> picture.y() + picture.height();
                };
                assertThat(mark.x()).as("page %s: %s", index + 1, mark).isGreaterThanOrEqualTo(0);
                assertThat(right).as("page %s: %s runs off the right", index + 1, mark).isLessThanOrEqualTo(page.pageWidth());
                assertThat(bottom).as("page %s: %s runs off the foot", index + 1, mark).isLessThanOrEqualTo(page.pageHeight());
            }
        }
    }

    @Test
    void long_words_wrap_and_run_on_to_as_many_pages_as_they_need() {
        String text = "lorem ipsum dolor sit amet ".repeat(40).trim();
        var laid = GuideLayout.lay(book(paragraph(text)), key -> key, SIX, PAGE);

        assertFits(laid, SIX, PAGE);
        int first = laid.anchors().get("a");
        int second = laid.anchors().get("b");
        assertThat(second - first).isGreaterThan(1);
        var all = new StringBuilder();
        for (int page = first; page < second; page++) {
            words(laid.pages().get(page)).forEach(written -> all.append(written.text()).append(' '));
        }
        assertThat(all.toString().replace("First ", "").trim()).isEqualTo(text);
    }

    @Test
    void a_longer_translation_takes_more_pages_and_still_fits() {
        var book = book(paragraph("key.text"), "{\"type\":\"table\",\"header\":[\"key.h\",\"key.h\"],\"rows\":[[\"key.h\",\"key.h\"]]}",
                "{\"type\":\"callout\",\"text\":\"key.text\"}", "{\"type\":\"steps\",\"steps\":[{\"hold\":\"a:b\",\"text\":\"key.text\"}]}");
        var english = Map.of("key.text", "short words here", "key.h", "head");
        var portuguese = Map.of("key.text", "palavras bastante mais compridas ".repeat(5).trim(), "key.h", "cabeçalho comprido");
        var short_ = GuideLayout.lay(book, key -> english.getOrDefault(key, key), SIX, PAGE);
        var long_ = GuideLayout.lay(book, key -> portuguese.getOrDefault(key, key), SIX, PAGE);

        assertFits(short_, SIX, PAGE);
        assertFits(long_, SIX, PAGE);
        assertThat(long_.pages().size()).isGreaterThan(short_.pages().size());
    }

    @Test
    void a_heading_is_never_left_at_the_foot_of_a_page() {
        // Eight one-line paragraphs under the chapter's title fill the page down to where only a heading would fit.
        var elements = new ArrayList<String>();
        for (int line = 0; line < 8; line++) {
            elements.add(paragraph("y"));
        }
        elements.add("{\"type\":\"heading\",\"text\":\"x\"}");
        elements.add(paragraph("the words under the heading"));
        var laid = GuideLayout.lay(book(elements.toArray(String[]::new)), key -> key, SIX, PAGE);

        assertFits(laid, SIX, PAGE);
        for (var page : laid.pages()) {
            var written = words(page);
            if (!written.isEmpty() && page.chapter().equals("a")) {
                var last = written.get(written.size() - 1);
                assertThat(last.text()).as("the last words of a page").isNotEqualTo("x");
            }
        }
        assertThat(laid.anchors().get("b") - laid.anchors().get("a")).as("the heading went over the page with its words").isEqualTo(2);
    }

    @Test
    void links_emphasis_and_facts_are_read_out_of_the_words() {
        var laid = GuideLayout.lay(book(paragraph("see [the second](b/two), *mind* the {n} and the {missing}, or [nowhere](z)")),
                key -> key, SIX, PAGE);

        var written = words(laid.pages().get(laid.anchors().get("a")));
        assertThat(written).anySatisfy(link -> {
            assertThat(link.text()).isEqualTo("the second");
            assertThat(link.link()).isEqualTo("b/two");
            assertThat(link.ink()).isEqualTo(GuideLayout.Ink.LINK);
        });
        assertThat(written).anySatisfy(strong -> {
            assertThat(strong.text()).isEqualTo("mind");
            assertThat(strong.ink()).isEqualTo(GuideLayout.Ink.TITLE);
        });
        assertThat(written).extracting(GuideLayout.Words::text).contains("the 4", "and the ?, or");
        // The comma after a link stays on it: no space was written between them.
        assertThat(written).anySatisfy(comma -> {
            assertThat(comma.text()).isEqualTo(",");
            assertThat(comma.x()).isEqualTo(24 + SIX.width("the second"));
        });
        assertThat(laid.brokenLinks()).containsExactly("z");
        assertThat(laid.missing()).containsExactly("missing");
    }

    @Test
    void the_contents_lead_to_every_chapter_and_a_section_follows_on_while_there_is_room() {
        var laid = GuideLayout.lay(book(paragraph("words")), key -> key, SIX, PAGE);

        assertThat(laid.anchors()).containsKeys("a", "a/one", "b", "b/one", "b/two");
        assertThat(laid.anchors().get("a")).isEqualTo(1);
        assertThat(laid.anchors().get("b")).isEqualTo(2);
        assertThat(laid.anchors().get("b/two")).as("a short section before it leaves room").isEqualTo(2);
        assertThat(laid.spreads()).isEqualTo(2);
        var contents = words(laid.pages().get(0));
        assertThat(contents).extracting(GuideLayout.Words::text).contains("The Book", "of tests", "1. First", "2. Second", "2", "3");
        assertThat(contents).filteredOn(line -> line.text().equals("2. Second")).allMatch(line -> line.link().equals("b"));
    }

    @Test
    void a_section_that_would_start_low_on_a_page_takes_the_next() {
        // The first section of the second chapter fills more than half of its page.
        var long_ = GuideBook.parse("test", GsonHelper.parse("{\"title\":\"T\",\"chapters\":[{\"id\":\"b\",\"title\":\"B\",\"pages\":["
                + "{\"id\":\"one\",\"elements\":[" + paragraph("lorem ipsum dolor sit amet ".repeat(10).trim()) + "]},"
                + "{\"id\":\"two\",\"elements\":[" + paragraph("more") + "]}]}]}"));
        var laid = GuideLayout.lay(long_, key -> key, SIX, PAGE);

        assertFits(laid, SIX, PAGE);
        assertThat(laid.anchors().get("b/one")).isEqualTo(1);
        assertThat(laid.anchors().get("b/two")).isEqualTo(2);
        assertThat(words(laid.pages().get(2))).extracting(GuideLayout.Words::text).containsExactly("more");
    }

    @Test
    void what_is_written_against_a_word_goes_to_the_next_line_with_it() {
        // 160 wide: "aaaa bbbb cccc dddd eeee" is 144, and the quoted link with its comma would run past the edge.
        var laid = GuideLayout.lay(book(paragraph("aaaa bbbb cccc dddd eeee \\\"[ff](b)\\\", gg")), key -> key, SIX, PAGE);

        assertFits(laid, SIX, PAGE);
        var written = words(laid.pages().get(laid.anchors().get("a")));
        assertThat(written).filteredOn(word -> word.text().equals("\"")).first().extracting(GuideLayout.Words::x).isEqualTo(0);
        assertThat(written).filteredOn(word -> word.text().equals("ff")).first().extracting(GuideLayout.Words::x).isEqualTo(6);
    }

    @Test
    void a_word_wider_than_its_column_is_cut_rather_than_run_off() {
        var laid = GuideLayout.lay(book("{\"type\":\"table\",\"widths\":[1,3],\"header\":[\"a\",\"b\"],\"rows\":[[\"incomprehensibilities\",\"b\"]]}"),
                key -> key, SIX, PAGE);

        assertFits(laid, SIX, PAGE);
        var cut = new StringBuilder();
        words(laid.pages().get(laid.anchors().get("a"))).stream().filter(word -> word.x() == 2 && word.y() > 30)
                .forEach(word -> cut.append(word.text()));
        assertThat(cut.toString()).isEqualTo("incomprehensibilities");
    }

    @Test
    void recipes_items_and_tables_are_laid_in_their_boxes() {
        var laid = GuideLayout.lay(book("{\"type\":\"recipe\",\"recipe\":\"x:r\",\"grid\":[\"a:b\",null,null,null,\"a:b\",null,null,null,null],\"result\":\"a:c\"}",
                "{\"type\":\"recipe\",\"recipe\":\"x:s\",\"shapeless\":true,\"label\":\"a grip\",\"grid\":[\"a:b\",\"a:d\",null,null,null,null,null,null,null],\"result\":\"a:c\"}",
                "{\"type\":\"items\",\"items\":[\"a:1\",\"a:2\",\"a:3\",\"a:4\",\"a:5\",\"a:6\",\"a:7\",\"a:8\",\"a:9\",\"a:10\"]}"), key -> key, SIX, PAGE);

        assertFits(laid, SIX, PAGE);
        var page = laid.pages().get(laid.anchors().get("a"));
        long slots = page.marks().stream().filter(mark -> mark instanceof GuideLayout.Bar bar && bar.shade() == GuideLayout.Shade.SLOT).count();
        long stacks = page.marks().stream().filter(mark -> mark instanceof GuideLayout.Stack).count();
        assertThat(slots).isEqualTo(10 + 3 + 10);
        assertThat(stacks).isEqualTo(3 + 3 + 10);
        assertThat(words(page)).extracting(GuideLayout.Words::text).contains("a grip");
    }
}
