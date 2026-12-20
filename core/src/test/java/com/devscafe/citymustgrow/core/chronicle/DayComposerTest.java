package com.devscafe.citymustgrow.core.chronicle;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Chronicle;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class DayComposerTest {

    private static final long SEED = 42;

    private static DayComposer.Day day(long day, DayLedger ledger, Tone tone, Chronicle.Entry... entries) {
        return new DayComposer.Day(day, Optional.of(ledger), List.of(entries), tone);
    }

    private static DayComposer.Day unseen(long day, Tone tone, Chronicle.Entry... entries) {
        return new DayComposer.Day(day, Optional.empty(), List.of(entries), tone);
    }

    private static Chronicle.Entry entry(long day, String key, long amount) {
        return new Chronicle.Entry(day, key, amount);
    }

    /** A phrase's key without its wording number: {@code citymustgrow.day.sky.clear.night}. */
    private static String beat(Phrase phrase) {
        var key = phrase.key();
        return key.startsWith(Beat.PREFIX) ? key.substring(Beat.PREFIX.length(), key.lastIndexOf('.')) : key;
    }

    private static List<String> beats(Page page) {
        return page.phrases().stream().map(DayComposerTest::beat).toList();
    }

    private static DayLedger nightOfHorrors(long day) {
        return DayLedger.of(day).under(Sky.CLEAR)
                .sighted("minecraft:zombie", 9, true).sighted("minecraft:skeleton", 3, true).repelled(5)
                .fell(new Fallen("Rui Lobo", true, "minecraft:zombie"))
                .fell(new Fallen("Ana Lobo", true, "minecraft:zombie"))
                .fell(new Fallen("Tomé Sá", false, "minecraft:skeleton"))
                .faring("stable", 20);
    }

    @Test
    void a_sunny_day_with_a_terrible_night_tells_the_horde_and_names_who_fell_guards_first() {
        var pages = DayComposer.compose(SEED, List.of(day(22, nightOfHorrors(22), Tone.STEADY, entry(22, "died", 3))));

        assertThat(pages).hasSize(1);
        var page = pages.getFirst();
        assertThat(page.from()).isEqualTo(22);
        assertThat(beats(page)).containsExactly("sky.clear.night", "attack.night.horde", "repelled",
                "fallen.guard.many", "fallen.villager.one", "close.steady.bad");
        var phrases = page.phrases();
        assertThat(phrases.get(1).args()).containsExactly(new Arg(Arg.Kind.FOES,
                List.of("minecraft:skeleton", "minecraft:zombie"), List.of(3L, 9L)));
        assertThat(phrases.get(2).args()).containsExactly(Arg.number(5));
        assertThat(phrases.get(3).args()).containsExactly(Arg.names(List.of("Rui Lobo", "Ana Lobo")),
                Arg.cause("minecraft:zombie"));
        assertThat(phrases.get(4).args()).containsExactly(Arg.names(List.of("Tomé Sá")), Arg.cause("minecraft:skeleton"));
    }

    @Test
    void the_fallen_are_told_one_phrase_per_way_they_died() {
        var ledger = DayLedger.of(3).under(Sky.RAIN)
                .fell(new Fallen("A", false, Fallen.WATER)).fell(new Fallen("B", false, "minecraft:spider"))
                .fell(new Fallen("C", false, Fallen.WATER));

        var page = DayComposer.compose(SEED, List.of(day(3, ledger, Tone.STEADY))).getFirst();

        assertThat(page.phrases()).filteredOn(phrase -> beat(phrase).startsWith("fallen."))
                .extracting(Phrase::args)
                .containsExactly(List.of(Arg.names(List.of("A", "C")), Arg.cause(Fallen.WATER)),
                        List.of(Arg.names(List.of("B")), Arg.cause("minecraft:spider")));
        assertThat(beats(page)).contains("fallen.villager.many", "fallen.villager.one").startsWith("sky.rain.bad");
    }

    @Test
    void deaths_the_census_counted_beyond_those_named_are_told_as_unseen() {
        var ledger = DayLedger.of(5).under(Sky.CLEAR).fell(new Fallen("Rui", false, Fallen.FALL));

        var many = DayComposer.compose(SEED, List.of(day(5, ledger, Tone.STEADY, entry(5, "died", 2), entry(5, "died", 1))));
        var one = DayComposer.compose(SEED, List.of(day(5, ledger, Tone.STEADY, entry(5, "died", 2))));
        var none = DayComposer.compose(SEED, List.of(day(5, ledger, Tone.STEADY, entry(5, "died", 1))));

        assertThat(many.getFirst().phrases()).filteredOn(phrase -> beat(phrase).equals("died.many"))
                .extracting(Phrase::args).containsExactly(List.of(Arg.number(2)));
        assertThat(beats(one.getFirst())).contains("died.one");
        assertThat(beats(none.getFirst())).noneMatch(beat -> beat.startsWith("died."));
    }

    @Test
    void a_fall_in_level_names_the_level_lost_and_the_one_fallen_to_in_a_weary_voice() {
        var ledger = DayLedger.of(23).under(Sky.CLEAR).faring("declining", 9);

        var page = DayComposer.compose(SEED, List.of(day(23, ledger, Tone.STRUGGLING, entry(23, "level_down", 3)))).getFirst();

        assertThat(beats(page)).containsExactly("sky.clear.bad", "fact.level_down", "close.struggling.bad");
        assertThat(page.phrases().get(1).args()).containsExactly(Arg.level(4), Arg.level(3));
        assertThat(page.tone()).isEqualTo(Tone.STRUGGLING);
    }

    @Test
    void counted_facts_read_apart_for_one_and_many_and_add_up_within_a_day() {
        var one = DayComposer.compose(SEED, List.of(unseen(1, Tone.THRIVING, entry(1, "born", 1)))).getFirst();
        var two = DayComposer.compose(SEED, List.of(unseen(1, Tone.THRIVING, entry(1, "born", 1), entry(1, "born", 1)))).getFirst();

        assertThat(beats(one)).containsExactly("open.good", "fact.born.one", "close.thriving.good");
        assertThat(beats(two)).contains("fact.born.many");
        assertThat(two.phrases().get(1).args()).containsExactly(Arg.number(2));
    }

    @Test
    void two_levels_reached_in_a_day_tell_the_later_one() {
        var page = DayComposer.compose(SEED, List.of(unseen(1, Tone.STEADY, entry(1, "level_up", 2), entry(1, "level_up", 3))))
                .getFirst();

        assertThat(page.phrases().get(1).args()).containsExactly(Arg.level(3));
    }

    @Test
    void an_entry_with_no_prose_is_told_by_its_own_chronicle_line() {
        var page = DayComposer.compose(SEED, List.of(unseen(7, Tone.STEADY, entry(7, "cleric_lacks_x", 2)))).getFirst();

        assertThat(page.phrases().get(1)).isEqualTo(Phrase.of("citymustgrow.chronicle.cleric_lacks_x", Arg.number(2)));
        assertThat(beats(page)).first().isEqualTo("open.calm");
    }

    @Test
    void quiet_days_that_follow_each_other_fold_into_one_page_until_something_happens_or_the_voice_changes() {
        var days = new ArrayList<DayComposer.Day>();
        LongStream.rangeClosed(24, 26).forEach(d -> days.add(day(d, DayLedger.of(d).under(Sky.CLEAR), Tone.STEADY)));
        days.add(day(27, DayLedger.of(27).under(Sky.RAIN), Tone.STRUGGLING));
        days.add(day(29, DayLedger.of(29).under(Sky.RAIN), Tone.STRUGGLING));
        days.add(unseen(30, Tone.STRUGGLING, entry(30, "born", 1)));
        days.add(day(31, DayLedger.of(31), Tone.STRUGGLING));

        var pages = DayComposer.compose(SEED, days);

        assertThat(pages).extracting(Page::from, Page::to).containsExactly(
                org.assertj.core.groups.Tuple.tuple(24L, 26L), org.assertj.core.groups.Tuple.tuple(27L, 27L),
                org.assertj.core.groups.Tuple.tuple(29L, 29L), org.assertj.core.groups.Tuple.tuple(30L, 30L),
                org.assertj.core.groups.Tuple.tuple(31L, 31L));
        assertThat(beats(pages.getFirst())).containsExactly("quiet.steady");
        assertThat(pages.getFirst().folded()).isTrue();
        assertThat(beats(pages.get(1))).containsExactly("quiet.struggling");
        assertThat(pages.get(3).folded()).isFalse();
    }

    @Test
    void an_abandoned_village_is_told_in_its_own_voice() {
        var ledger = DayLedger.of(40).under(Sky.THUNDER).faring("declining", 0);

        var page = DayComposer.compose(SEED, List.of(day(40, ledger, Tone.ABANDONED, entry(40, "emptied", 0)))).getFirst();

        assertThat(beats(page)).containsExactly("sky.thunder.empty", "fact.emptied", "close.abandoned.bad");
    }

    @Test
    void no_beat_reads_the_same_two_days_running() {
        var days = LongStream.range(0, 300)
                .mapToObj(d -> day(d, nightOfHorrors(d), Tone.STEADY, entry(d, "born", 1)))
                .toList();

        var pages = DayComposer.compose(SEED, days);

        assertThat(pages).hasSize(300);
        for (int i = 1; i < pages.size(); i++) {
            var yesterday = byBeat(pages.get(i - 1));
            byBeat(pages.get(i)).forEach((beat, key) -> assertThat(key).as(beat).isNotEqualTo(yesterday.get(beat)));
        }
        // And every wording of a beat is used, not just two of them.
        assertThat(pages.stream().map(page -> page.phrases().getFirst().key()).distinct()).hasSize(3);
    }

    @Test
    void quiet_pages_do_not_repeat_their_wording_either() {
        var days = new ArrayList<DayComposer.Day>();
        for (long d = 0; d < 200; d += 2) {
            days.add(day(d, DayLedger.of(d).under(Sky.CLEAR), Tone.THRIVING));
        }

        var pages = DayComposer.compose(SEED, days);

        assertThat(pages).hasSize(100);
        for (int i = 1; i < pages.size(); i++) {
            assertThat(pages.get(i).phrases()).isNotEqualTo(pages.get(i - 1).phrases());
        }
    }

    private static Map<String, String> byBeat(Page page) {
        var keys = new TreeMap<String, String>();
        page.phrases().forEach(phrase -> keys.put(beat(phrase), phrase.key()));
        return keys;
    }

    @Test
    void the_same_days_always_read_the_same_and_another_village_reads_otherwise() {
        var days = LongStream.range(0, 30).mapToObj(d -> day(d, nightOfHorrors(d), Tone.STEADY)).toList();

        assertThat(DayComposer.compose(SEED, days)).isEqualTo(DayComposer.compose(SEED, days));
        assertThat(DayComposer.compose(SEED + 1, days)).isNotEqualTo(DayComposer.compose(SEED, days));
    }

    @Test
    void every_key_a_page_can_have_is_a_beat_of_the_table() {
        var keys = java.util.Set.copyOf(Beats.keys());
        var days = new ArrayList<DayComposer.Day>();
        long d = 0;
        for (var tone : Tone.values()) {
            for (var sky : Sky.values()) {
                for (var key : Beats.FACTS.keySet()) {
                    days.add(day(d, nightOfHorrors(d).under(sky), tone, entry(d, key, 1), entry(d, "died", 9)));
                    d++;
                    days.add(unseen(d, tone, entry(d, key, 4)));
                    d++;
                }
            }
        }

        var used = DayComposer.compose(SEED, days).stream().flatMap(page -> page.phrases().stream()).map(Phrase::key)
                .collect(java.util.stream.Collectors.toSet());

        assertThat(keys).containsAll(used);
    }

    @Test
    void the_table_has_every_combination_of_voice_mood_and_sky() {
        var ids = Beats.all().stream().map(Beat::id).toList();

        assertThat(ids).contains("sky.clear.night", "sky.thunder.good", "sky.rain.empty", "open.empty",
                "close.abandoned.good", "close.thriving.calm", "quiet.abandoned", "attack.day.few", "attack.night.band",
                "fallen.guard.one", "fallen.villager.many", "died.many", "fact.born.one", "fact.level_down");
        assertThat(ids).doesNotContain("close.steady.night", "open.night").doesNotHaveDuplicates();
        assertThat(Beats.keys()).contains("citymustgrow.day.sky.clear.calm.2").doesNotContain("citymustgrow.day.sky.rain.calm.2");
    }
}
