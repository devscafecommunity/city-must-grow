package com.devscafe.citymustgrow.client.village;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.protocol.ChroniclePage;
import com.devscafe.citymustgrow.protocol.ChroniclePage.Arg;
import com.devscafe.citymustgrow.protocol.ChroniclePage.Phrase;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.util.GsonHelper;
import org.junit.jupiter.api.Test;

/**
 * The chronicle's pages read in the languages the mod ships: the words come from the lang files,
 * as the game would word them (Java's format, which reads {@code %s} and {@code %1$s} as Minecraft does).
 */
class ChronicleProseTest {

    static ChronicleProse.Words language(String locale) throws IOException {
        var words = new TreeMap<String, String>();
        try (var in = ChronicleProseTest.class.getResourceAsStream("/assets/citymustgrow/lang/" + locale + ".json")) {
            JsonObject json = GsonHelper.parse(new InputStreamReader(in, StandardCharsets.UTF_8));
            json.entrySet().forEach(entry -> words.put(entry.getKey(), entry.getValue().getAsString()));
        }
        words.put("entity.minecraft.warden", "Warden");
        return words(words);
    }

    static ChronicleProse.Words words(Map<String, String> words) {
        return new ChronicleProse.Words() {
            @Override
            public boolean has(String key) {
                return words.containsKey(key);
            }

            @Override
            public String word(String key, Object... args) {
                return String.format(Locale.ROOT, words.getOrDefault(key, key), args);
            }
        };
    }

    private static Arg names(long others, String... names) {
        return new Arg(Arg.Kind.NAMES, List.of(names), List.of(others));
    }

    private static Arg cause(String cause) {
        return new Arg(Arg.Kind.CAUSE, List.of(cause), List.of());
    }

    private static Arg level(long level) {
        return new Arg(Arg.Kind.LEVEL, List.of(), List.of(level));
    }

    /** Day 23 of the user's example: a sunny day, a terrible night, guards and villagers fallen. */
    static ChroniclePage night() {
        return new ChroniclePage(22, 22, "steady", List.of(
                new Phrase("citymustgrow.day.sky.clear.night.0", List.of()),
                new Phrase("citymustgrow.day.attack.night.horde.0", List.of(new Arg(Arg.Kind.FOES,
                        List.of("minecraft:skeleton", "minecraft:zombie"), List.of(3L, 9L)))),
                new Phrase("citymustgrow.day.fallen.guard.many.0", List.of(names(0, "Rui Lobo", "Ana Lobo"), cause("minecraft:zombie"))),
                new Phrase("citymustgrow.day.fallen.villager.many.0", List.of(names(0, "Tomé Sá", "Inês Sá", "Zé Mau"),
                        cause("minecraft:skeleton")))));
    }

    static ChroniclePage decline() {
        return new ChroniclePage(23, 23, "struggling", List.of(
                new Phrase("citymustgrow.day.open.bad.0", List.of()),
                new Phrase("citymustgrow.day.fact.level_down.0", List.of(level(5), level(3))),
                new Phrase("citymustgrow.day.close.struggling.bad.0", List.of())));
    }

    @Test
    void the_users_day_reads_as_prose_in_english() throws IOException {
        var english = language("en_us");

        assertThat(ChronicleProse.heading(english, night())).isEqualTo("Day 23:");
        assertThat(ChronicleProse.text(english, night())).isEqualTo("That was a sunny day, but the night was terrible. "
                + "We were attacked by hordes of monsters: 3 skeletons and 9 zombies. I do not know how we are going to survive. "
                + "In that fight our brave warriors Rui Lobo and Ana Lobo fell at the hands of zombies. "
                + "In the confusion our beloved villagers Tomé Sá, Inês Sá and Zé Mau died at the hands of skeletons.");
        assertThat(ChronicleProse.text(english, decline())).isEqualTo("It was a hard day. Due to the decrease of our people we "
                + "could not keep the standing of a city, and declined to a mere town. Harsh times ahead. The days ahead look grim.");
    }

    @Test
    void and_in_portuguese() throws IOException {
        var portuguese = language("pt_pt");

        assertThat(ChronicleProse.heading(portuguese, night())).isEqualTo("Dia 23:");
        assertThat(ChronicleProse.text(portuguese, night())).isEqualTo("Foi um dia de sol, mas a noite foi terrível. "
                + "Fomos atacados por hordas de monstros: 3 esqueletos e 9 zombies. Não sei como vamos sobreviver. "
                + "Nessa luta, os nossos bravos guerreiros Rui Lobo e Ana Lobo tombaram às mãos de zombies. "
                + "Na confusão, os nossos queridos Tomé Sá, Inês Sá e Zé Mau morreram às mãos de esqueletos.");
        assertThat(ChronicleProse.text(portuguese, decline())).contains("não conseguimos manter a categoria de cidade e "
                + "descemos a simples vila");
    }

    @Test
    void folded_quiet_days_are_headed_by_their_span() throws IOException {
        var page = new ChroniclePage(24, 26, "abandoned", List.of(new Phrase("citymustgrow.day.quiet.abandoned.0", List.of())));

        assertThat(ChronicleProse.heading(language("en_us"), page)).isEqualTo("Days 25–27:");
        assertThat(ChronicleProse.heading(language("pt_pt"), page)).isEqualTo("Dias 25 a 27:");
        assertThat(ChronicleProse.text(language("en_us"), page)).isEqualTo("Only the wind walked the streets.");
    }

    @Test
    void names_are_listed_and_the_rest_counted() throws IOException {
        var english = language("en_us");

        assertThat(ChronicleProse.list(english, List.of("A"), 0)).isEqualTo("A");
        assertThat(ChronicleProse.list(english, List.of("A", "B"), 0)).isEqualTo("A and B");
        assertThat(ChronicleProse.list(english, List.of("A", "B", "C"), 0)).isEqualTo("A, B and C");
        assertThat(ChronicleProse.list(english, List.of("A", "B"), 3)).isEqualTo("A, B and 3 others");
        assertThat(ChronicleProse.list(language("pt_pt"), List.of("A", "B"), 3)).isEqualTo("A, B e mais 3");
        assertThat(ChronicleProse.list(english, List.of(), 4)).isEqualTo("4");
    }

    @Test
    void a_lone_foe_reads_as_one_and_a_foe_of_no_words_of_ours_by_its_own_name() throws IOException {
        var english = language("en_us");
        var foes = new Arg(Arg.Kind.FOES, List.of("minecraft:spider", "minecraft:warden", "othermod:gloom_beast"),
                List.of(1L, 1L, 2L));

        assertThat(ChronicleProse.foes(english, foes)).isEqualTo("a spider, warden and 2 gloom beast");
        assertThat(ChronicleProse.foes(language("pt_pt"), foes)).startsWith("uma aranha, warden e 2 ");
    }

    @Test
    void every_way_to_die_has_words_and_an_unknown_one_is_ill_fortune() throws IOException {
        var english = language("en_us");

        assertThat(ChronicleProse.cause(english, "fall")).isEqualTo("in a fall");
        assertThat(ChronicleProse.cause(english, "hunger")).isEqualTo("of hunger");
        assertThat(ChronicleProse.cause(english, "lightning")).isEqualTo("by ill fortune");
        assertThat(ChronicleProse.cause(english, "minecraft:witch")).isEqualTo("at the hands of witches");
        assertThat(ChronicleProse.cause(english, "citymustgrow:bandit")).isEqualTo("at the hands of bandits");
        assertThat(ChronicleProse.cause(language("pt_pt"), "citymustgrow:bandit")).contains("bandidos");
        assertThat(ChronicleProse.level(english, 9)).isEqualTo("level 9");
    }

    @Test
    void an_entry_with_no_prose_reads_by_its_chronicle_line_or_its_own_name() throws IOException {
        var english = language("en_us");
        var number = new Arg(Arg.Kind.NUMBER, List.of(), List.of(12L));

        assertThat(ChronicleProse.sentence(english, new Phrase("citymustgrow.chronicle.chain_crafted", List.of(number))))
                .isEqualTo("Its workshops made 12 goods.");
        assertThat(ChronicleProse.sentence(english, new Phrase("citymustgrow.chronicle.cleric_lacks_x", List.of(number))))
                .isEqualTo("Cleric lacks x (12).");
        assertThat(ChronicleProse.sentence(words(Map.of("k", "")), new Phrase("k", List.of()))).isEmpty();
        assertThat(ChronicleProse.sentence(words(Map.of("k", "done!")), new Phrase("k", List.of()))).isEqualTo("Done!");
    }

    @Test
    void prose_wraps_at_spaces_to_the_width_and_a_long_word_stands_alone() {
        java.util.function.ToIntFunction<String> chars = String::length;

        assertThat(ChronicleProse.wrap("the night was terrible", 10, chars)).containsExactly("the night", "was", "terrible");
        assertThat(ChronicleProse.wrap("a  unbelievably b", 5, chars)).containsExactly("a", "unbelievably", "b");
        assertThat(ChronicleProse.wrap("", 5, chars)).isEmpty();
    }

    @Test
    void the_book_shows_the_latest_page_first_each_headed_and_followed_by_a_blank_line() throws IOException {
        var rows = VillageBookScreen.prose(List.of(night(), decline()), language("en_us"), 200, String::length);

        assertThat(rows.getFirst().text().getString()).isEqualTo("Day 24:");
        assertThat(rows.getFirst().tone()).isEqualTo(com.devscafe.citymustgrow.ui.theme.Tone.TITLE);
        assertThat(rows).extracting(row -> row.text().getString()).contains("Day 23:", "");
        assertThat(rows.getLast().text().getString()).isEmpty();
        var abandoned = VillageBookScreen.prose(List.of(new ChroniclePage(1, 1, "abandoned",
                List.of(new Phrase("citymustgrow.day.open.empty.0", List.of())))), language("en_us"), 200, String::length);
        assertThat(abandoned.get(1).tone()).isEqualTo(com.devscafe.citymustgrow.ui.theme.Tone.MUTED);
    }
}
