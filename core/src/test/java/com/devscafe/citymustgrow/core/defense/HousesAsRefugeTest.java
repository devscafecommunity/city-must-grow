package com.devscafe.citymustgrow.core.defense;

import static com.devscafe.citymustgrow.core.defense.Actors.SETTINGS;
import static com.devscafe.citymustgrow.core.defense.Actors.at;
import static com.devscafe.citymustgrow.core.defense.Actors.id;
import static com.devscafe.citymustgrow.core.defense.Actors.pos;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Sixth playtest: villagers hide in the houses at the heart of the village, not in its square, and
 * one already inside a house stays in while hostiles are round it.
 */
class HousesAsRefugeTest {
    private static final Position RALLY = pos(0, 0);
    private static final Position INNER = pos(6, 0);
    private static final Position NEXT = pos(0, -10);
    private static final Position MIDDLE = pos(-18, 0);
    private static final Position OUTER = pos(40, 0);
    private static final List<Position> HOUSES = List.of(OUTER, MIDDLE, NEXT, INNER);
    private static final long NOON = 6_000;

    private static Situation situation(List<Actor> civilians, List<Actor> hostiles, List<Position> shelters,
                                       Map<UUID, Position> indoors) {
        return new Situation(RALLY, civilians, List.of(), hostiles, Set.of(), List.of(), shelters, false, false, NOON,
                List.of(), List.of(), List.of(), Set.of(), indoors);
    }

    private static List<CivilianOrder> alarmed(Situation situation) {
        var defense = new VillageDefense(SETTINGS);
        defense.soundAlarm(NOON);
        return defense.step(situation).civilians();
    }

    @Test
    void the_keep_is_the_houses_nearest_the_heart_of_the_village_enough_for_its_villagers() {
        var few = situation(List.of(at(1, 0, 0)), List.of(), HOUSES, Map.of());
        var many = situation(List.of(at(1, 0, 0), at(2, 0, 0), at(3, 0, 0), at(4, 0, 0), at(5, 0, 0), at(6, 0, 0),
                at(7, 0, 0), at(8, 0, 0), at(9, 0, 0)), List.of(), HOUSES, Map.of());

        assertThat(Refuges.keep(few)).containsExactly(INNER, NEXT);
        assertThat(Refuges.keep(many)).containsExactly(INNER, NEXT, MIDDLE);
    }

    @Test
    void under_alarm_a_villager_by_an_outer_house_still_makes_for_the_keep() {
        var orders = alarmed(situation(List.of(at(1, 38, 3)), List.of(), HOUSES, Map.of()));

        assertThat(orders).containsExactly(new CivilianOrder.Shelter(id(1), INNER));
    }

    @Test
    void nobody_is_sent_to_the_square_while_the_village_has_a_house() {
        var orders = alarmed(situation(List.of(at(1, 1, 1), at(2, -30, 0), at(3, 0, -12)), List.of(), HOUSES, Map.of()));

        assertThat(orders).extracting(order -> ((CivilianOrder.Shelter) order).rally()).doesNotContain(RALLY)
                .containsExactly(INNER, NEXT, NEXT);
    }

    @Test
    void with_the_keep_under_siege_the_villager_takes_the_nearest_safe_house_anywhere() {
        var hostiles = List.of(at(100, 6, 3), at(101, 2, -10));
        var orders = alarmed(situation(List.of(at(1, 30, 0)), hostiles, HOUSES, Map.of()));

        assertThat(orders).containsExactly(new CivilianOrder.Shelter(id(1), OUTER));
    }

    @Test
    void a_villager_at_home_stays_in_while_hostiles_are_round_its_house_even_under_alarm() {
        var besieged = situation(List.of(at(1, 40, 1)), List.of(at(100, 44, 4)), HOUSES, Map.of(id(1), OUTER));

        assertThat(alarmed(besieged)).containsExactly(new CivilianOrder.Shelter(id(1), OUTER));
        assertThat(new VillageDefense(SETTINGS).step(besieged).civilians())
                .containsExactly(new CivilianOrder.Shelter(id(1), OUTER));
    }

    @Test
    void the_same_villager_caught_out_of_doors_runs_for_a_safe_house() {
        var outside = situation(List.of(at(1, 40, 1)), List.of(at(100, 44, 4)), HOUSES, Map.of());

        assertThat(new VillageDefense(SETTINGS).step(outside).civilians())
                .containsExactly(new CivilianOrder.Shelter(id(1), INNER));
    }

    @Test
    void a_villager_at_home_with_the_way_clear_leaves_for_the_keep_only_when_the_alarm_sounds() {
        var atHome = situation(List.of(at(1, 40, 1)), List.of(), HOUSES, Map.of(id(1), OUTER));

        assertThat(new VillageDefense(SETTINGS).step(atHome).civilians()).isEmpty();
        assertThat(alarmed(atHome)).containsExactly(new CivilianOrder.Shelter(id(1), INNER));
    }

    @Test
    void a_villager_whose_home_is_in_the_keep_stays_there_under_alarm() {
        var atHome = situation(List.of(at(1, 1, -9)), List.of(), HOUSES, Map.of(id(1), NEXT));

        assertThat(alarmed(atHome)).containsExactly(new CivilianOrder.Shelter(id(1), NEXT));
    }

    @Test
    void a_villager_at_home_that_hears_the_warning_stays_in_instead_of_crossing_the_village() {
        // The hostile is seen by villager 2, out in the field; villager 1, at home near it, hears of it.
        var situation = situation(List.of(at(1, 40, 1), at(2, 48, 0)), List.of(at(100, 60, 0)), HOUSES,
                Map.of(id(1), OUTER));

        var orders = new VillageDefense(SETTINGS).step(situation).civilians();

        assertThat(orders).contains(new CivilianOrder.Shelter(id(1), OUTER));
    }

    @Test
    void the_guards_cover_a_villagers_way_to_its_house_not_to_the_square() {
        // The villager runs east to the outer house and a creeper (nobody's melee target) stands by that
        // way, far from the way to the square: the guard covers the way the villager really takes.
        var situation = new Situation(RALLY, List.of(at(1, 20, 0)), List.of(at(50, 22, 0), at(51, 0, 0)),
                List.of(at(100, 30, 7)), Set.of(id(100)), List.of(), List.of(OUTER), false, false, NOON);

        var orders = new VillageDefense(SETTINGS).step(situation);

        assertThat(orders.civilians()).containsExactly(new CivilianOrder.Shelter(id(1), OUTER));
        assertThat(orders.guards()).contains(new GuardOrder.Escort(id(50), id(1), pos(30, 2)));
    }
}
