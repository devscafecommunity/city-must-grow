package com.devscafe.citymustgrow.common.social;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.social.Ambient;
import com.devscafe.citymustgrow.core.social.Band;
import com.devscafe.citymustgrow.core.social.Conversation;
import com.devscafe.citymustgrow.core.social.Conversation.Facts;
import com.devscafe.citymustgrow.core.social.Conversation.Need;
import com.devscafe.citymustgrow.core.social.Conversation.Rumour;
import com.devscafe.citymustgrow.core.social.Conversation.Topic;
import com.devscafe.citymustgrow.core.social.Favour;
import com.devscafe.citymustgrow.core.social.Line;
import com.devscafe.citymustgrow.core.social.Mood;
import com.devscafe.citymustgrow.core.social.Relation;
import com.devscafe.citymustgrow.core.village.Chronicle;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Every line the village's people can say has words in both languages the mod ships (pt_pt and
 * en_us), and every line the languages word is said by someone: the conversation, the gifts, the
 * greetings and the talk overheard are swept over many people, days, relations, families and
 * moods. The greetings and the talk overheard are worded on the server, where a missing key would
 * show as the key itself.
 */
class DialogueWordsTest {

    private static final Path LANG = Path.of("..", "client-common", "src", "main", "resources", "assets", "citymustgrow", "lang");
    private static final Pattern KEY = Pattern.compile("^\\s*\"([^\"]+)\"\\s*:", Pattern.MULTILINE);
    private static final List<ResourceId> TRADES = List.of("farmer", "fisherman", "shepherd", "fletcher", "librarian",
            "cartographer", "cleric", "armorer", "weaponsmith", "toolsmith", "butcher", "leatherworker", "mason").stream()
            .map(path -> ResourceId.of("minecraft", path)).toList();
    private static final List<ResourceId> OFFICES = List.of("guard", "archer", "heavy_guard", "spotter", "cleric", "builder",
            "woodcutter", "farmer", "miner", "caravaneer", "settler").stream().map(path -> ResourceId.of("citymustgrow", path)).toList();
    private static final ResourceId PLANKS = ResourceId.parse("minecraft:oak_planks");

    private static Set<String> keys(String language) throws IOException {
        var keys = new TreeSet<String>();
        var matcher = KEY.matcher(Files.readString(LANG.resolve(language + ".json")));
        while (matcher.find()) {
            keys.add(matcher.group(1));
        }
        return keys;
    }

    private static Optional<ResourceId> job(int person) {
        return switch (person % 3) {
            case 0 -> Optional.empty();
            case 1 -> Optional.of(TRADES.get(person % TRADES.size()));
            default -> Optional.of(OFFICES.get(person % OFFICES.size()));
        };
    }

    private static Facts facts(int person, long day, int shape) {
        var news = shape == 0 ? List.of(new Chronicle.Entry(day, "born", 2)) : List.<Chronicle.Entry>of();
        var rumours = shape == 2 ? List.of(new Rumour("Vila Nova", 3, false), new Rumour("Sé", 6, true)) : List.<Rumour>of();
        return new Facts("Ribeira", job(person), person % 3 == 2, 1 + (int) ((person + day) % 5), shape == 3 && person % 2 == 0,
                shape % 2 == 0 && person % 2 == 0 ? Optional.of("Ana") : Optional.empty(), shape == 2 ? 2 : 0,
                shape == 1 ? List.of("Rui & Eva") : List.of(), news, rumours, shape, shape == 1 ? 1 : 0, (shape * 30 + person * 7) % 100,
                shape == 2 && person % 4 == 0,
                shape == 3 ? Optional.of(ResourceId.parse("citymustgrow:well")) : Optional.empty(),
                shape == 0 ? Optional.of(new Need(PLANKS, 9)) : Optional.empty());
    }

    /** Everything said over the sweep. */
    private static Set<Line> said() {
        var said = new ArrayList<Line>();
        for (int person = 0; person < 60; person++) {
            var id = new InhabitantId(new UUID(person * 1_000_003L, person * 7_919L));
            for (long day = 0; day < 12; day++) {
                for (int value : new int[] {-80, -20, 0, 20, 50, 90}) {
                    var relation = new Relation(value, -1, -1, 0);
                    for (int shape = 0; shape < 4; shape++) {
                        var open = shape == 1 ? Optional.of(new Favour(PLANKS, 9, 2, day)) : Optional.<Favour>empty();
                        for (var topic : Topic.values()) {
                            said.add(Conversation.answer(id, relation, topic, facts(person, day, shape), open, day).line());
                        }
                    }
                }
                for (var how : Conversation.Gift.values()) {
                    said.add(Conversation.gift(id, how, how == Conversation.Gift.NOTHING ? Optional.empty() : Optional.of(PLANKS), day));
                }
                said.add(Conversation.favourThanks(id, 3, PLANKS, day));
                said.add(Conversation.favourDone(id, day));
                for (var band : Band.values()) {
                    for (var time : Ambient.Time.values()) {
                        for (var mood : Mood.values()) {
                            said.add(Ambient.greeting(id, band, time, mood, "Steve", day));
                        }
                    }
                }
                for (var kin : Ambient.Kin.values()) {
                    for (var mood : Mood.values()) {
                        for (var band : new Band[] {Band.HOSTILE, Band.NEUTRAL, Band.FRIEND}) {
                            for (long moment = 0; moment < 3; moment++) {
                                var scene = new Ambient.Scene(new Ambient.Voice(id, "Ana", job(person)),
                                        new Ambient.Voice(new InhabitantId(new UUID(day, person)), "Rui", Optional.empty()), kin, band,
                                        "Steve", List.of(new Chronicle.Entry(4, "born", 1)), mood,
                                        day % 2 == 0 ? Optional.of(ResourceId.parse("citymustgrow:market")) : Optional.empty(),
                                        Ambient.Time.values()[(int) ((day + moment) % 4)], 5, moment + 3 * day);
                                said.addAll(Ambient.exchange(scene));
                            }
                        }
                    }
                }
            }
        }
        return new LinkedHashSet<>(said);
    }

    @Test
    void every_line_said_has_words_in_portuguese_and_english() throws IOException {
        var portuguese = keys("pt_pt");
        var english = keys("en_us");
        var missing = new TreeSet<String>();
        for (var line : said()) {
            for (var words : List.of(portuguese, english)) {
                if (!words.contains(line.key())) {
                    missing.add(line.key());
                }
                if (!line.fallback().isEmpty() && !words.contains(line.fallback())) {
                    missing.add(line.fallback());
                }
            }
        }
        assertThat(missing).as("lines with no words").isEmpty();
    }

    @Test
    void every_dialogue_line_the_languages_word_is_said_by_someone() throws IOException {
        var spoken = new TreeSet<String>();
        for (var line : said()) {
            spoken.add(line.key());
            if (!line.fallback().isEmpty()) {
                spoken.add(line.fallback());
            }
        }
        var unsaid = keys("pt_pt").stream()
                .filter(key -> key.startsWith("citymustgrow.talk.") || key.startsWith("citymustgrow.gossip.")
                        || key.startsWith("citymustgrow.greet.") && !key.equals("citymustgrow.greet.said"))
                .filter(key -> !spoken.contains(key)).toList();
        assertThat(unsaid).as("words nobody says").isEmpty();
    }

    @Test
    void the_same_line_is_worded_with_as_many_arguments_in_both_languages() throws IOException {
        var portuguese = Files.readString(LANG.resolve("pt_pt.json"));
        var english = Files.readString(LANG.resolve("en_us.json"));
        for (var key : keys("pt_pt")) {
            if (key.startsWith("citymustgrow.talk.") || key.startsWith("citymustgrow.gossip.") || key.startsWith("citymustgrow.greet.")) {
                assertThat(arguments(english, key)).as(key).isEqualTo(arguments(portuguese, key));
            }
        }
    }

    /** The highest argument a line's words take ({@code %s} counted in order, {@code %n$s} by number). */
    private static int arguments(String file, String key) {
        var matcher = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(file);
        assertThat(matcher.find()).as(key).isTrue();
        var words = matcher.group(1);
        int sequential = 0;
        int highest = 0;
        var argument = Pattern.compile("%(?:(\\d+)\\$)?s").matcher(words);
        while (argument.find()) {
            highest = Math.max(highest, argument.group(1) == null ? ++sequential : Integer.parseInt(argument.group(1)));
        }
        return highest;
    }
}
