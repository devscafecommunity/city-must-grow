package com.devscafe.citymustgrow.common.sheet;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.progression.Effect;
import com.devscafe.citymustgrow.core.progression.Perk;
import com.devscafe.citymustgrow.core.progression.PerkTree;
import com.devscafe.citymustgrow.core.progression.Skill;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Every word the character sheet shows (skills and their tips, perks, effects, statistics) is in
 * both languages, and every sheet word the languages have is shown by something.
 */
class SheetWordsTest {

    private static final Path LANG = Path.of("..", "client-common", "src", "main", "resources", "assets", "citymustgrow", "lang");
    private static final Pattern ENTRY = Pattern.compile("^\\s*\"([^\"]+)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"", Pattern.MULTILINE);
    private static final String PREFIX = "citymustgrow.sheet.";
    /** The screen's own words, besides the tables'. */
    private static final Set<String> SCREEN = Set.of("title", "tab.character", "tab.perks", "tab.quests", "tab.stats", "main_level",
            "main_level.tip", "points", "skills", "level", "xp", "xp.max", "figure", "off", "tier", "tier.master", "pick", "take",
            "state.taken", "state.open", "state.excluded", "needs", "needs_main", "raised");

    private static Map<String, String> words(String language) throws IOException {
        var words = new TreeMap<String, String>();
        var matcher = ENTRY.matcher(Files.readString(LANG.resolve(language + ".json")));
        while (matcher.find()) {
            words.put(matcher.group(1), matcher.group(2));
        }
        return words;
    }

    private static Set<String> shown() {
        var keys = new TreeSet<String>();
        SCREEN.forEach(key -> keys.add(PREFIX + key));
        Arrays.stream(Skill.values()).forEach(skill -> {
            keys.add(PREFIX + "skill." + skill.key());
            keys.add(PREFIX + "skill." + skill.key() + ".tip");
        });
        PerkTree.DEFAULT.perks().stream().map(Perk::id).forEach(id -> keys.add(PREFIX + "perk." + id));
        Arrays.stream(Effect.values()).forEach(effect -> keys.add(PREFIX + "effect." + effect.key()));
        SheetViews.STATS.forEach(tally -> keys.add(PREFIX + "stat." + tally.key()));
        return keys;
    }

    @Test
    void every_word_the_sheet_shows_is_in_both_languages_and_none_is_left_over() throws IOException {
        for (var language : new String[] {"en_us", "pt_pt"}) {
            var words = words(language);
            var sheetWords = new TreeSet<String>();
            words.keySet().stream().filter(key -> key.startsWith(PREFIX)).forEach(sheetWords::add);
            assertThat(sheetWords).as(language).isEqualTo(shown());
            assertThat(words).as(language).containsKey("item.citymustgrow.identity_tag");
        }
    }
}
