package com.devscafe.citymustgrow.core.defense;

import static com.devscafe.citymustgrow.core.defense.Actors.SETTINGS;
import static com.devscafe.citymustgrow.core.defense.Actors.at;
import static com.devscafe.citymustgrow.core.defense.Actors.id;
import static com.devscafe.citymustgrow.core.defense.Actors.pos;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;
import org.junit.jupiter.api.Test;

/** The village's Utility AI for its guards; the rally point is the village center (0, 0). */
class GuardTacticsTest {

    private static final Position RALLY = pos(0, 0);

    private final GuardTactics tactics = new GuardTactics(SETTINGS);
    private final Squad squad = new Squad();

    @Test
    void with_nothing_to_fear_two_guards_walk_the_perimeter_one_each_way() {
        var orders = plan(List.of(at(50, 24, 0), at(51, 24, 0)), List.of(), List.of(), false);

        assertThat(orders).hasSize(2).allMatch(GuardOrder.Round.class::isInstance);
        var one = ((GuardOrder.Round) orders.get(0)).waypoint();
        var other = ((GuardOrder.Round) orders.get(1)).waypoint();
        assertThat(one.z()).isPositive();
        assertThat(other.z()).isNegative();
    }

    @Test
    void a_lone_guard_intercepts_the_threat() {
        var orders = plan(List.of(at(50, 0, 0)), List.of(), List.of(threat(100, 20, 0)), false);

        assertThat(orders).containsExactly(new GuardOrder.Intercept(id(50), id(100), pos(20, 0)));
    }

    @Test
    void one_guard_always_stays_with_the_civilians() {
        var nearRally = at(51, 2, 0);
        var forward = at(50, 15, 0);
        var orders = plan(List.of(forward, nearRally), List.of(), List.of(threat(100, 30, 0)), false);

        assertThat(orders).containsExactly(
                new GuardOrder.Intercept(id(50), id(100), pos(30, 0)),
                new GuardOrder.HoldRally(id(51), RALLY));
    }

    @Test
    void a_far_threat_is_still_hunted_while_another_guard_holds_the_rally_point() {
        var orders = plan(List.of(at(50, 0, -2), at(51, 0, 2)), List.of(), List.of(threat(100, 42, 0)), false);

        assertThat(orders).containsExactly(
                new GuardOrder.HoldRally(id(50), RALLY),
                new GuardOrder.Intercept(id(51), id(100), pos(42, 0)));
    }

    @Test
    void the_threat_closest_to_the_village_comes_first() {
        var guard = at(50, 0, 20);
        var orders = plan(List.of(guard), List.of(), List.of(threat(100, 0, 30), threat(101, 0, 10)), false);

        assertThat(orders).containsExactly(new GuardOrder.Intercept(id(50), id(101), pos(0, 10)));
    }

    @Test
    void exposed_villagers_get_an_escort_from_spare_guards() {
        var exposed = at(1, 24, 0);
        var orders = plan(List.of(at(50, 1, 0), at(51, 20, 0), at(52, 22, 2)), List.of(exposed),
                List.of(threat(100, 30, 0)), false);

        assertThat(orders).hasSize(3).contains(new GuardOrder.HoldRally(id(50), RALLY));
        assertThat(orders).filteredOn(GuardOrder.Intercept.class::isInstance).hasSize(1);
        // The villager runs home (west); the guard covers it from the threat, a step east of it.
        assertThat(orders).filteredOn(GuardOrder.Escort.class::isInstance).singleElement()
                .extracting(order -> ((GuardOrder.Escort) order).civilian(), order -> ((GuardOrder.Escort) order).at())
                .containsExactly(id(1), pos(26, 0));
    }

    @Test
    void the_guard_at_the_rally_point_stays_rather_than_one_out_on_its_round() {
        // One guard at the center, the other on the far side of the ring, away from the threat.
        var orders = plan(List.of(at(50, -24, 0), at(51, 1, 0)), List.of(), List.of(threat(100, 42, 0)), false);

        assertThat(orders).contains(new GuardOrder.HoldRally(id(51), RALLY));
    }

    @Test
    void a_guard_covers_the_way_home_where_a_threat_lies_beside_it() {
        // The villager is far from the threat, but its way home (x 30 to 0) passes 4 blocks from it.
        var fleeing = at(1, 30, 0);
        // One guard holds the rally point, one goes for the threat, the third covers the way.
        var orders = plan(List.of(at(50, 1, 0), at(51, 2, 0), at(52, 3, 0)), List.of(fleeing),
                List.of(threat(100, 15, 4)), false);

        assertThat(orders).filteredOn(GuardOrder.Escort.class::isInstance).singleElement()
                .extracting(order -> ((GuardOrder.Escort) order).at())
                .isEqualTo(pos(15, 2));
    }

    @Test
    void a_villager_in_danger_gets_one_escort_not_a_crowd() {
        var guards = List.of(at(50, 1, 0), at(51, 33, 1), at(52, 33, -1), at(53, 34, 2), at(54, 34, -2));
        var orders = plan(guards, List.of(at(1, 34, 0)), List.of(threat(100, 40, 0)), false);

        assertThat(orders).filteredOn(GuardOrder.Escort.class::isInstance).hasSize(1);
    }

    @Test
    void ties_between_threats_break_by_id() {
        var orders = plan(List.of(at(50, 0, 0)), List.of(), List.of(threat(101, 20, 0), threat(100, -20, 0)), false);

        assertThat(orders).containsExactly(new GuardOrder.Intercept(id(50), id(100), pos(-20, 0)));
    }

    @Test
    void under_alarm_a_lone_guard_holds_the_rally_point() {
        var orders = plan(List.of(at(50, 20, 20)), List.of(), List.of(), true);

        assertThat(orders).containsExactly(new GuardOrder.HoldRally(id(50), RALLY));
    }

    @Test
    void under_alarm_at_least_a_third_of_the_guards_hold_the_rally_point() {
        var guards = IntStream.range(0, 6).mapToObj(n -> at(50 + n, 10 * n, 0)).toList();
        var orders = plan(guards, List.of(), List.of(threat(100, 40, 40), threat(101, -40, 40)), true);

        assertThat(orders).filteredOn(GuardOrder.HoldRally.class::isInstance).hasSizeGreaterThanOrEqualTo(2);
    }

    @Test
    void a_single_threat_needs_no_muster() {
        var orders = plan(List.of(at(50, 1, 0), at(51, 10, 0), at(52, 10, 20)), List.of(),
                List.of(threat(100, 40, 0)), false);

        assertThat(orders).noneMatch(GuardOrder.Muster.class::isInstance);
    }

    @Test
    void against_several_threats_the_squad_musters_before_attacking() {
        var reserve = at(50, 1, 0);
        var threats = List.of(threat(100, 40, 0), threat(101, 40, 10));

        var mustering = plan(List.of(reserve, at(51, 10, 0), at(52, 10, 20)), List.of(), threats, false);

        assertThat(mustering).containsExactly(
                new GuardOrder.HoldRally(id(50), RALLY),
                new GuardOrder.Muster(id(51), pos(10, 0)),
                new GuardOrder.Muster(id(52), pos(10, 0)));
        assertThat(squad.phase()).isEqualTo(Squad.Phase.MUSTER);

        var together = plan(List.of(reserve, at(51, 10, 0), at(52, 12, 2)), List.of(), threats, false);

        assertThat(together).containsExactly(
                new GuardOrder.HoldRally(id(50), RALLY),
                new GuardOrder.Intercept(id(51), id(100), pos(40, 0)),
                new GuardOrder.Intercept(id(52), id(100), pos(40, 0)));
        assertThat(squad.phase()).isEqualTo(Squad.Phase.ENGAGED);
    }

    @Test
    void an_engaged_squad_keeps_fighting_when_the_melee_spreads_it_out() {
        var threats = List.of(threat(100, 40, 0), threat(101, 40, 10));
        plan(List.of(at(50, 1, 0), at(51, 10, 0), at(52, 12, 2)), List.of(), threats, false);

        var spread = plan(List.of(at(50, 1, 0), at(51, 38, 0), at(52, 20, 20)), List.of(), threats, false);

        assertThat(spread).noneMatch(GuardOrder.Muster.class::isInstance);
        assertThat(squad.phase()).isEqualTo(Squad.Phase.ENGAGED);
    }

    @Test
    void the_squad_stands_down_when_the_threats_are_gone() {
        var threats = List.of(threat(100, 40, 0), threat(101, 40, 10));
        plan(List.of(at(50, 1, 0), at(51, 10, 0), at(52, 12, 2)), List.of(), threats, false);

        plan(List.of(at(50, 1, 0), at(51, 10, 0), at(52, 12, 2)), List.of(), List.of(), false);

        assertThat(squad.phase()).isEqualTo(Squad.Phase.MUSTER);
    }

    @Test
    void the_plan_does_not_depend_on_scan_order() {
        var guards = new ArrayList<>(List.of(at(50, 1, 0), at(51, 10, 0), at(52, 12, 2), at(53, -5, 7)));
        var civilians = new ArrayList<>(List.of(at(1, 35, 3), at(2, -2, 1)));
        var threats = new ArrayList<>(List.of(threat(100, 40, 0), threat(101, 40, 10), threat(102, -30, 0)));
        var first = new GuardTactics(SETTINGS).plan(situation(guards, civilians, false), threats, false, new Squad());

        Collections.reverse(guards);
        Collections.reverse(civilians);
        Collections.reverse(threats);
        var second = new GuardTactics(SETTINGS).plan(situation(guards, civilians, false), threats, false, new Squad());

        assertThat(second).isEqualTo(first);
    }

    @Property
    void every_guard_gets_one_order_and_someone_always_stays_with_the_civilians(
            @ForAll @Size(min = 2, max = 8) List<@IntRange(min = -48, max = 48) Integer> guardXs,
            @ForAll @Size(min = 1, max = 5) List<@IntRange(min = -48, max = 48) Integer> threatXs,
            @ForAll @IntRange(min = -48, max = 48) int civilianX,
            @ForAll boolean alarm) {
        var guards = IntStream.range(0, guardXs.size()).mapToObj(n -> at(50 + n, guardXs.get(n), n)).toList();
        var threats = IntStream.range(0, threatXs.size()).mapToObj(n -> threat(100 + n, threatXs.get(n), 3 * n)).toList();

        var orders = new GuardTactics(SETTINGS).plan(situation(guards, List.of(at(1, civilianX, 0)), alarm),
                threats, alarm, new Squad());

        assertThat(orders).extracting(GuardOrder::guard)
                .containsExactlyElementsOf(guards.stream().map(Actor::id).sorted().toList());
        assertThat(orders).anyMatch(GuardOrder.HoldRally.class::isInstance);
    }

    @Test
    void a_village_whose_last_guard_fell_plans_nothing_and_does_not_fail() {
        // The crash of the first playtest: an iron golem (the only guard) died with a threat still known.
        var threats = List.of(threat(100, 10, 0));

        assertThat(new GuardTactics(SETTINGS).plan(situation(List.of(), List.of(at(1, 5, 0)), false), threats, false,
                new Squad())).isEmpty();
        assertThat(new GuardTactics(SETTINGS).plan(situation(List.of(), List.of(at(1, 5, 0)), true), threats, true,
                new Squad())).isEmpty();
    }

    @Test
    void a_melee_unsafe_threat_is_never_intercepted() {
        var guard = at(50, 1, 0);
        var creeper = threat(100, 10, 0);
        var situation = new Situation(RALLY, List.of(), List.of(guard), List.of(), Set.of(id(100)), false, 0);

        var orders = tactics.plan(situation, List.of(creeper), false, squad);

        assertThat(orders).containsExactly(new GuardOrder.HoldRally(id(50), RALLY));
    }

    @Test
    void guards_still_intercept_other_threats_while_ignoring_a_melee_unsafe_one() {
        var guard = at(50, 20, 0);
        var creeper = threat(100, 20, 0);
        var zombie = threat(101, 25, 0);
        var situation = new Situation(RALLY, List.of(), List.of(guard), List.of(), Set.of(id(100)), false, 0);

        var orders = tactics.plan(situation, List.of(creeper, zombie), false, squad);

        assertThat(orders).containsExactly(new GuardOrder.Intercept(id(50), id(101), pos(25, 0)));
    }

    @Test
    void a_squad_never_targets_a_melee_unsafe_threat_even_with_several_threats_known() {
        var reserve = at(50, 1, 0);
        var threats = List.of(threat(100, 40, 0), threat(101, 40, 10));
        var situation = new Situation(RALLY, List.of(), List.of(reserve, at(51, 10, 0), at(52, 12, 2)), List.of(),
                Set.of(id(100)), false, 0);

        var orders = tactics.plan(situation, threats, false, squad);

        assertThat(orders).noneMatch(order -> order instanceof GuardOrder.Intercept intercept
                && intercept.threat().equals(id(100)));
        assertThat(orders).filteredOn(GuardOrder.Intercept.class::isInstance)
                .allSatisfy(order -> assertThat(((GuardOrder.Intercept) order).threat()).isEqualTo(id(101)));
    }

    private List<GuardOrder> plan(List<Actor> guards, List<Actor> civilians, List<Threat> threats, boolean alarm) {
        return tactics.plan(situation(guards, civilians, alarm), threats, alarm, squad);
    }

    private static Situation situation(List<Actor> guards, List<Actor> civilians, boolean raid) {
        return new Situation(RALLY, civilians, guards, List.of(), raid, 0);
    }

    private static Threat threat(int n, int x, int z) {
        return new Threat(id(n), pos(x, z), 0);
    }
}
