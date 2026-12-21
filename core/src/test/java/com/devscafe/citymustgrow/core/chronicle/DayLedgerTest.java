package com.devscafe.citymustgrow.core.chronicle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.core.village.Chronicle;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class DayLedgerTest {

    @Test
    void a_day_is_remembered_by_its_worst_sky_and_a_day_no_one_saw_has_none() {
        var day = DayLedger.of(4);

        assertThat(day.seen()).isFalse();
        assertThat(day.under(Sky.RAIN).under(Sky.CLEAR).sky()).isEqualTo(Sky.RAIN);
        assertThat(day.under(Sky.THUNDER).under(Sky.RAIN).sky()).isEqualTo(Sky.THUNDER);
        assertThat(day.under(Sky.CLEAR).seen()).isTrue();
    }

    @Test
    void foes_add_up_by_kind_and_a_night_sighting_makes_it_a_night_attack() {
        var day = DayLedger.of(1).sighted("minecraft:zombie", 2, false).sighted("minecraft:zombie", 3, true)
                .sighted("minecraft:spider", 0, true);

        assertThat(day.foes()).containsExactlyInAnyOrderEntriesOf(java.util.Map.of("minecraft:zombie", 5L));
        assertThat(day.night()).isTrue();
        assertThat(day.foeCount()).isEqualTo(5);
        assertThat(DayLedger.of(1).sighted("minecraft:zombie", 1, false).night()).isFalse();
    }

    @Test
    void a_day_keeps_at_most_so_many_foe_kinds_and_fallen() {
        var day = DayLedger.of(1);
        for (int i = 0; i < DayLedger.MAX_FOE_KINDS + 3; i++) {
            day = day.sighted("x:foe" + i, 1, false);
        }
        for (int i = 0; i < DayLedger.MAX_FALLEN + 3; i++) {
            day = day.fell(new Fallen("P" + i, false, ""));
        }

        assertThat(day.foes()).hasSize(DayLedger.MAX_FOE_KINDS);
        assertThat(day.sighted("x:foe0", 1, false).foes().get("x:foe0")).isEqualTo(2);
        assertThat(day.fallen()).hasSize(DayLedger.MAX_FALLEN);
        assertThat(day.fallen().getFirst().cause()).isEqualTo(Fallen.MISFORTUNE);
    }

    @Test
    void repelled_foes_add_up_and_the_last_look_says_how_the_village_fared() {
        var day = DayLedger.of(1).repelled(2).repelled(0).repelled(3).faring("declining", 7).faring("flourishing", 9);

        assertThat(day.repelled()).isEqualTo(5);
        assertThat(day.condition()).isEqualTo("flourishing");
        assertThat(day.population()).isEqualTo(9);
    }

    @Test
    void a_fallen_killed_by_a_foe_names_it_by_its_id() {
        assertThat(new Fallen("A", true, "minecraft:zombie").byFoe()).isTrue();
        assertThat(new Fallen("A", true, Fallen.FIRE).byFoe()).isFalse();
        assertThat(new Fallen("A", true, null).cause()).isEqualTo(Fallen.MISFORTUNE);
    }

    @Test
    void the_ledgers_keep_the_last_days_only() {
        var ledgers = new DayLedgers();
        IntStream.range(0, DayLedgers.DAYS_KEPT + 5).forEach(day -> ledgers.note(day, ledger -> ledger.under(Sky.RAIN)));
        ledgers.note(DayLedgers.DAYS_KEPT + 4, ledger -> ledger.repelled(1));

        assertThat(ledgers.days()).hasSize(DayLedgers.DAYS_KEPT);
        assertThat(ledgers.days().getFirst().day()).isEqualTo(5);
        assertThat(ledgers.of(DayLedgers.DAYS_KEPT + 4).orElseThrow().repelled()).isEqualTo(1);
        assertThat(ledgers.of(0)).isEmpty();

        var restored = new DayLedgers();
        restored.restore(ledgers.days());
        assertThat(restored.days()).isEqualTo(ledgers.days());
        var many = IntStream.range(0, DayLedgers.DAYS_KEPT * 2).mapToObj(DayLedger::of).toList();
        restored.restore(many);
        assertThat(restored.days()).hasSize(DayLedgers.DAYS_KEPT);
    }

    @Test
    void the_voice_follows_the_villages_condition_and_nobody_left_is_abandoned() {
        assertThat(Tone.of("flourishing", 30)).isEqualTo(Tone.THRIVING);
        assertThat(Tone.of("stable", 30)).isEqualTo(Tone.STEADY);
        assertThat(Tone.of("declining", 30)).isEqualTo(Tone.STRUGGLING);
        assertThat(Tone.of("in_crisis", 30)).isEqualTo(Tone.STRUGGLING);
        assertThat(Tone.of("diminished", 30)).isEqualTo(Tone.STRUGGLING);
        assertThat(Tone.of("", 30)).isEqualTo(Tone.STEADY);
        assertThat(Tone.of("flourishing", 0)).isEqualTo(Tone.ABANDONED);
    }

    @Test
    void the_mood_weighs_the_days_facts_and_a_strong_or_deadly_night_is_terrible() {
        var quiet = DayLedger.of(1);
        assertThat(Mood.of(quiet, List.of())).isEqualTo(Mood.CALM);
        assertThat(Mood.of(quiet, List.of(new Chronicle.Entry(1, "born", 1)))).isEqualTo(Mood.GOOD);
        assertThat(Mood.of(quiet, List.of(new Chronicle.Entry(1, "level_down", 2)))).isEqualTo(Mood.BAD);
        assertThat(Mood.of(quiet, List.of(new Chronicle.Entry(1, "born", 1), new Chronicle.Entry(1, "left_hungry", 1))))
                .isEqualTo(Mood.BAD);
        assertThat(Mood.of(quiet.sighted("minecraft:zombie", 2, true), List.of())).isEqualTo(Mood.CALM);
        assertThat(Mood.of(quiet.sighted("minecraft:zombie", Mood.NIGHT_FOES, true), List.of())).isEqualTo(Mood.NIGHT);
        assertThat(Mood.of(quiet.sighted("minecraft:zombie", Mood.NIGHT_FOES, false), List.of())).isEqualTo(Mood.BAD);
        assertThat(Mood.of(quiet.sighted("minecraft:zombie", 1, true).fell(new Fallen("A", false, "")), List.of()))
                .isEqualTo(Mood.NIGHT);
        assertThat(Mood.of(quiet.fell(new Fallen("A", false, "")), List.of(new Chronicle.Entry(1, "born", 1))))
                .isEqualTo(Mood.BAD);
        assertThat(Mood.NIGHT.closing()).isEqualTo(Mood.BAD);
        assertThat(Mood.GOOD.closing()).isEqualTo(Mood.GOOD);
    }

    @Test
    void names_beyond_the_most_listed_are_counted() {
        var names = IntStream.range(0, Arg.MAX_NAMES + 2).mapToObj(i -> "P" + i).toList();

        var arg = Arg.names(names);

        assertThat(arg.words()).hasSize(Arg.MAX_NAMES);
        assertThat(arg.numbers()).containsExactly(2L);
        assertThat(Arg.names(List.of("A")).numbers()).containsExactly(0L);
    }

    @Test
    void a_beat_needs_a_wording() {
        assertThatThrownBy(() -> new Beat("x", 0)).isInstanceOf(IllegalArgumentException.class);
        assertThat(new Beat("x.y", 2).key(1)).isEqualTo("citymustgrow.day.x.y.1");
    }
}
