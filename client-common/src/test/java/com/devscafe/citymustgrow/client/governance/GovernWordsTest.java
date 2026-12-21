package com.devscafe.citymustgrow.client.governance;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.protocol.GovernPanel;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.util.GsonHelper;
import org.junit.jupiter.api.Test;

/** Every word the governance screen and the king's messages use is in both languages (decision direito-de-reinar). */
class GovernWordsTest {

    private static JsonObject lang(String name) throws IOException {
        return GsonHelper.parse(Files.readString(Path.of("src/main/resources/assets/citymustgrow/lang/" + name + ".json")));
    }

    /** The words the server sends the king (charter, acts, the ills) and the chronicle's lines of a reign. */
    static List<String> serverKeys() {
        var keys = new ArrayList<String>();
        for (var outcome : List.of("founded", "disabled", "already_king", "too_near", "not_here", "water", "no_hall")) {
            keys.add("citymustgrow.governance.charter." + outcome);
        }
        for (var verdict : List.of("go", "busy", "no_food", "no_soldiers")) {
            keys.add("citymustgrow.governance.decree." + verdict);
        }
        for (var kind : List.of("complaints", "famine", "riot", "desertion", "revolt_crushed", "revolt")) {
            keys.add("citymustgrow.governance.event.realm_" + kind);
            keys.add("citymustgrow.chronicle.realm_" + kind);
        }
        for (var decree : GovernWords.DECREES) {
            keys.add("citymustgrow.chronicle.realm_decree_" + decree.toLowerCase(Locale.ROOT));
        }
        keys.addAll(List.of("citymustgrow.chronicle.realm_founded", "citymustgrow.governance.not_king",
                "citymustgrow.governance.collected", "citymustgrow.governance.recruited", "citymustgrow.governance.not_recruited",
                "citymustgrow.governance.dismissed", "citymustgrow.governance.not_dismissed", "item.citymustgrow.right_to_rule"));
        return keys;
    }

    @Test
    void every_word_of_governance_is_in_english_and_portuguese_with_the_same_places() throws IOException {
        var keys = new ArrayList<>(GovernWords.keys());
        keys.addAll(serverKeys());
        var english = lang("en_us");
        var portuguese = lang("pt_pt");
        for (var key : keys) {
            assertThat(english.has(key)).as("en_us " + key).isTrue();
            assertThat(portuguese.has(key)).as("pt_pt " + key).isTrue();
            assertThat(count(portuguese.get(key).getAsString())).as(key).isEqualTo(count(english.get(key).getAsString()));
        }
    }

    @Test
    void factors_read_signed_and_in_order() {
        assertThat(GovernWords.signed(2)).isEqualTo("+2");
        assertThat(GovernWords.signed(0)).isEqualTo("0");
        assertThat(GovernWords.signed(-3)).isEqualTo("-3");
        var line = GovernWords.factors(List.of(new GovernPanel.Mood("food", 2), new GovernPanel.Mood("taxes", -1))).getString();
        assertThat(line).isEqualTo("citymustgrow.governance.factor.food +2 · citymustgrow.governance.factor.taxes -1");
        assertThat(GovernWords.stage("calm").getString()).isEqualTo("citymustgrow.governance.stage.calm");
    }

    private static long count(String text) {
        return text.chars().filter(c -> c == '%').count();
    }
}
