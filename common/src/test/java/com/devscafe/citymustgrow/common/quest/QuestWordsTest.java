package com.devscafe.citymustgrow.common.quest;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.quest.Lead;
import com.devscafe.citymustgrow.core.quest.QuestContext;
import com.devscafe.citymustgrow.core.quest.QuestPlan;
import com.devscafe.citymustgrow.core.social.Line;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * Every line a mission says (title, the giver's pitch, each step's hint and answer, each choice and
 * the giver's reply to it) has words in both languages, with room for what goes into it; and every
 * mission line the languages have is said by some mission. Swept over villages of many sizes and
 * draws, so every twist and every suspect shows.
 */
class QuestWordsTest {

    private static final Path LANG = Path.of("..", "client-common", "src", "main", "resources", "assets", "citymustgrow", "lang");
    private static final Pattern ENTRY = Pattern.compile("^\\s*\"([^\"]+)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"", Pattern.MULTILINE);
    private static final Pattern PLACE = Pattern.compile("%(?:(\\d+)\\$)?s");

    private static Map<String, String> words(String language) throws IOException {
        var words = new TreeMap<String, String>();
        var matcher = ENTRY.matcher(Files.readString(LANG.resolve(language + ".json")));
        while (matcher.find()) {
            words.put(matcher.group(1), matcher.group(2));
        }
        return words;
    }

    /** How many arguments the words need: the highest place they name. */
    private static int needs(String text) {
        var matcher = PLACE.matcher(text);
        int plain = 0;
        int highest = 0;
        while (matcher.find()) {
            highest = Math.max(highest, matcher.group(1) == null ? ++plain : Integer.parseInt(matcher.group(1)));
        }
        return highest;
    }

    private static List<Line> said() {
        var lines = new ArrayList<Line>();
        for (int size = 3; size <= 40; size += 3) {
            for (long seed = 1; seed <= 12; seed++) {
                int count = size;
                long salt = seed;
                var people = IntStream.range(0, count).mapToObj(n -> new Inhabitant(new InhabitantId(new UUID(salt * 7919 + n, n * 104729L)),
                        "P" + n, "Silva", List.of(), Optional.empty(), 0, Inhabitant.State.LIVING, 0, Optional.empty())).toList();
                var center = new Position((int) seed * 100, 64, size * 10);
                var context = new QuestContext(new VillageId(new UUID(seed, size)), people, 500, center, seed % 2 == 0 ? List.of()
                        : List.of(new Lead.Hideout(new Position(center.x() + 300, 64, center.z()), 300), new Lead.Raided(499),
                                new Lead.Sighted(20), new Lead.Hunger(2), new Lead.Neighbour("Vila Nova", new Position(0, 64, 0), 900),
                                new Lead.Tavern(center)));
                for (var source : Quests.SOURCES) {
                    for (var offer : source.offers(context, SimRandom.seeded(seed))) {
                        var plan = source.plan(offer, id -> "Ana");
                        lines.add(plan.title());
                        lines.add(plan.pitch());
                        plan.steps().forEach(step -> lines.addAll(List.of(step.hint(), step.hintAt(1), step.said())));
                        for (QuestPlan.Choice choice : plan.choices()) {
                            lines.addAll(List.of(choice.label(), choice.reply()));
                        }
                    }
                }
            }
        }
        return lines;
    }

    @Test
    void every_line_of_a_mission_has_words_in_both_languages_with_room_for_what_goes_in() throws IOException {
        var lines = said();
        for (var language : List.of("en_us", "pt_pt")) {
            var words = words(language);
            assertThat(lines).allSatisfy(line -> {
                assertThat(words).as(language + " words " + line.key()).containsKey(line.key());
                assertThat(needs(words.get(line.key()))).as(language + " " + line.key() + " takes no more than it is given")
                        .isLessThanOrEqualTo(line.args().size());
            });
        }
    }

    @Test
    void the_errands_words_beyond_their_lines_are_in_both_languages() throws IOException {
        var keys = new ArrayList<String>(List.of(Bringing.LACKING, "citymustgrow.quest.progress", "citymustgrow.quest.deed_done",
                "citymustgrow.quest_letter.name", "citymustgrow.quest_letter.from", "citymustgrow.map.quest.go"));
        for (var errand : com.devscafe.citymustgrow.core.quest.Errands.ALL) {
            keys.add("citymustgrow.map.kind.quest." + errand.id());
            keys.add("citymustgrow.chronicle." + com.devscafe.citymustgrow.core.quest.ErrandSource.CHRONICLE + errand.id());
        }
        List.of("hideout", "cache", "home", "neighbour").forEach(place -> keys.add("citymustgrow.quest.place." + place));
        for (var language : List.of("en_us", "pt_pt")) {
            assertThat(words(language)).as(language).containsKeys(keys.toArray(String[]::new));
        }
    }

    @Test
    void every_mission_line_the_languages_have_is_said_by_some_mission() throws IOException {
        Set<String> said = new TreeSet<>();
        said().forEach(line -> said.add(line.key()));
        for (var language : List.of("en_us", "pt_pt")) {
            var spoken = words(language).keySet().stream()
                    .filter(key -> Quests.SOURCES.stream().anyMatch(source -> key.startsWith("citymustgrow.quest." + source.id() + ".")))
                    .toList();
            assertThat(said).as(language).containsAll(spoken);
        }
    }
}
