package com.devscafe.citymustgrow.common.cartography;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.app.ConstructionService;
import com.devscafe.citymustgrow.core.cartography.OrderDesk;
import com.devscafe.citymustgrow.core.cartography.ZoneKind;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.util.GsonHelper;
import org.junit.jupiter.api.Test;

/** Every line the Cartographer's Hand can show is in both languages. */
class HandWordsTest {

    private static final Path LANG = Path.of("..", "client-common", "src", "main", "resources", "assets", "citymustgrow", "lang");

    private static List<String> keys() {
        var keys = new ArrayList<String>(List.of("item.citymustgrow.cartographers_hand", "citymustgrow.hand.no_village",
                "citymustgrow.hand.not_governor", "citymustgrow.hand.title"));
        for (var verdict : OrderDesk.Verdict.values()) {
            keys.add("citymustgrow.hand.verdict." + verdict.name().toLowerCase(Locale.ROOT));
        }
        for (var outcome : ConstructionService.Outcome.values()) {
            keys.add("citymustgrow.hand.outcome." + outcome.name().toLowerCase(Locale.ROOT));
        }
        for (var kind : ZoneKind.values()) {
            keys.add("citymustgrow.hand.zone." + kind.name().toLowerCase(Locale.ROOT));
        }
        for (var section : List.of("land", "build", "lot", "needs", "why")) {
            keys.add("citymustgrow.hand.section." + section);
        }
        for (var tool : List.of("select", "zone", "erase", "spot", "road")) {
            keys.add("citymustgrow.hand.hint." + tool);
        }
        for (var lot : List.of("built", "underway", "plot", "proposed")) {
            keys.add("citymustgrow.hand.lot." + lot);
        }
        return keys;
    }

    @Test
    void every_ruling_outcome_zone_section_hint_and_lot_has_its_words_in_both_languages() throws Exception {
        for (var language : List.of("en_us.json", "pt_pt.json")) {
            var words = GsonHelper.parse(Files.readString(LANG.resolve(language)));
            for (var key : keys()) {
                assertThat(words.has(key)).as(language + " " + key).isTrue();
            }
            assertThat(words.keySet().stream().filter(key -> key.startsWith("citymustgrow.hand.")).count())
                    .as(language).isEqualTo(64);
        }
    }
}
