package com.devscafe.citymustgrow.core.defense;

import static com.devscafe.citymustgrow.core.defense.Actors.SETTINGS;
import static com.devscafe.citymustgrow.core.defense.Actors.at;
import static com.devscafe.citymustgrow.core.defense.Actors.id;
import static com.devscafe.citymustgrow.core.defense.Actors.pos;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Sixth playtest: a guard never stands for good where its way to a threat ends. */
class PursuitTest {
    private static final long START = 1_000;

    private static Situation situation(List<Actor> guards, List<Actor> hostiles, Set<java.util.UUID> archers, long now) {
        return new Situation(pos(0, 0), List.of(at(1, 2, 0)), guards, hostiles, Set.of(), List.of(), List.of(), false,
                false, now, List.of(), List.of(), List.of(), archers);
    }

    /** Steps the defense every half second from {@code from} to {@code to} ticks after the start; the guard's last order. */
    private static GuardOrder order(VillageDefense defense, List<Actor> guards, List<Actor> hostiles,
                                    Set<java.util.UUID> archers, long from, long to) {
        GuardOrder last = null;
        for (long passed = from; passed <= to; passed += 10) {
            last = defense.step(situation(guards, hostiles, archers, START + passed)).guards().getFirst();
        }
        return last;
    }

    @Test
    void a_guard_that_comes_no_nearer_its_threat_gives_it_up_and_goes_back_to_the_village() {
        var defense = new VillageDefense(SETTINGS);
        var guards = List.of(at(50, 4, 0));
        var hostiles = List.of(at(100, 14, 0));

        var chasing = order(defense, guards, hostiles, Set.of(), 0, Pursuit.PATIENCE_TICKS - 20);
        var givenUp = order(defense, guards, hostiles, Set.of(), Pursuit.PATIENCE_TICKS - 10, Pursuit.PATIENCE_TICKS + 60);

        assertThat(chasing).isInstanceOf(GuardOrder.Intercept.class);
        assertThat(givenUp).isNotInstanceOf(GuardOrder.Intercept.class);
        assertThat(defense.outOfReach()).containsExactly(id(100));
        // The village still knows of it: its villagers keep away, and it is not calm.
        assertThat(defense.threats()).extracting(Threat::id).containsExactly(id(100));
    }

    @Test
    void a_threat_that_moves_is_worth_another_try_at_once() {
        var defense = new VillageDefense(SETTINGS);
        var guards = List.of(at(50, 4, 0));
        order(defense, guards, List.of(at(100, 14, 0)), Set.of(), 0, Pursuit.PATIENCE_TICKS + 60);

        var again = order(defense, guards, List.of(at(100, 14, Pursuit.MOVED)), Set.of(),
                Pursuit.PATIENCE_TICKS + 70, Pursuit.PATIENCE_TICKS + 70);

        assertThat(again).isInstanceOf(GuardOrder.Intercept.class);
    }

    @Test
    void a_threat_given_up_is_tried_again_half_a_minute_later() {
        var defense = new VillageDefense(SETTINGS);
        var guards = List.of(at(50, 4, 0));
        var hostiles = List.of(at(100, 14, 0));
        order(defense, guards, hostiles, Set.of(), 0, Pursuit.PATIENCE_TICKS + 60);

        long later = Pursuit.PATIENCE_TICKS + 60 + Pursuit.GIVEN_UP_TICKS;

        assertThat(order(defense, guards, hostiles, Set.of(), later, later)).isInstanceOf(GuardOrder.Intercept.class);
    }

    @Test
    void a_guard_fighting_its_threat_is_not_looking_for_a_way_to_it() {
        var defense = new VillageDefense(SETTINGS);

        var order = order(defense, List.of(at(50, 4, 0)), List.of(at(100, 6, 0)), Set.of(), 0,
                Pursuit.PATIENCE_TICKS * 3);

        assertThat(order).isInstanceOf(GuardOrder.Intercept.class);
        assertThat(defense.outOfReach()).isEmpty();
    }

    @Test
    void an_archer_fights_from_where_it_stands_and_never_gives_up() {
        var defense = new VillageDefense(SETTINGS);

        var order = order(defense, List.of(at(50, 4, 0)), List.of(at(100, 14, 0)), Set.of(id(50)), 0,
                Pursuit.PATIENCE_TICKS * 3);

        assertThat(order).isInstanceOf(GuardOrder.Intercept.class);
    }
}
