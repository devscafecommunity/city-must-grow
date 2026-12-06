package com.devscafe.citymustgrow.core.defense;

import static com.devscafe.citymustgrow.core.defense.Actors.SETTINGS;
import static com.devscafe.citymustgrow.core.defense.Actors.at;
import static com.devscafe.citymustgrow.core.defense.Actors.id;
import static com.devscafe.citymustgrow.core.defense.Actors.pos;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** RP.1: in calm, archers stand on the posts of the archer towers instead of the town hall. */
class ArcherPostsTest {

    private static final Position RALLY = pos(0, 0);
    private static final Position NORTH_TOWER = pos(0, -30);
    private static final Position EAST_TOWER = pos(30, 0);
    private static final long NOON = 6_000;

    private static Situation situation(List<Actor> guards, List<Position> posts, Set<java.util.UUID> archers) {
        return new Situation(RALLY, List.of(), guards, List.of(), Set.of(), List.of(), List.of(), false, false, NOON,
                List.of(), List.of(), posts, archers);
    }

    @Test
    void each_archer_holds_the_post_nearest_it_and_the_other_guards_keep_their_rounds() {
        var guards = List.of(at(1, 0, 0), at(2, 25, 0), at(3, 1, 1));
        var orders = new VillageDefense(SETTINGS).step(situation(guards, List.of(NORTH_TOWER, EAST_TOWER),
                Set.of(id(1), id(2))));

        assertThat(orders.guards()).contains(new GuardOrder.Post(id(2), EAST_TOWER),
                new GuardOrder.Post(id(1), NORTH_TOWER));
        assertThat(orders.guards()).filteredOn(order -> order.guard().equals(id(3)))
                .singleElement().isInstanceOf(GuardOrder.Round.class);
    }

    @Test
    void an_archer_without_a_free_post_walks_the_rounds_like_any_guard() {
        var guards = List.of(at(1, 0, 0), at(2, 25, 0));
        var orders = new VillageDefense(SETTINGS).step(situation(guards, List.of(EAST_TOWER), Set.of(id(1), id(2))));

        assertThat(orders.guards()).contains(new GuardOrder.Post(id(2), EAST_TOWER));
        assertThat(orders.guards()).filteredOn(order -> order.guard().equals(id(1)))
                .singleElement().isInstanceOf(GuardOrder.Round.class);
    }
}
