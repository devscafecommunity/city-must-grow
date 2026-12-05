package com.devscafe.citymustgrow.client.village;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.protocol.MarketOffer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class VillageTextTest {

    private static final Pattern KEY = Pattern.compile("\"((?:citymustgrow\\.(?:hud|book|market|news)|key\\.citymustgrow)[a-z_.]*[a-z_])\"");

    /** A lang file's keys: every {@code "key":} at the start of a line (the files are flat, one entry a line). */
    private static final Pattern ENTRY = Pattern.compile("(?m)^\\s*\"([^\"]+)\"\\s*:");

    private static Set<String> lang(String locale) throws IOException {
        try (var in = VillageTextTest.class.getResourceAsStream("/assets/citymustgrow/lang/" + locale + ".json")) {
            var text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            return ENTRY.matcher(text).results().map(match -> match.group(1)).collect(Collectors.toSet());
        }
    }

    @Test
    void both_languages_translate_the_same_keys() throws IOException {
        assertThat(lang("pt_pt")).isNotEmpty().isEqualTo(lang("en_us"));
    }

    @Test
    void every_hud_and_book_key_in_the_code_is_translated() throws IOException {
        var english = lang("en_us");
        var used = Stream.of("client-common/src/main/java", "common/src/main/java")
                .map(dir -> Path.of(System.getProperty("user.dir")).getParent().resolve(dir))
                .filter(Files::isDirectory)
                .flatMap(VillageTextTest::sources)
                .flatMap(source -> KEY.matcher(read(source)).results().map(match -> match.group(1)))
                .filter(key -> !key.endsWith("."))
                .collect(Collectors.toSet());
        // Built from the deal's status and the price's mood (core and protocol enums).
        Stream.of("not_traded_here", "nothing_offered", "warehouse_busy", "village_cannot_pay", "out_of_stock",
                        "cannot_afford", "untrusted")
                .forEach(status -> used.add("citymustgrow.market.refused." + status));
        for (var mood : MarketOffer.Mood.values()) {
            if (mood != MarketOffer.Mood.USUAL) {
                used.add("citymustgrow.market.mood." + mood.name().toLowerCase(Locale.ROOT));
            }
        }
        for (var tab : VillageBookScreen.Tab.values()) {
            used.add("citymustgrow.book.tab." + tab.name().toLowerCase(Locale.ROOT));
        }

        assertThat(used).isNotEmpty();
        assertThat(english).containsAll(used);
    }

    @Test
    void big_stocks_fit_under_an_icon() {
        assertThat(VillageBookScreen.abbreviate(64)).isEqualTo("64");
        assertThat(VillageBookScreen.abbreviate(1000)).isEqualTo("1k");
        assertThat(VillageBookScreen.abbreviate(1234)).isEqualTo("1.2k");
        assertThat(VillageBookScreen.abbreviate(2_500_000)).isEqualTo("2.5M");
    }

    @Test
    void a_missing_name_still_reads_well() {
        assertThat(VillageNames.pretty("town_hall")).isEqualTo("Town hall");
        assertThat(VillageNames.pretty("")).isEmpty();
    }

    private static Stream<Path> sources(Path dir) {
        try {
            return Files.walk(dir).filter(path -> path.toString().endsWith(".java")).toList().stream();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String read(Path path) {
        try {
            return Files.readString(path);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
