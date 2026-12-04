package com.devscafe.citymustgrow.core.defense;

import static com.devscafe.citymustgrow.core.defense.Actors.at;
import static com.devscafe.citymustgrow.core.defense.Actors.id;
import static com.devscafe.citymustgrow.core.defense.Actors.pos;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReinforcementsTest {

    private static final int RADIUS = 160;
    private static final VillageId NEEDY = new VillageId(new UUID(1, 1));
    private static final VillageId NEIGHBOUR = new VillageId(new UUID(1, 2));
    private static final VillageId OTHER = new VillageId(new UUID(1, 3));

    private static Reinforcements.Post needy(int threats, boolean alarmed) {
        return new Reinforcements.Post(NEEDY, pos(0, 0), List.of(at(10, 0, 0)), 1, threats, alarmed);
    }

    private static Reinforcements.Post calm(VillageId village, int x, List<Actor> hired, int guards) {
        return new Reinforcements.Post(village, pos(x, 0), hired, guards, 0, false);
    }

    @Test
    void a_calm_neighbour_lends_its_guard_nearest_the_village_in_trouble() {
        var loans = Reinforcements.plan(List.of(needy(3, false),
                calm(NEIGHBOUR, 100, List.of(at(20, 120, 0), at(21, 90, 0)), 2)), RADIUS);

        assertThat(loans).containsExactly(java.util.Map.entry(id(21), NEEDY));
    }

    @Test
    void an_alarm_alone_is_enough_to_call_for_help() {
        assertThat(Reinforcements.plan(List.of(needy(0, true), calm(NEIGHBOUR, 100, List.of(at(20, 100, 0)), 2)), RADIUS))
                .containsOnlyKeys(id(20));
    }

    @Test
    void nobody_lends_when_the_village_copes_with_its_own_guards() {
        assertThat(Reinforcements.plan(List.of(needy(1, false), calm(NEIGHBOUR, 100, List.of(at(20, 100, 0)), 2)), RADIUS))
                .isEmpty();
    }

    @Test
    void a_neighbour_never_lends_its_last_guard_nor_while_it_has_trouble_of_its_own() {
        var lastGuard = calm(NEIGHBOUR, 100, List.of(at(20, 100, 0)), 1);
        var busy = new Reinforcements.Post(OTHER, pos(-100, 0), List.of(at(30, -100, 0), at(31, -101, 0)), 2, 1, false);

        assertThat(Reinforcements.plan(List.of(needy(3, false), lastGuard, busy), RADIUS)).isEmpty();
    }

    @Test
    void villages_too_far_away_do_not_come() {
        assertThat(Reinforcements.plan(List.of(needy(3, true), calm(NEIGHBOUR, RADIUS + 1, List.of(at(20, 200, 0)), 3)),
                RADIUS)).isEmpty();
    }

    @Test
    void help_comes_from_the_nearest_neighbours_one_guard_each_up_to_the_cap() {
        var far = new VillageId(new UUID(1, 4));
        var loans = Reinforcements.plan(List.of(needy(5, true),
                calm(NEIGHBOUR, 50, List.of(at(20, 50, 0), at(21, 51, 0)), 3),
                calm(OTHER, -80, List.of(at(30, -80, 0)), 2),
                calm(far, 150, List.of(at(40, 150, 0)), 2)), RADIUS);

        assertThat(loans).hasSize(Reinforcements.MAX_PER_VILLAGE).containsOnlyKeys(id(20), id(30));
    }

    @Test
    void only_friends_lend_guards_and_the_dearest_comes_first() {
        var friendly = calm(NEIGHBOUR, 120, List.of(at(20, 120, 0)), 2);
        var stranger = calm(OTHER, 40, List.of(at(30, 40, 0)), 2);
        var posts = List.of(needy(3, true), friendly, stranger);

        var loans = Reinforcements.plan(posts, RADIUS,
                (one, other) -> one.equals(NEIGHBOUR) || other.equals(NEIGHBOUR) ? 5 : 0, 1);

        assertThat(loans).containsOnlyKeys(id(20));
    }
}
