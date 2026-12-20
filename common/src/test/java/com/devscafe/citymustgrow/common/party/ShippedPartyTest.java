package com.devscafe.citymustgrow.common.party;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.party.Stance;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/**
 * What the caravan master ships (decision mestre-da-caravana): every line it says has words in
 * both languages with as many arguments, the languages word nothing of it that is never said, and
 * the item has its recipe (a paper and an iron sword) and its model.
 */
class ShippedPartyTest {

    private static final Path LANG = Path.of("..", "client-common", "src", "main", "resources", "assets", "citymustgrow", "lang");
    private static final Path CARAVAN = Path.of("src", "main", "java", "com", "devscafe", "citymustgrow", "common", "party", "Caravan.java");
    private static final Pattern ENTRY = Pattern.compile("^\\s*\"([^\"]+)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"", Pattern.MULTILINE);
    private static final Pattern SAID = Pattern.compile("new Said\\(\"([a-z_]+)\"");
    private static final String PARTY = "citymustgrow.party.";

    private static Map<String, String> lang(String name) throws IOException {
        var text = Files.readString(LANG.resolve(name + ".json"), StandardCharsets.UTF_8);
        var lines = new TreeMap<String, String>();
        var found = ENTRY.matcher(text);
        while (found.find()) {
            lines.put(found.group(1), found.group(2));
        }
        return lines;
    }

    private static long args(String line) {
        return Pattern.compile("%s").matcher(line.replace("%%", "")).results().count();
    }

    @Test
    void every_line_of_the_party_is_worded_in_both_languages_with_as_many_arguments() throws IOException {
        var english = lang("en_us");
        var portuguese = lang("pt_pt");
        var ours = english.keySet().stream().filter(key -> key.startsWith(PARTY)).collect(Collectors.toCollection(TreeSet::new));
        assertThat(ours).hasSizeGreaterThan(40);
        TreeSet<String> theirs = portuguese.keySet().stream().filter(key -> key.startsWith(PARTY))
                .collect(Collectors.toCollection(TreeSet::new));
        assertThat(theirs).isEqualTo(ours);
        for (var key : ours) {
            assertThat(args(portuguese.get(key))).as(key).isEqualTo(args(english.get(key)));
        }
        assertThat(english).containsKey("item.citymustgrow.caravan_master");
        assertThat(portuguese.get("item.citymustgrow.caravan_master")).isEqualTo("Mestre da Caravana");
    }

    @Test
    void everything_the_caravan_says_is_worded_and_nothing_worded_is_left_unsaid() throws IOException {
        var english = lang("en_us");
        var said = new TreeSet<String>();
        var found = SAID.matcher(Files.readString(CARAVAN, StandardCharsets.UTF_8));
        while (found.find()) {
            said.add(found.group(1));
        }
        // An order says the stance it gave, or that one stashed was called back.
        Arrays.stream(Stance.values()).map(stance -> stance.name().toLowerCase(Locale.ROOT)).forEach(said::add);
        said.add("recalled");
        var worded = english.keySet().stream().filter(key -> key.startsWith(PARTY + "said."))
                .map(key -> key.substring((PARTY + "said.").length())).collect(Collectors.toCollection(TreeSet::new));
        assertThat(worded).isEqualTo(said);
    }

    @Test
    void the_item_is_made_of_a_paper_and_an_iron_sword_and_looks_like_them() throws IOException {
        var recipe = Files.readString(Path.of("src", "main", "resources", "data", "citymustgrow", "recipe", "caravan_master.json"));
        assertThat(recipe).contains("crafting_shapeless", "\"minecraft:paper\"", "\"minecraft:iron_sword\"", "citymustgrow:caravan_master");
        var model = Files.readString(Path.of("..", "client-common", "src", "main", "resources", "assets", "citymustgrow", "models", "item",
                "caravan_master.json"));
        assertThat(model).contains("minecraft:item/paper", "minecraft:item/iron_sword");
        assertThat(Files.exists(Path.of("..", "client-common", "src", "main", "resources", "assets", "citymustgrow", "items",
                "caravan_master.json"))).isTrue();
    }
}
