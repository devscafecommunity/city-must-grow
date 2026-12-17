package com.devscafe.citymustgrow.core.defense;

import static com.devscafe.citymustgrow.core.defense.Actors.SETTINGS;
import static com.devscafe.citymustgrow.core.defense.Actors.at;
import static com.devscafe.citymustgrow.core.defense.Actors.id;
import static com.devscafe.citymustgrow.core.defense.Actors.pos;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Sixth playtest: the route of a round is a suggestion; a guard never stands for good at a point it has no way to. */
class RoundsTest {
    private static final List<Position> ROUTE = List.of(pos(20, 0), pos(0, 20), pos(-20, 0), pos(0, -20));
    private static final long START = 1_000;

    @Test
    void a_walker_makes_for_the_point_after_the_one_nearest_to_it_and_moves_on_as_it_arrives() {
        var rounds = new Rounds();

        assertThat(rounds.next(id(1), pos(19, 1), ROUTE, 1, START)).contains(pos(0, 20));
        assertThat(rounds.next(id(1), pos(8, 12), ROUTE, 1, START + 40)).contains(pos(0, 20));
        assertThat(rounds.next(id(1), pos(1, 18), ROUTE, 1, START + 80)).contains(pos(-20, 0));
    }

    @Test
    void the_other_way_round_the_points_come_in_the_other_order() {
        var rounds = new Rounds();

        assertThat(rounds.next(id(1), pos(19, 1), ROUTE, -1, START)).contains(pos(0, -20));
        assertThat(rounds.next(id(1), pos(1, -19), ROUTE, -1, START + 80)).contains(pos(-20, 0));
    }

    @Test
    void a_point_the_walker_comes_no_nearer_to_is_left_out_and_it_goes_on_to_the_next() {
        var rounds = new Rounds();
        var stillTrying = standing(rounds, 1, pos(19, 1), START, START + Rounds.PATIENCE_TICKS - 10);
        var movedOn = rounds.next(id(1), pos(19, 1), ROUTE, 1, START + Rounds.PATIENCE_TICKS);

        assertThat(stillTrying).contains(pos(0, 20));
        assertThat(movedOn).contains(pos(-20, 0));
        assertThat(rounds.avoided()).containsExactly(pos(0, 20));
    }

    @Test
    void a_walker_getting_nearer_however_slowly_is_never_given_up_on() {
        var rounds = new Rounds();
        Optional<Position> target = Optional.empty();
        for (int tick = 0; tick <= 720; tick += 10) {
            int step = tick / 60;
            target = rounds.next(id(1), pos(19 - step, 1 + step), ROUTE, 1, START + tick);
        }

        assertThat(target).contains(pos(0, 20));
        assertThat(rounds.avoided()).isEmpty();
    }

    @Test
    void what_one_walker_found_blocked_the_others_leave_out_too_for_a_while() {
        var rounds = new Rounds();
        standing(rounds, 1, pos(19, 1), START, START + Rounds.PATIENCE_TICKS);

        var other = rounds.next(id(2), pos(18, -2), ROUTE, 1, START + Rounds.PATIENCE_TICKS + 10);
        var later = rounds.next(id(3), pos(18, -2), ROUTE, 1, START + Rounds.PATIENCE_TICKS + Rounds.AVOID_TICKS + 10);

        assertThat(other).contains(pos(-20, 0));
        assertThat(later).contains(pos(0, 20));
    }

    @Test
    void a_walker_that_found_no_way_three_times_running_strolls_a_while_then_joins_the_round_again() {
        var rounds = new Rounds();
        var here = pos(19, 1);
        long now = START + Rounds.MAX_SKIPS * Rounds.PATIENCE_TICKS;
        var target = standing(rounds, 1, here, START, now);

        assertThat(target).isEmpty();
        assertThat(rounds.next(id(1), here, ROUTE, 1, now + Rounds.BREAK_TICKS - 1)).isEmpty();
        assertThat(rounds.next(id(1), here, ROUTE, 1, now + Rounds.BREAK_TICKS)).isPresent();
    }

    @Test
    void a_walker_pulled_far_from_its_point_joins_the_round_again_where_it_stands() {
        var wide = List.of(pos(60, 0), pos(0, 60), pos(-60, 0), pos(0, -60));
        var rounds = new Rounds();
        rounds.next(id(1), pos(59, 1), wide, 1, START);

        assertThat(rounds.next(id(1), pos(-58, -3), wide, 1, START + 20)).contains(pos(0, -60));
    }

    @Test
    void calm_guards_walk_the_village_defense_s_rounds_and_one_with_no_way_gets_another_point() {
        var defense = new VillageDefense(SETTINGS);
        var guard = List.of(at(50, 24, 0));
        var first = defense.step(calm(guard, START)).guards().getFirst();
        GuardOrder stuck = first;
        for (long tick = 10; tick <= Rounds.PATIENCE_TICKS; tick += 10) {
            stuck = defense.step(calm(guard, START + tick)).guards().getFirst();
        }

        assertThat(first).isInstanceOf(GuardOrder.Round.class);
        assertThat(stuck).isInstanceOf(GuardOrder.Round.class).isNotEqualTo(first);
        assertThat(defense.blockedWaypoints()).containsExactly(((GuardOrder.Round) first).waypoint());
    }

    @Test
    void someone_who_is_no_guard_walks_the_same_rounds_and_knows_what_the_guards_found_blocked() {
        var defense = new VillageDefense(SETTINGS);
        var guard = List.of(at(50, 19, 1));
        var situation = new Situation(pos(0, 0), List.of(), guard, List.of(), Set.of(), List.of(), List.of(), false,
                false, START, ROUTE, List.of());
        defense.step(situation);
        for (long tick = 10; tick <= Rounds.PATIENCE_TICKS; tick += 10) {
            defense.step(new Situation(pos(0, 0), List.of(), guard, List.of(), Set.of(), List.of(), List.of(), false,
                    false, START + tick, ROUTE, List.of()));
        }

        assertThat(defense.round(id(9), pos(18, -2), ROUTE, 1, START + Rounds.PATIENCE_TICKS + 10)).contains(pos(-20, 0));
    }

    @Test
    void a_walker_called_away_from_its_round_did_not_stand_still_meanwhile() {
        var rounds = new Rounds();
        standing(rounds, 1, pos(19, 1), START, START + Rounds.PATIENCE_TICKS - 20);

        // A fight took it away for a minute: back where it was, the count starts again.
        var back = rounds.next(id(1), pos(19, 1), ROUTE, 1, START + 1_200);
        var soonAfter = rounds.next(id(1), pos(19, 1), ROUTE, 1, START + 1_230);

        assertThat(back).contains(pos(0, 20));
        assertThat(soonAfter).contains(pos(0, 20));
        assertThat(rounds.avoided()).isEmpty();
    }

    /** The walker stands {@code here}, asked every half second from {@code from} to {@code to}; its last point. */
    private static Optional<Position> standing(Rounds rounds, int walker, Position here, long from, long to) {
        Optional<Position> target = Optional.empty();
        for (long tick = from; tick <= to; tick += 10) {
            target = rounds.next(id(walker), here, ROUTE, 1, tick);
        }
        return target;
    }

    private static Situation calm(List<Actor> guards, long now) {
        return new Situation(pos(0, 0), List.of(), guards, List.of(), Set.of(), List.of(), List.of(), false, false, now);
    }
}
