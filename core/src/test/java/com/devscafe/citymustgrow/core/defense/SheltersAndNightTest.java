package com.devscafe.citymustgrow.core.defense;

import static com.devscafe.citymustgrow.core.defense.Actors.SETTINGS;
import static com.devscafe.citymustgrow.core.defense.Actors.at;
import static com.devscafe.citymustgrow.core.defense.Actors.id;
import static com.devscafe.citymustgrow.core.defense.Actors.pos;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Shelters as refuges (several gathering points in a big village) and the guards' night watch. */
class SheltersAndNightTest {

    private static final Position RALLY = pos(0, 0);
    private static final Position EAST_HOUSE = pos(30, 0);
    private static final Position WEST_HOUSE = pos(-40, 0);
    private static final long NOON = 6_000;
    private static final long NIGHT = 18_000;

    private static Situation situation(List<Actor> civilians, List<Actor> guards, List<Actor> hostiles,
                                       List<Position> shelters, boolean night, long now) {
        return new Situation(RALLY, civilians, guards, hostiles, Set.of(), List.of(), shelters, false, night, now);
    }

    @Test
    void a_villager_in_danger_runs_to_the_nearest_house_not_across_the_village() {
        var orders = new VillageDefense(SETTINGS).step(situation(List.of(at(1, 36, 0)), List.of(),
                List.of(at(100, 40, 4)), List.of(EAST_HOUSE, WEST_HOUSE), false, NOON));

        assertThat(orders.civilians()).containsExactly(new CivilianOrder.Shelter(id(1), EAST_HOUSE));
    }

    @Test
    void a_house_with_a_hostile_at_its_door_is_skipped_for_the_next_safe_refuge() {
        var orders = new VillageDefense(SETTINGS).step(situation(List.of(at(1, 26, 0)), List.of(),
                List.of(at(100, 30, 2)), List.of(EAST_HOUSE, WEST_HOUSE), false, NOON));

        // The other house, across the village: never the open square at its center.
        assertThat(orders.civilians()).containsExactly(new CivilianOrder.Shelter(id(1), WEST_HOUSE));
    }

    @Test
    void with_no_safe_refuge_at_all_the_villager_flees() {
        var orders = new VillageDefense(SETTINGS).step(situation(List.of(at(1, 2, 0)), List.of(),
                List.of(at(100, 3, 0), at(101, 30, 1), at(102, -40, 1)), List.of(EAST_HOUSE, WEST_HOUSE), false, NOON));

        assertThat(orders.civilians()).containsExactly(new CivilianOrder.FleeFrom(id(1), pos(3, 0)));
    }

    @Test
    void under_alarm_a_big_village_gathers_in_several_houses_and_the_reserve_spreads_over_them() {
        var defense = new VillageDefense(SETTINGS);
        defense.soundAlarm(NOON);
        var civilians = List.of(at(1, 28, 0), at(2, 32, 3), at(3, -39, 0), at(4, 2, 1));
        var guards = List.of(at(50, 0, 0), at(51, 1, 0), at(52, 0, 1), at(53, 1, 1), at(54, 2, 2), at(55, 3, 3));

        var orders = defense.step(situation(civilians, guards, List.of(), List.of(EAST_HOUSE, WEST_HOUSE), false, NOON));

        assertThat(orders.civilians()).containsExactlyInAnyOrder(new CivilianOrder.Shelter(id(1), EAST_HOUSE),
                new CivilianOrder.Shelter(id(2), EAST_HOUSE), new CivilianOrder.Shelter(id(3), WEST_HOUSE),
                new CivilianOrder.Shelter(id(4), EAST_HOUSE));
        // No threat to chase: every guard holds a house the villagers are in, spread over both, busiest first.
        assertThat(orders.guards()).hasSize(6).allMatch(GuardOrder.HoldRally.class::isInstance)
                .extracting(order -> ((GuardOrder.HoldRally) order).rally())
                .containsOnly(EAST_HOUSE, WEST_HOUSE);
    }

    @Test
    void without_shelters_everything_happens_at_the_rally_point_as_before() {
        var defense = new VillageDefense(SETTINGS);
        defense.soundAlarm(NOON);

        var orders = defense.step(situation(List.of(at(1, 20, 0)), List.of(at(50, 0, 0)), List.of(), List.of(), false, NOON));

        assertThat(orders.civilians()).containsExactly(new CivilianOrder.Shelter(id(1), RALLY));
        assertThat(orders.guards()).containsExactly(new GuardOrder.HoldRally(id(50), RALLY));
    }

    @Test
    void a_villager_keeps_going_to_its_refuge_a_while_after_the_danger_is_out_of_reach() {
        var defense = new VillageDefense(SETTINGS);
        var hostile = List.of(at(100, 36, 8));
        defense.step(situation(List.of(at(1, 36, 2)), List.of(), hostile, List.of(EAST_HOUSE), false, NOON));

        var halfway = defense.step(situation(List.of(at(1, 33, -1)), List.of(), List.of(), List.of(EAST_HOUSE), false,
                NOON + 20));
        var muchLater = defense.step(situation(List.of(at(1, 33, -1)), List.of(), List.of(), List.of(EAST_HOUSE), false,
                NOON + 20 + VillageDefense.SHELTER_HOLD_TICKS + 1));

        assertThat(halfway.civilians()).containsExactly(new CivilianOrder.Shelter(id(1), EAST_HOUSE));
        assertThat(muchLater.civilians()).isEmpty();
    }

    @Test
    void calm_days_send_three_guards_on_their_rounds_and_leave_the_others_to_their_vanilla_life() {
        var orders = new VillageDefense(SETTINGS).step(situation(List.of(),
                List.of(at(50, 0, 0), at(51, 1, 0), at(52, 2, 0), at(53, 3, 0)), List.of(), List.of(EAST_HOUSE), false, NOON));

        assertThat(orders.guards()).extracting(order -> order.getClass().getSimpleName())
                .containsExactly("Round", "Round", "Round", "Patrol");
    }

    @Test
    void the_third_guard_walks_the_inner_round_close_to_the_heart_of_the_village() {
        var orders = new GuardTactics(SETTINGS).plan(situation(List.of(),
                List.of(at(50, 0, 0), at(51, 1, 0), at(52, 2, 0)), List.of(), List.of(), false, NOON),
                List.of(), false, new Squad());

        var perimeter = ((GuardOrder.Round) orders.get(0)).waypoint();
        var inner = ((GuardOrder.Round) orders.get(2)).waypoint();
        assertThat(Math.sqrt(perimeter.distanceSquared(RALLY))).isCloseTo(GuardTactics.ROUND_RADIUS, within(1.0));
        assertThat(Math.sqrt(inner.distanceSquared(RALLY))).isCloseTo(GuardTactics.INNER_RADIUS, within(1.0));
    }

    @Test
    void at_night_the_guards_beyond_the_three_rounds_take_turns_walking_and_resting() {
        var guards = List.of(at(50, 0, 0), at(51, 1, 0), at(52, 2, 0), at(53, 3, 0), at(54, 4, 0));
        var tactics = new GuardTactics(SETTINGS);

        var tonight = tactics.plan(situation(List.of(), guards, List.of(), List.of(EAST_HOUSE, WEST_HOUSE), true, NIGHT),
                List.of(), false, new Squad());
        var tomorrowNight = tactics.plan(situation(List.of(), guards, List.of(), List.of(EAST_HOUSE, WEST_HOUSE), true,
                NIGHT + 24_000), List.of(), false, new Squad());

        assertThat(tonight.subList(0, 3)).allMatch(GuardOrder.Round.class::isInstance);
        assertThat(tonight.get(3)).isEqualTo(new GuardOrder.Rest(id(53), EAST_HOUSE));
        assertThat(tonight.get(4)).isInstanceOf(GuardOrder.Round.class);
        assertThat(tomorrowNight.get(3)).isInstanceOf(GuardOrder.Round.class);
        assertThat(tomorrowNight.get(4)).isEqualTo(new GuardOrder.Rest(id(54), EAST_HOUSE));
    }

    @Test
    void a_village_with_a_garrison_sends_its_resting_guards_to_its_bunks_one_each() {
        var guards = List.of(at(50, 0, 0), at(51, 1, 0), at(52, 2, 0), at(53, 3, 0), at(54, 4, 0), at(55, 5, 0),
                at(56, 6, 0));
        var bunks = List.of(pos(-20, 12), pos(-20, 10));
        var tactics = new GuardTactics(SETTINGS);

        var tonight = tactics.plan(situation(List.of(), guards, List.of(), List.of(EAST_HOUSE), true, NIGHT).withBunks(bunks),
                List.of(), false, new Squad());
        var byDay = tactics.plan(situation(List.of(), guards, List.of(), List.of(EAST_HOUSE), false, NOON).withBunks(bunks),
                List.of(), false, new Squad());

        // Guards 53 and 55 rest tonight (54 and 56 walk): each in a bunk of its own, the bunks in order.
        assertThat(tonight).filteredOn(GuardOrder.Rest.class::isInstance)
                .containsExactly(new GuardOrder.Rest(id(53), pos(-20, 10)), new GuardOrder.Rest(id(55), pos(-20, 12)));
        assertThat(tonight).filteredOn(GuardOrder.Round.class::isInstance).hasSize(5);
        assertThat(byDay).noneMatch(GuardOrder.Rest.class::isInstance);
    }

    @Test
    void a_guard_on_its_round_heads_for_the_point_after_the_one_it_reached() {
        var route = GuardTactics.roundRoute(situation(List.of(), List.of(), List.of(), List.of(), true, NIGHT));
        var tactics = new GuardTactics(SETTINGS);

        var atFirst = tactics.plan(situation(List.of(), List.of(new Actor(id(50), route.get(0))), List.of(), List.of(),
                true, NIGHT), List.of(), false, new Squad());
        var atSecond = tactics.plan(situation(List.of(), List.of(new Actor(id(50), route.get(1))), List.of(), List.of(),
                true, NIGHT), List.of(), false, new Squad());

        // A ring around the village, not a walk between houses.
        assertThat(route).hasSize(GuardTactics.ROUND_POINTS).allMatch(point -> Math.abs(
                Math.sqrt(point.distanceSquared(RALLY)) - GuardTactics.ROUND_RADIUS) < 1);
        assertThat(atFirst).containsExactly(new GuardOrder.Round(id(50), route.get(1)));
        assertThat(atSecond).containsExactly(new GuardOrder.Round(id(50), route.get(2)));
    }

    @Test
    void the_perimeter_from_the_watch_replaces_the_plain_ring() {
        var perimeter = List.of(pos(40, 0), pos(0, 40), pos(-40, 0), pos(0, -40));
        var situation = new Situation(RALLY, List.of(), List.of(at(50, 40, 1)), List.of(), Set.of(), List.of(), List.of(),
                false, false, NOON, perimeter, List.of());

        var orders = new GuardTactics(SETTINGS).plan(situation, List.of(), false, new Squad());

        assertThat(orders).containsExactly(new GuardOrder.Round(id(50), pos(0, 40)));
    }

    @Test
    void a_threat_at_night_ends_the_rounds_like_by_day() {
        var orders = new VillageDefense(SETTINGS).step(situation(List.of(at(1, 10, 0)), List.of(at(50, 0, 0)),
                List.of(at(100, 15, 0)), List.of(), true, NIGHT));

        assertThat(orders.guards()).singleElement().isNotInstanceOfAny(GuardOrder.Round.class, GuardOrder.Rest.class);
    }
}
