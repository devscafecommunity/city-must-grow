package com.devscafe.citymustgrow.core.apprentice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.core.apprentice.Apprenticeships.Report;
import com.devscafe.citymustgrow.core.apprentice.Apprenticeships.Verdict;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ApprenticeshipsTest {

    private static Goal goal(String id, String step, int count, boolean ordered) {
        return new Goal(id, CraftEvent.FORGE, Map.of("step", step), Map.of(), Map.of(), count, ordered);
    }

    private static Chapter chapter(String id, Rank grants, Goal... goals) {
        return new Chapter(id, List.of(goals), List.of(), "", List.of(), Optional.empty(), Chapter.Reward.NONE, grants, 0, "");
    }

    private static final Chapter ORDER = new Chapter("order", List.of(goal("spears", "deliver", 2, false)), List.of(), "",
            List.of(), Optional.of(new Chapter.Choice(List.of(new Chapter.Option("garrison", Map.of("honesty", 4), 0, 4),
                    new Chapter.Option("traveller", Map.of("honesty", -6), 12, -4)))), new Chapter.Reward(6, Map.of(), 0),
            Rank.NONE, 6, "");
    private static final Chapter TRAVEL = new Chapter("travel", List.of(goal("letter", "talk", 1, false)),
            List.of(goal("steel", "collect", 1, false)), Chapter.OTHER_MASTER, List.of(), Optional.empty(), Chapter.Reward.NONE,
            Rank.NONE, 0, "");
    private static final Chapter HEAT = new Chapter("heat", List.of(goal("take", "take", 1, false)), List.of(), "",
            List.of(goal("burnt", "burnt", 1, false)), Optional.empty(), Chapter.Reward.NONE, Rank.NONE, 0, "");
    private static final Craft SMITH = new Craft("smith", "minecraft:weaponsmith", "man_at_forge", List.of(
            chapter("fire", Rank.NONE, goal("stoke", "stoke", 2, false), goal("light", "light", 1, true)),
            HEAT,
            chapter("spear", Rank.JOURNEYMAN, goal("assemble", "assemble", 1, false)),
            TRAVEL,
            ORDER,
            chapter("masterpiece", Rank.MASTER, goal("sword", "judge", 1, false))), 0, 3, 10);
    private static final Craft BAKER = new Craft("baker", "citymustgrow:baker", "", List.of(
            chapter("loaf", Rank.MASTER, goal("bake", "bake", 1, false))), 0, 3, 0);

    private static CraftEvent step(String step) {
        return CraftEvent.of(CraftEvent.FORGE).with("step", step);
    }

    private static Ledger taken() {
        return Apprenticeships.ask(Ledger.EMPTY, SMITH, "master", "village", 10, 0, false).ledger();
    }

    private static Ledger did(Ledger ledger, String... steps) {
        for (var each : steps) {
            ledger = Apprenticeships.record(ledger, SMITH, step(each)).ledger();
        }
        return ledger;
    }

    private static Ledger next(Ledger ledger, long day) {
        var reported = Apprenticeships.report(ledger, SMITH, day, "garrison");
        assertThat(reported.report()).isIn(Report.NEXT, Report.MASTERED);
        return reported.ledger();
    }

    /** A ledger taken through the whole path. */
    private static Ledger master() {
        var ledger = next(did(taken(), "stoke", "stoke", "light"), 11);
        ledger = next(did(ledger, "take"), 12);
        ledger = next(did(ledger, "assemble"), 13);
        ledger = next(did(ledger, "talk"), 14);
        ledger = next(did(ledger, "deliver", "deliver"), 15);
        return next(did(ledger, "judge"), 16);
    }

    @Test
    void a_master_takes_on_someone_free_and_well_thought_of() {
        var answer = Apprenticeships.ask(Ledger.EMPTY, SMITH, "master", "village", 10, 0, false);

        assertThat(answer.verdict()).isEqualTo(Verdict.TAKEN_ON);
        assertThat(answer.line()).isEqualTo("citymustgrow.apprentice.smith.taken_on");
        assertThat(answer.ledger().rank("smith")).isEqualTo(Rank.APPRENTICE);
        assertThat(answer.ledger().current().orElseThrow().chapter()).isZero();
        assertThat(Apprenticeships.ask(Ledger.EMPTY, SMITH, "master", "village", 10, -1, false).verdict()).isEqualTo(Verdict.UNWELCOME);
        assertThat(Apprenticeships.ask(answer.ledger(), SMITH, "master", "village", 11, 0, false).verdict()).isEqualTo(Verdict.YOURS);
    }

    @Test
    void nobody_is_the_apprentice_of_two_crafts_at_once() {
        var bound = Apprenticeships.ask(taken(), BAKER, "baker", "village", 11, 50, false);

        assertThat(bound.verdict()).isEqualTo(Verdict.BOUND);
        assertThat(bound.line()).isEqualTo("citymustgrow.apprentice.baker.refuse.bound");
        assertThat(bound.ledger()).isEqualTo(taken());
    }

    @Test
    void another_craft_is_begun_only_with_the_profession_of_the_first_and_both_are_kept() {
        var smith = master();
        assertThat(smith.bound()).isFalse();
        assertThat(smith.mastered("smith")).isTrue();

        var baker = Apprenticeships.ask(smith, BAKER, "baker", "village", 20, 0, false);
        assertThat(baker.verdict()).isEqualTo(Verdict.TAKEN_ON);
        var both = Apprenticeships.report(Apprenticeships.record(baker.ledger(), BAKER,
                CraftEvent.of(CraftEvent.FORGE).with("step", "bake")).ledger(), BAKER, 21, "");
        assertThat(both.report()).isEqualTo(Report.MASTERED);
        assertThat(both.ledger().mastered("smith")).isTrue();
        assertThat(both.ledger().mastered("baker")).isTrue();
        assertThat(Apprenticeships.ask(both.ledger(), SMITH, "master", "village", 30, 0, false).verdict()).isEqualTo(Verdict.MASTERED);
    }

    @Test
    void goals_are_met_by_what_is_done_and_an_ordered_one_waits_for_those_before_it() {
        var early = Apprenticeships.record(taken(), SMITH, step("light"));
        assertThat(early.met()).as("lit before it was fed").isEmpty();
        assertThat(early.ledger().current().orElseThrow().progress("light")).isZero();

        var once = Apprenticeships.record(taken(), SMITH, step("stoke"));
        assertThat(once.met()).isEmpty();
        var twice = Apprenticeships.record(once.ledger(), SMITH, step("stoke"));
        assertThat(twice.met()).containsExactly("stoke");
        assertThat(twice.ready()).isFalse();
        var lit = Apprenticeships.record(twice.ledger(), SMITH, step("light"));
        assertThat(lit.met()).containsExactly("light");
        assertThat(lit.ready()).isTrue();
        assertThat(Apprenticeships.record(lit.ledger(), SMITH, step("stoke")).ledger()).as("no more than asked").isEqualTo(lit.ledger());
    }

    @Test
    void a_goal_counts_only_events_with_its_words_and_within_its_bounds() {
        var head = new Goal("head", CraftEvent.FORGE, Map.of("step", "forged", "slot", "head"), Map.of("quality", 3),
                Map.of("cold_blows", 2), 1, false);
        var forged = step("forged").with("slot", "head").with("quality", 3).with("cold_blows", 2);

        assertThat(head.counts(forged)).isTrue();
        assertThat(head.counts(forged.with("cold_blows", 3))).isFalse();
        assertThat(head.counts(forged.with("quality", 2))).isFalse();
        assertThat(head.counts(forged.with("slot", "guard"))).isFalse();
        assertThat(head.counts(step("forged").with("slot", "head"))).as("a bound number that is missing").isFalse();
        assertThat(head.counts(CraftEvent.of(CraftEvent.TALK).with("step", "forged"))).isFalse();
        assertThat(Scales.place(Scales.QUALITY, "balanced")).hasValue(3);
        assertThat(Scales.place(Scales.METAL, "steel").getAsInt()).isGreaterThan(Scales.place(Scales.METAL, "wrought_iron").getAsInt());
        assertThat(Scales.place(Scales.QUALITY, "shiny")).isEmpty();
        assertThat(Scales.name(Scales.QUALITY, 4)).isEqualTo("tempered");
    }

    @Test
    void a_chapter_ends_with_the_master_and_the_ranks_rise_along_the_path() {
        var ledger = taken();
        assertThat(Apprenticeships.report(ledger, SMITH, 11, "").report()).isEqualTo(Report.NOT_YET);
        assertThat(Apprenticeships.report(Ledger.EMPTY, SMITH, 11, "").report()).isEqualTo(Report.NOTHING);

        ledger = next(did(ledger, "stoke", "stoke", "light"), 11);
        assertThat(ledger.current().orElseThrow().chapter()).isEqualTo(1);
        assertThat(ledger.rank("smith")).isEqualTo(Rank.APPRENTICE);
        ledger = next(did(ledger, "take"), 12);
        var journeyman = Apprenticeships.report(did(ledger, "assemble"), SMITH, 13, "");
        assertThat(journeyman.rank()).contains(Rank.JOURNEYMAN);
        assertThat(journeyman.ended().orElseThrow().id()).isEqualTo("spear");
        assertThat(journeyman.ledger().rank("smith")).isEqualTo(Rank.JOURNEYMAN);
        assertThat(journeyman.ledger().mastered("smith")).isFalse();
        assertThat(SMITH.rankAt(0)).isEqualTo(Rank.APPRENTICE);
        assertThat(SMITH.rankAt(3)).isEqualTo(Rank.JOURNEYMAN);
        assertThat(SMITH.firstOf(Rank.JOURNEYMAN)).isEqualTo(3);
    }

    @Test
    void the_master_remarks_once_on_what_happens_along_a_chapter() {
        var ledger = next(did(taken(), "stoke", "stoke", "light"), 11);

        var burnt = Apprenticeships.record(ledger, SMITH, step("burnt"));
        assertThat(burnt.remarks()).containsExactly("burnt");
        assertThat(burnt.met()).isEmpty();
        assertThat(Apprenticeships.record(burnt.ledger(), SMITH, step("burnt")).remarks()).as("said once").isEmpty();
    }

    @Test
    void a_chapter_with_a_choice_is_settled_by_one_of_its_ways() {
        var ledger = next(did(next(did(next(did(taken(), "stoke", "stoke", "light"), 11), "take"), 12), "assemble"), 13);
        ledger = did(next(did(ledger, "talk"), 14), "deliver", "deliver");

        assertThat(Apprenticeships.report(ledger, SMITH, 15, "").report()).isEqualTo(Report.CHOOSE);
        assertThat(Apprenticeships.report(ledger, SMITH, 15, "nonsense").report()).isEqualTo(Report.CHOOSE);
        var sold = Apprenticeships.report(ledger, SMITH, 15, "traveller");
        assertThat(sold.report()).isEqualTo(Report.NEXT);
        assertThat(sold.option().orElseThrow().emeralds()).isEqualTo(12);
        assertThat(sold.option().orElseThrow().conduct()).containsEntry("honesty", -6);
        assertThat(sold.ledger().current().orElseThrow().choices()).containsEntry("order", "traveller");
    }

    @Test
    void a_chapter_out_of_days_begins_again() {
        var ledger = next(did(next(did(next(did(taken(), "stoke", "stoke", "light"), 11), "take"), 12), "assemble"), 13);
        ledger = did(next(did(ledger, "talk"), 14), "deliver");

        assertThat(Apprenticeships.late(ledger, SMITH, 20)).isFalse();
        assertThat(Apprenticeships.again(ledger, SMITH, 20)).isEqualTo(ledger);
        assertThat(Apprenticeships.late(ledger, SMITH, 21)).isTrue();
        var again = Apprenticeships.again(ledger, SMITH, 21);
        assertThat(again.current().orElseThrow().progress("spears")).isZero();
        assertThat(again.current().orElseThrow().chapterSince()).isEqualTo(21);
        assertThat(Apprenticeships.late(did(ledger, "deliver"), SMITH, 30)).as("done in time, reported late").isFalse();
    }

    @Test
    void leaving_keeps_the_rank_costs_days_and_begins_the_rank_again() {
        var ledger = next(did(next(did(next(did(taken(), "stoke", "stoke", "light"), 11), "take"), 12), "assemble"), 13);
        ledger = next(did(ledger, "talk"), 14);

        var left = Apprenticeships.abandon(ledger, SMITH, 20);
        assertThat(left.bound()).isFalse();
        assertThat(left.rank("smith")).isEqualTo(Rank.JOURNEYMAN);
        assertThat(left.freeFrom()).isEqualTo(23);
        assertThat(Apprenticeships.ask(left, SMITH, "master", "village", 22, 0, false).verdict()).isEqualTo(Verdict.TOO_SOON);
        assertThat(Apprenticeships.ask(left, BAKER, "baker", "village", 22, 0, false).verdict()).as("any master").isEqualTo(Verdict.TOO_SOON);
        var back = Apprenticeships.ask(left, SMITH, "other", "elsewhere", 23, 0, false);
        assertThat(back.verdict()).isEqualTo(Verdict.TAKEN_BACK);
        assertThat(back.ledger().current().orElseThrow().chapter()).as("the first chapter of a journeyman").isEqualTo(3);
        assertThat(back.ledger().current().orElseThrow().master()).isEqualTo("other");
        assertThat(Apprenticeships.abandon(Ledger.EMPTY, SMITH, 5)).isEqualTo(Ledger.EMPTY);
    }

    @Test
    void another_master_of_the_craft_takes_over_only_when_the_first_is_gone() {
        var ledger = did(next(did(taken(), "stoke", "stoke", "light"), 11), "take");

        assertThat(Apprenticeships.ask(ledger, SMITH, "other", "elsewhere", 12, 0, false).verdict()).isEqualTo(Verdict.ANOTHERS);
        var over = Apprenticeships.ask(ledger, SMITH, "other", "elsewhere", 12, -50, true);
        assertThat(over.verdict()).isEqualTo(Verdict.NEW_MASTER);
        var now = over.ledger().current().orElseThrow();
        assertThat(now.master()).isEqualTo("other");
        assertThat(now.village()).isEqualTo("elsewhere");
        assertThat(now.chapter()).isEqualTo(1);
        assertThat(now.progress("take")).as("what was done is kept").isEqualTo(1);
    }

    @Test
    void a_chapter_is_done_another_way_where_the_world_lacks_what_it_needs() {
        var ledger = next(did(next(did(next(did(taken(), "stoke", "stoke", "light"), 11), "take"), 12), "assemble"), 13);
        assertThat(Apprenticeships.goals(SMITH, ledger.current().orElseThrow())).extracting(Goal::id).containsExactly("letter");

        var without = Apprenticeships.without(ledger, SMITH);
        assertThat(Apprenticeships.goals(SMITH, without.current().orElseThrow())).extracting(Goal::id).containsExactly("steel");
        assertThat(Apprenticeships.record(without, SMITH, step("collect")).ready()).isTrue();
        assertThat(Apprenticeships.without(without, SMITH)).isEqualTo(without);
        var after = next(did(without, "collect"), 14);
        assertThat(after.current().orElseThrow().without()).as("only that chapter").isFalse();
    }

    @Test
    void the_same_deeds_give_the_same_ledger() {
        assertThat(master()).isEqualTo(master());
        assertThat(master().ranks()).containsExactly(Map.entry("smith", Rank.MASTER));
    }

    @Test
    void a_path_must_be_sound() {
        assertThatThrownBy(() -> new Craft("x", "p", "", List.of(chapter("a", Rank.NONE, goal("g", "s", 1, false))), 0, 0, 0))
                .hasMessageContaining("grants the profession");
        assertThatThrownBy(() -> new Craft("x", "p", "", List.of(chapter("a", Rank.MASTER, goal("g", "s", 1, false)),
                chapter("a", Rank.MASTER, goal("g", "s", 1, false))), 0, 0, 0)).hasMessageContaining("two chapters");
        assertThatThrownBy(() -> new Craft("x", "p", "", List.of(chapter("a", Rank.JOURNEYMAN, goal("g", "s", 1, false)),
                chapter("b", Rank.JOURNEYMAN, goal("g", "s", 1, false)), chapter("c", Rank.MASTER, goal("g", "s", 1, false))), 0, 0, 0))
                .hasMessageContaining("only rise");
        assertThat(Rank.of("journeyman")).isEqualTo(Rank.JOURNEYMAN);
        assertThat(Rank.of("grand vizier")).isEqualTo(Rank.NONE);
    }

    @Test
    void a_smith_pays_less_at_a_smiths_by_rank_and_never_nothing() {
        assertThat(SmithsCraft.price(20, Rank.NONE)).isEqualTo(20);
        assertThat(SmithsCraft.price(20, Rank.APPRENTICE)).isEqualTo(20);
        assertThat(SmithsCraft.price(20, Rank.JOURNEYMAN)).isEqualTo(18);
        assertThat(SmithsCraft.price(20, Rank.MASTER)).isEqualTo(15);
        assertThat(SmithsCraft.price(5, Rank.JOURNEYMAN)).as("rounded up, in the seller's favour").isEqualTo(5);
        assertThat(SmithsCraft.price(5, Rank.MASTER)).isEqualTo(4);
        assertThat(SmithsCraft.price(1, Rank.MASTER)).isEqualTo(1);
    }
}
