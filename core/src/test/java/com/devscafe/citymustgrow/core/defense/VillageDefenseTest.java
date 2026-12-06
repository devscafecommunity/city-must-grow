package com.devscafe.citymustgrow.core.defense;

import static com.devscafe.citymustgrow.core.defense.Actors.SETTINGS;
import static com.devscafe.citymustgrow.core.defense.Actors.at;
import static com.devscafe.citymustgrow.core.defense.Actors.id;
import static com.devscafe.citymustgrow.core.defense.Actors.pos;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;
import org.junit.jupiter.api.Test;

/** A whole village defense step: sightings, alert, threat memory, guards and civilians. */
class VillageDefenseTest {

    private static final Position RALLY = pos(0, 0);
    private static final Actor GUARD = at(50, 0, 0);

    private final VillageDefense defense = new VillageDefense(SETTINGS);

    @Test
    void a_villager_in_danger_runs_to_the_rally_point() {
        var orders = defense.step(situation(List.of(at(1, 20, 0)), List.of(GUARD), List.of(at(100, 25, 0)), 0));

        assertThat(orders.civilians()).containsExactly(new CivilianOrder.Shelter(id(1), RALLY));
    }

    @Test
    void villagers_who_hear_the_warning_take_refuge_and_the_others_go_on_with_their_lives() {
        var hearsIt = at(2, 13, 0);
        var outOfEarshot = at(3, 0, 3);
        var orders = defense.step(situation(List.of(at(1, 20, 0), hearsIt, outOfEarshot), List.of(GUARD),
                List.of(at(100, 25, 0)), 0));

        assertThat(orders.civilians()).extracting(CivilianOrder::civilian).containsExactly(id(1), id(2));
    }

    @Test
    void warned_villagers_take_refuge_even_in_a_village_without_guards() {
        var orders = defense.step(situation(List.of(at(1, 20, 0), at(2, 10, 0)), List.of(), List.of(at(100, 30, 0)), 0));

        assertThat(orders.civilians()).containsExactly(new CivilianOrder.Shelter(id(1), RALLY),
                new CivilianOrder.Shelter(id(2), RALLY));
    }

    @Test
    void when_the_rally_point_is_overrun_villagers_flee_away_from_the_threat() {
        var orders = defense.step(situation(List.of(at(1, 2, 0)), List.of(), List.of(at(100, 4, 0)), 0));

        assertThat(orders.civilians()).containsExactly(new CivilianOrder.FleeFrom(id(1), pos(4, 0)));
    }

    @Test
    void the_guards_go_where_the_warning_came_from() {
        var orders = defense.step(situation(List.of(at(1, 20, 0), at(2, 10, 0)), List.of(GUARD),
                List.of(at(100, 30, 0)), 0));

        assertThat(orders.guards()).containsExactly(new GuardOrder.Intercept(id(50), id(100), pos(30, 0)));
        assertThat(defense.threats()).extracting(Threat::id).containsExactly(id(100));
    }

    @Test
    void without_a_chain_of_villagers_the_guards_never_hear_of_it() {
        var orders = defense.step(situation(List.of(at(1, 40, 0)), List.of(GUARD), List.of(at(100, 45, 0)), 0));

        assertThat(orders.guards()).singleElement().isNotInstanceOf(GuardOrder.Intercept.class);
        assertThat(orders.civilians()).extracting(CivilianOrder::civilian).containsExactly(id(1));
    }

    @Test
    void the_guards_keep_hunting_a_threat_the_villagers_lost_sight_of() {
        defense.step(situation(List.of(at(1, 20, 0), at(2, 10, 0)), List.of(GUARD), List.of(at(100, 30, 0)), 0));

        var orders = defense.step(situation(List.of(at(1, 0, 2), at(2, 0, 3)), List.of(GUARD),
                List.of(at(100, 40, 0)), 20));

        assertThat(orders.guards()).containsExactly(new GuardOrder.Intercept(id(50), id(100), pos(30, 0)));
    }

    @Test
    void an_alarm_gathers_every_villager_at_the_rally_point_for_a_while() {
        defense.soundAlarm(100);
        var civilians = List.of(at(1, 20, 0), at(2, -30, 5));

        var during = defense.step(situation(civilians, List.of(at(50, 9, 9)), List.of(), 100 + SETTINGS.alarmTicks()));
        assertThat(during.civilians()).containsExactly(
                new CivilianOrder.Shelter(id(1), RALLY), new CivilianOrder.Shelter(id(2), RALLY));
        assertThat(during.guards()).containsExactly(new GuardOrder.HoldRally(id(50), RALLY));

        var after = defense.step(situation(civilians, List.of(at(50, 9, 9)), List.of(), 101 + SETTINGS.alarmTicks()));
        assertThat(after.civilians()).isEmpty();
        assertThat(defense.alarmed(101 + SETTINGS.alarmTicks())).isFalse();
    }

    @Test
    void a_raid_is_an_alarm_for_as_long_as_it_lasts() {
        var civilians = List.of(at(1, 20, 0));
        var raid = new Situation(RALLY, civilians, List.of(GUARD), List.of(), true, 5_000);

        assertThat(defense.step(raid).civilians()).containsExactly(new CivilianOrder.Shelter(id(1), RALLY));
        assertThat(defense.alarmed(5_000)).isTrue();
    }

    @Test
    void orders_are_listed_by_id() {
        var orders = defense.step(situation(List.of(at(2, 21, 0), at(1, 20, 1)), List.of(at(51, 2, 0), GUARD),
                List.of(at(100, 25, 0)), 0));

        assertThat(orders.civilians()).extracting(CivilianOrder::civilian).containsExactly(id(1), id(2));
        assertThat(orders.guards()).extracting(GuardOrder::guard).containsExactly(id(50), id(51));
    }

    @Test
    void guards_do_not_chase_a_threat_beyond_the_leash_and_stay_with_the_villagers() {
        var far = settings(new DefenseSettings.Limits(40, 32, 6));
        var orders = new VillageDefense(far).step(situation(List.of(at(1, 30, 0)), List.of(GUARD),
                List.of(at(100, 45, 0)), 0));

        assertThat(orders.guards()).noneMatch(order -> order instanceof GuardOrder.Intercept);
        var near = new VillageDefense(far).step(situation(List.of(at(1, 20, 0), at(2, 10, 0)), List.of(GUARD),
                List.of(at(101, 30, 0)), 0));
        assertThat(near.guards()).anyMatch(order -> order instanceof GuardOrder.Intercept);
    }

    @Test
    void a_guard_that_strayed_past_the_leash_is_called_back() {
        var limits = settings(new DefenseSettings.Limits(40, 32, 6));
        var orders = new VillageDefense(limits).step(situation(List.of(), List.of(at(50, 60, 0)), List.of(), 0));

        assertThat(orders.guards()).containsExactly(new GuardOrder.HoldRally(id(50), RALLY));
    }

    @Test
    void only_the_nearest_hostiles_are_reacted_to_in_one_step() {
        var capped = settings(new DefenseSettings.Limits(96, 2, 6));
        var hostiles = List.of(at(100, 30, 0), at(101, 31, 0), at(102, 32, 0), at(103, 33, 0));
        var defense = new VillageDefense(capped);
        defense.step(situation(List.of(at(1, 20, 0), at(2, 10, 0)), List.of(GUARD), hostiles, 0));

        assertThat(defense.threats()).extracting(Threat::id).containsExactly(id(100), id(101));
    }

    @Test
    void a_warning_is_passed_on_only_a_limited_number_of_times() {
        var oneHop = new AlertNetwork(settings(new DefenseSettings.Limits(96, 32, 1)));
        var chain = List.of(at(1, 0, 0), at(2, 10, 0), at(3, 20, 0), at(4, 30, 0));
        var alert = oneHop.propagate(chain, List.of(), List.of(at(100, -14, 0)));

        assertThat(alert.alertedCivilians()).containsExactlyInAnyOrder(id(1), id(2));
        var unlimited = new AlertNetwork(settings(new DefenseSettings.Limits(96, 32, 9)))
                .propagate(chain, List.of(), List.of(at(100, -14, 0)));
        assertThat(unlimited.alertedCivilians()).hasSize(4);
    }

    private static DefenseSettings settings(DefenseSettings.Limits limits) {
        var base = SETTINGS;
        return new DefenseSettings(base.sightRadius(), base.relayRadius(), base.dangerRadius(), base.threatMemoryTicks(),
                base.squadThreshold(), base.musterRadius(), base.alarmTicks(), base.utilityRange(),
                base.watchtowerSightRadius(), base.reinforceRadius(), limits);
    }

    private static Situation situation(List<Actor> civilians, List<Actor> guards, List<Actor> hostiles, long now) {
        return new Situation(RALLY, civilians, guards, hostiles, false, now);
    }
}
