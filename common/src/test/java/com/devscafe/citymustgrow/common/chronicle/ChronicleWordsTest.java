package com.devscafe.citymustgrow.common.chronicle;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.chronicle.Beat;
import com.devscafe.citymustgrow.core.chronicle.Beats;
import com.devscafe.citymustgrow.core.chronicle.DayComposer;
import com.devscafe.citymustgrow.core.chronicle.DayLedger;
import com.devscafe.citymustgrow.core.chronicle.Fallen;
import com.devscafe.citymustgrow.core.chronicle.Phrase;
import com.devscafe.citymustgrow.core.chronicle.Sky;
import com.devscafe.citymustgrow.core.chronicle.Tone;
import com.devscafe.citymustgrow.core.village.Chronicle;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.minecraft.util.GsonHelper;
import org.junit.jupiter.api.Test;

/**
 * Every wording the chronicle's prose can ask for is in both languages the mod ships, with room for
 * the facts it carries, and every day line the languages word is one the composer can ask for. The
 * composer is swept over every voice, sky, mood and fact.
 */
class ChronicleWordsTest {

    private static final Path LANG = Path.of("..", "client-common", "src", "main", "resources", "assets", "citymustgrow", "lang");
    /** {@code %s} or {@code %2$s}: a fact's place in a line. */
    private static final Pattern PLACE = Pattern.compile("%(?:(\\d+)\\$)?s");
    /** The lines for one of something counted ({@code fact.born.one.0}, {@code died.one.1}). */
    private static final Pattern ONE = Pattern.compile("^citymustgrow\\.day\\.(fact\\.[a-z_]+|died)\\.one\\.\\d+$");
    /** Day lines that are no beat: the heading and the count of foes. */
    private static final Set<String> NOT_BEATS = Set.of("citymustgrow.day.heading.one", "citymustgrow.day.heading.many",
            "citymustgrow.day.count");

    private static Map<String, String> lang(String locale) throws IOException {
        JsonObject json = GsonHelper.parse(Files.readString(LANG.resolve(locale + ".json")));
        var words = new TreeMap<String, String>();
        json.entrySet().forEach(entry -> words.put(entry.getKey(), entry.getValue().getAsString()));
        return words;
    }

    /** How many facts a line has places for. */
    private static int places(String line) {
        var matcher = PLACE.matcher(line);
        int places = 0;
        int sequential = 0;
        while (matcher.find()) {
            places = Math.max(places, matcher.group(1) == null ? ++sequential : Integer.parseInt(matcher.group(1)));
        }
        return places;
    }

    private static List<Phrase> sweep() {
        var days = new ArrayList<DayComposer.Day>();
        long d = 0;
        for (var tone : Tone.values()) {
            for (var sky : Sky.values()) {
                for (var fact : List.of("born", "level_up", "level_down", "settlers_arrived", "hard_times_begin",
                        "hard_times_end", "left_hard_times", "rationing_begins", "rationing_ends", "left_hungry", "emptied",
                        "merged", "crowned", "caravan_windfall", "chain_crafted", "colony_departs", "colony_founded", "died",
                        "realm_founded", "realm_complaints", "realm_famine", "realm_riot", "realm_revolt_crushed", "realm_revolt",
                        "quest_hideout", "quest_raid", "quest_hunt", "quest_famine", "quest_letter", "quest_tale")) {
                    for (long amount : List.of(1L, 3L)) {
                        for (long foes : List.of(1L, 4L, 12L)) {
                            for (var night : List.of(true, false)) {
                                var ledger = DayLedger.of(d).under(sky).sighted("minecraft:zombie", foes, night).repelled(foes / 2);
                                for (int i = 0; i < amount; i++) {
                                    ledger = ledger.fell(new Fallen("G" + i, true, "minecraft:zombie"))
                                            .fell(new Fallen("V" + i, false, Fallen.FALL));
                                }
                                days.add(new DayComposer.Day(d, Optional.of(ledger), List.of(new Chronicle.Entry(d, fact, amount * 5)), tone));
                                d++;
                                days.add(new DayComposer.Day(d, Optional.empty(), List.of(new Chronicle.Entry(d, fact, amount)), tone));
                                d++;
                                days.add(new DayComposer.Day(d, Optional.of(DayLedger.of(d).under(sky).sighted("minecraft:zombie", foes, night)),
                                        List.of(new Chronicle.Entry(d, fact, amount)), tone));
                                d++;
                                days.add(new DayComposer.Day(d, Optional.of(DayLedger.of(d).under(sky)), List.of(), tone));
                                d += 2;
                            }
                        }
                    }
                }
            }
        }
        return DayComposer.compose(7, days).stream().flatMap(page -> page.phrases().stream()).toList();
    }

    @Test
    void every_wording_the_prose_asks_for_is_in_both_languages_with_room_for_its_facts() throws IOException {
        var phrases = sweep();
        for (var locale : List.of("en_us", "pt_pt")) {
            var words = lang(locale);
            for (var phrase : phrases) {
                assertThat(words).as(locale).containsKey(phrase.key());
                // A line for one may leave the count unsaid; every other line words every fact it is given.
                int expected = ONE.matcher(phrase.key()).find() ? Math.min(places(words.get(phrase.key())), phrase.args().size())
                        : phrase.args().size();
                assertThat(places(words.get(phrase.key()))).as(locale + " " + phrase.key()).isEqualTo(expected);
            }
        }
        var asked = phrases.stream().map(Phrase::key).collect(Collectors.toSet());
        assertThat(asked).as("the sweep reaches every wording").containsAll(Beats.keys());
    }

    @Test
    void every_day_line_of_the_languages_is_a_beats_wording() throws IOException {
        var beats = Set.copyOf(Beats.keys());
        for (var locale : List.of("en_us", "pt_pt")) {
            var dayLines = lang(locale).keySet().stream().filter(key -> key.startsWith(Beat.PREFIX))
                    .filter(key -> !NOT_BEATS.contains(key)).collect(Collectors.toSet());
            assertThat(dayLines).as(locale).isEqualTo(beats);
        }
    }

    @Test
    void the_words_round_a_fact_are_there_in_both_languages() throws IOException {
        var keys = new ArrayList<>(NOT_BEATS);
        keys.addAll(List.of("citymustgrow.list.two", "citymustgrow.list.last", "citymustgrow.list.more"));
        for (var cause : List.of("foe", Fallen.FALL, Fallen.WATER, Fallen.FIRE, Fallen.HUNGER, Fallen.MISFORTUNE)) {
            keys.add("citymustgrow.cause." + cause);
        }
        for (var foe : List.of("zombie", "skeleton", "spider", "creeper", "witch", "pillager", "drowned", "husk", "bandit")) {
            keys.add("citymustgrow.foe." + foe + ".one");
            keys.add("citymustgrow.foe." + foe + ".many");
        }
        for (var locale : List.of("en_us", "pt_pt")) {
            assertThat(lang(locale)).as(locale).containsKeys(keys.toArray(String[]::new));
        }
        assertThat(lang("en_us").keySet().stream().filter(key -> key.startsWith("citymustgrow.foe.")))
                .isEqualTo(lang("pt_pt").keySet().stream().filter(key -> key.startsWith("citymustgrow.foe.")).toList());
    }

    @Test
    void the_book_tells_a_villages_seen_days_and_its_written_ones_in_the_voice_of_each_day() {
        var village = Village.found(new VillageId(new UUID(0, 9)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "Teste", 1L, 0L);
        village.growPopulation(6);
        village.life().chronicle().record(3, "level_down", 1);
        village.life().chronicle().record(5, "born", 1);
        var seen = List.of(DayLedger.of(3).under(Sky.RAIN).faring("declining", 6), DayLedger.of(4).under(Sky.CLEAR));

        var pages = ChronicleBook.pages(seen, village, "flourishing");

        assertThat(pages).extracting(page -> page.from()).containsExactly(3L, 4L, 5L);
        assertThat(pages).extracting(page -> page.tone()).containsExactly("struggling", "thriving", "thriving");
        assertThat(pages.getFirst().phrases().getFirst().key()).startsWith("citymustgrow.day.sky.rain.bad.");
        assertThat(pages.get(2).phrases().getFirst().key()).startsWith("citymustgrow.day.open.good.");
        assertThat(pages.getFirst().phrases().get(1).args()).extracting(arg -> arg.numbers().getFirst()).containsExactly(2L, 1L);
        assertThat(ChronicleBook.pages(seen, village, "flourishing")).isEqualTo(pages);
    }

    @Test
    void the_book_sends_only_the_latest_pages() {
        var village = Village.found(new VillageId(new UUID(0, 10)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "Teste", 1L, 0L);
        var seen = new ArrayList<DayLedger>();
        for (long day = 0; day < 200; day += 2) {
            seen.add(DayLedger.of(day).under(Sky.CLEAR).sighted("minecraft:zombie", 1, false));
        }

        var pages = ChronicleBook.pages(seen, village, "stable");

        assertThat(pages).hasSize(com.devscafe.citymustgrow.protocol.ChroniclePage.MAX_PAGES);
        assertThat(pages.getLast().from()).isEqualTo(198);
        assertThat(pages.getFirst().tone()).isEqualTo("abandoned");
    }
}
