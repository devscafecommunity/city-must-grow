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

    private static Situation situation(List<Actor> guards, List<Actor> hostiles, List<Position> posts,
                                       Set<java.util.UUID> archers, long now) {
        // A watchtower by each hostile, so the whole village hears of it at once.
        var watchtowers = hostiles.stream().map(Actor::position).toList();
        return new Situation(RALLY, List.of(), guards, hostiles, Set.of(), watchtowers, List.of(), false, false, now,
                List.of(), List.of(), posts, archers);
    }

    private static GuardOrder orderOf(Orders orders, int guard) {
        return orders.guards().stream().filter(order -> order.guard().equals(id(guard))).findFirst().orElseThrow();
    }

    @Test
    void calm_archers_spread_over_the_posts_instead_of_standing_side_by_side() {
        // Posts along a wall, eight blocks apart; both archers by its west end.
        var wall = List.of(pos(-20, 30), pos(-12, 30), pos(-4, 30), pos(4, 30), pos(12, 30));
        var orders = new VillageDefense(SETTINGS).step(situation(List.of(at(1, -20, 28), at(2, -19, 28)), wall,
                Set.of(id(1), id(2))));

        var first = ((GuardOrder.Post) orderOf(orders, 1)).at();
        var second = ((GuardOrder.Post) orderOf(orders, 2)).at();
        assertThat(first).isEqualTo(pos(-20, 30));
        assertThat(Math.abs(first.x() - second.x())).isGreaterThanOrEqualTo(GuardTactics.POST_SPREAD);
    }

    @Test
    void with_a_threat_beyond_the_wall_the_archer_goes_up_to_the_post_that_covers_it() {
        var wall = List.of(pos(-20, 30), pos(0, 30), pos(20, 30));
        // The zombie comes from the south, beyond the wall; the archer is inside, by the hall.
        var orders = new VillageDefense(SETTINGS).step(situation(List.of(at(1, 0, 5), at(2, 3, 3)),
                List.of(at(100, 2, 45)), wall, Set.of(id(1)), NOON));

        assertThat(orderOf(orders, 1)).isEqualTo(new GuardOrder.Post(id(1), pos(0, 30)));
        assertThat(orderOf(orders, 2)).isInstanceOfAny(GuardOrder.Intercept.class, GuardOrder.HoldRally.class);
    }

    @Test
    void a_threat_already_among_the_houses_is_fought_on_the_ground() {
        var wall = List.of(pos(-20, 30), pos(0, 30), pos(20, 30));
        // The zombie is nearer the archer than any post is.
        var orders = new VillageDefense(SETTINGS).step(situation(List.of(at(1, 0, 5)), List.of(at(100, 4, 12)), wall,
                Set.of(id(1)), NOON));

        assertThat(orderOf(orders, 1)).isNotInstanceOf(GuardOrder.Post.class);
    }

    @Test
    void a_threat_far_from_every_post_does_not_send_the_archer_up_but_one_on_its_post_keeps_it_a_little_longer() {
        var wall = List.of(pos(0, 30));
        int far = 30 + GuardTactics.POST_COVER + 4;
        var below = new VillageDefense(SETTINGS).step(situation(List.of(at(1, 0, 20)), List.of(at(100, 0, far)), wall,
                Set.of(id(1)), NOON));
        var onIt = new VillageDefense(SETTINGS).step(situation(List.of(at(1, 0, 30)), List.of(at(100, 0, far)), wall,
                Set.of(id(1)), NOON));
        var gone = new VillageDefense(SETTINGS).step(situation(List.of(at(1, 0, 30)),
                List.of(at(100, 0, 30 + GuardTactics.POST_KEEP + 4)), wall, Set.of(id(1)), NOON));

        assertThat(orderOf(below, 1)).isNotInstanceOf(GuardOrder.Post.class);
        assertThat(orderOf(onIt, 1)).isEqualTo(new GuardOrder.Post(id(1), pos(0, 30)));
        assertThat(orderOf(gone, 1)).isNotInstanceOf(GuardOrder.Post.class);
    }

    @Test
    void under_alarm_with_nothing_seen_yet_the_archers_man_the_posts_and_the_soldiers_hold_the_villagers() {
        var defense = new VillageDefense(SETTINGS);
        defense.soundAlarm(NOON);
        var orders = defense.step(situation(List.of(at(1, 0, 5), at(2, 3, 3), at(3, -3, 3)), List.of(pos(0, 30), pos(20, 30)),
                Set.of(id(1))));

        assertThat(orderOf(orders, 1)).isEqualTo(new GuardOrder.Post(id(1), pos(0, 30)));
        assertThat(orders.guards()).filteredOn(order -> order instanceof GuardOrder.HoldRally).isNotEmpty();
    }

    @Test
    void a_post_the_archer_finds_no_way_up_to_is_left_a_while_and_tried_again_later() {
        var defense = new VillageDefense(SETTINGS);
        var near = pos(0, 30);
        var other = pos(30, 0);
        // The archer stands at the foot of the wall, four blocks below its post, and gets no nearer.
        var post = new Position(near.x(), near.y() + 4, near.z());
        var guards = List.of(at(1, 0, 29));
        GuardOrder last = null;
        long now = NOON;
        for (; now <= NOON + VillageDefense.POST_PATIENCE_TICKS - 20; now += 10) {
            last = orderOf(defense.step(situation(guards, List.of(), List.of(post, other), Set.of(id(1)), now)), 1);
        }
        assertThat(last).isEqualTo(new GuardOrder.Post(id(1), post));
        assertThat(defense.postsOutOfReach()).isEmpty();

        for (; now <= NOON + VillageDefense.POST_PATIENCE_TICKS + 20; now += 10) {
            last = orderOf(defense.step(situation(guards, List.of(), List.of(post, other), Set.of(id(1)), now)), 1);
        }
        assertThat(defense.postsOutOfReach()).containsExactly(post);
        assertThat(last).isEqualTo(new GuardOrder.Post(id(1), other));

        long later = now + VillageDefense.POST_GIVEN_UP_TICKS + 20;
        last = orderOf(defense.step(situation(guards, List.of(), List.of(post, other), Set.of(id(1)), later)), 1);
        assertThat(last).isEqualTo(new GuardOrder.Post(id(1), post));
    }

    @Test
    void an_archer_standing_on_its_post_is_never_taken_for_stuck() {
        var defense = new VillageDefense(SETTINGS);
        var post = pos(0, 30);
        for (long now = NOON; now <= NOON + 2 * VillageDefense.POST_PATIENCE_TICKS; now += 10) {
            defense.step(situation(List.of(at(1, 0, 30)), List.of(), List.of(post), Set.of(id(1)), now));
        }
        assertThat(defense.postsOutOfReach()).isEmpty();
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
