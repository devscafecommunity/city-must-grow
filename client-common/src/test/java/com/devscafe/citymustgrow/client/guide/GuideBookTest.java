package com.devscafe.citymustgrow.client.guide;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import net.minecraft.util.GsonHelper;
import org.junit.jupiter.api.Test;

/** A guide book's file is read leniently where it can be and refused plainly where it cannot. */
class GuideBookTest {

    private static GuideBook parse(String json) {
        return GuideBook.parse("test", GsonHelper.parse(json));
    }

    private static String book(String elements) {
        return "{\"title\":\"t\",\"cover\":\"#102030\",\"facts\":{\"n\":\"4\"},\"chapters\":[{\"id\":\"a\",\"title\":\"A\",\"pages\":"
                + "[{\"id\":\"one\",\"elements\":[" + elements + "]}]}]}";
    }

    @Test
    void a_book_is_read_with_every_kind_of_element() {
        var book = parse(book("{\"type\":\"heading\",\"text\":\"h\"},{\"type\":\"paragraph\",\"text\":\"p\"},"
                + "{\"type\":\"items\",\"items\":[\"minecraft:stick\",{\"id\":\"x:y\",\"model\":[\"m\"],\"tint\":\"#FF0000\"}],\"caption\":\"c\"},"
                + "{\"type\":\"recipe\",\"recipe\":\"x:r\",\"grid\":[\"a:b\",null,null,null,null,null,null,null,null],\"result\":\"a:c\"},"
                + "{\"type\":\"steps\",\"steps\":[{\"hold\":\"a:b\",\"text\":\"s\"},{\"text\":\"s2\"}]},"
                + "{\"type\":\"table\",\"header\":[\"h1\",\"h2\"],\"rows\":[[\"c1\",\"c2\"]]},"
                + "{\"type\":\"callout\",\"kind\":\"tip\",\"text\":\"k\"},"
                + "{\"type\":\"image\",\"texture\":\"x:textures/t.png\",\"width\":32,\"height\":16}"));

        assertThat(book.cover()).isEqualTo(0x102030);
        assertThat(book.facts()).containsEntry("n", "4");
        assertThat(book.warnings()).isEmpty();
        var elements = book.chapters().get(0).sections().get(0).elements();
        assertThat(elements).hasSize(8);
        assertThat(((GuideBook.Items) elements.get(2)).items().get(1)).isEqualTo(new GuideBook.Icon("x:y", java.util.List.of("m"), 0xFF0000));
        assertThat(((GuideBook.Recipe) elements.get(3)).grid().get(1).none()).isTrue();
        assertThat(book.texts()).contains("t", "A", "h", "p", "c", "s", "s2", "h1", "c2", "k");
        assertThat(book.icons()).extracting(GuideBook.Icon::item).contains("minecraft:stick", "x:y", "a:b", "a:c");
    }

    @Test
    void an_unknown_element_is_skipped_with_a_warning_not_a_crash() {
        var book = parse(book("{\"type\":\"hologram\",\"text\":\"x\"},{\"type\":\"paragraph\",\"text\":\"p\"},"
                + "{\"type\":\"callout\",\"kind\":\"shout\",\"text\":\"k\"}"));

        assertThat(book.chapters().get(0).sections().get(0).elements()).hasSize(2);
        assertThat(book.warnings()).hasSize(2);
        assertThat(book.warnings().get(0)).contains("test: chapter a/one").contains("hologram");
    }

    @Test
    void a_broken_book_says_what_is_wrong_and_where() {
        assertThatThrownBy(() -> parse("{\"chapters\":[]}")).isInstanceOf(GuideBook.FormatException.class).hasMessageContaining("title");
        assertThatThrownBy(() -> parse("{\"title\":\"t\",\"chapters\":[]}")).hasMessageContaining("no chapters");
        assertThatThrownBy(() -> parse(book("{\"type\":\"paragraph\"}"))).hasMessageContaining("chapter a/one").hasMessageContaining("text");
        assertThatThrownBy(() -> parse(book("{\"type\":\"table\",\"header\":[\"a\",\"b\"],\"rows\":[[\"only\"]]}")))
                .hasMessageContaining("1 cells under 2 headers");
        assertThatThrownBy(() -> parse(book("{\"type\":\"recipe\",\"recipe\":\"r\",\"grid\":[\"a:b\"],\"result\":\"a:c\"}")))
                .hasMessageContaining("nine cells");
        assertThatThrownBy(() -> parse("{\"title\":\"t\",\"cover\":\"red\",\"chapters\":[]}")).hasMessageContaining("not a colour");
        assertThatThrownBy(() -> parse("{\"title\":\"t\",\"chapters\":[{\"id\":\"a\",\"title\":\"A\",\"pages\":[]}]}")).hasMessageContaining("no pages");
    }
}
