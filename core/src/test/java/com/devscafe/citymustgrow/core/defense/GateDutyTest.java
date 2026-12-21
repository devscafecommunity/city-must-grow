package com.devscafe.citymustgrow.core.defense;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GateDutyTest {

    private static final Position GATE_A = new Position(10, 0, 0);
    private static final Position GATE_B = new Position(-10, 0, 0);
    private static final UUID GUARD_1 = new UUID(0, 1);
    private static final UUID GUARD_2 = new UUID(0, 2);
    private static final UUID GUARD_3 = new UUID(0, 3);

    private static Actor at(UUID id, Position position) {
        return new Actor(id, position);
    }

    @Test
    void no_gates_changes_nothing() {
        var orders = List.<GuardOrder>of(new GuardOrder.Patrol(GUARD_1));
        var guards = List.of(at(GUARD_1, new Position(0, 0, 0)));

        assertThat(GateDuty.apply(orders, guards, List.of())).isEqualTo(orders);
    }

    @Test
    void an_unwatched_gate_gets_the_nearest_free_guard_as_its_sentinel() {
        var guards = List.of(at(GUARD_1, new Position(100, 0, 0)), at(GUARD_2, new Position(11, 0, 0)));
        var orders = List.<GuardOrder>of(new GuardOrder.Patrol(GUARD_1), new GuardOrder.Patrol(GUARD_2));

        var result = GateDuty.apply(orders, guards, List.of(GATE_A));

        assertThat(result).contains(new GuardOrder.Post(GUARD_2, GATE_A));
        assertThat(result).filteredOn(order -> order.guard().equals(GUARD_1)).first()
                .as("the farther guard keeps its own order").isEqualTo(new GuardOrder.Patrol(GUARD_1));
    }

    @Test
    void a_gate_already_watched_gets_no_extra_sentinel() {
        var guards = List.of(at(GUARD_1, new Position(100, 0, 0)));
        var orders = List.<GuardOrder>of(new GuardOrder.Post(GUARD_1, new Position(GATE_A.x() + 1, 0, 0)));

        assertThat(GateDuty.apply(orders, guards, List.of(GATE_A))).isEqualTo(orders);
    }

    @Test
    void every_gate_gets_its_own_sentinel_when_there_are_guards_enough() {
        var guards = List.of(at(GUARD_1, new Position(9, 0, 0)), at(GUARD_2, new Position(-9, 0, 0)),
                at(GUARD_3, new Position(0, 0, 0)));
        var orders = List.<GuardOrder>of(new GuardOrder.Patrol(GUARD_1), new GuardOrder.Patrol(GUARD_2),
                new GuardOrder.Patrol(GUARD_3));

        var result = GateDuty.apply(orders, guards, List.of(GATE_A, GATE_B));

        assertThat(result).contains(new GuardOrder.Post(GUARD_1, GATE_A), new GuardOrder.Post(GUARD_2, GATE_B));
    }

    @Test
    void a_guard_chasing_a_threat_or_escorting_is_never_pulled_off_it_for_a_gate() {
        var guards = List.of(at(GUARD_1, new Position(10, 0, 1)));
        var threat = UUID.randomUUID();
        var intercept = new GuardOrder.Intercept(GUARD_1, threat, new Position(50, 0, 50));
        var orders = List.<GuardOrder>of(intercept);

        var result = GateDuty.apply(orders, guards, List.of(GATE_A));

        assertThat(result).as("the only guard is fighting: the gate goes unwatched rather than lose that")
                .containsExactly(intercept);
    }

    @Test
    void more_gates_than_free_guards_leaves_the_rest_unwatched() {
        var guards = List.of(at(GUARD_1, new Position(0, 0, 0)));
        var orders = List.<GuardOrder>of(new GuardOrder.Patrol(GUARD_1));

        var result = GateDuty.apply(orders, guards, List.of(GATE_A, GATE_B));

        assertThat(result).hasSize(1);
        assertThat(result.getFirst()).isInstanceOf(GuardOrder.Post.class);
    }

    /**
     * A guard answering the alarm (gathered with the villagers at the rally) must never be turned
     * into a gate sentinel instead: the village is left unwatched at its gate sooner than it loses
     * the one guard holding the center during a raid.
     */
    @Test
    void a_guard_holding_the_alarm_rally_is_never_pulled_off_it_for_a_gate() {
        var guards = List.of(at(GUARD_1, new Position(10, 0, 1)));
        var holdRally = new GuardOrder.HoldRally(GUARD_1, new Position(50, 0, 50));
        var orders = List.<GuardOrder>of(holdRally);

        var result = GateDuty.apply(orders, guards, List.of(GATE_A));

        assertThat(result).as("the only guard holds the rally: the gate goes unwatched rather than lose that")
                .containsExactly(holdRally);
    }

    /** An archer already holding a tower post is never pulled down to watch a gate instead. */
    @Test
    void an_archer_holding_a_tower_post_is_never_pulled_off_it_for_a_gate() {
        var guards = List.of(at(GUARD_1, new Position(10, 0, 1)));
        var towerPost = new GuardOrder.Post(GUARD_1, new Position(50, 0, 50));
        var orders = List.<GuardOrder>of(towerPost);

        var result = GateDuty.apply(orders, guards, List.of(GATE_A));

        assertThat(result).as("the only guard holds its tower: the gate goes unwatched rather than lose that")
                .containsExactly(towerPost);
    }

    /** A guard walking the night round is never pulled off it for a gate. */
    @Test
    void a_guard_walking_the_round_is_never_pulled_off_it_for_a_gate() {
        var guards = List.of(at(GUARD_1, new Position(10, 0, 1)));
        var round = new GuardOrder.Round(GUARD_1, new Position(50, 0, 50));
        var orders = List.<GuardOrder>of(round);

        assertThat(GateDuty.apply(orders, guards, List.of(GATE_A))).containsExactly(round);
    }

    /** A guard resting off duty is never pulled off it for a gate. */
    @Test
    void a_resting_guard_is_never_pulled_off_it_for_a_gate() {
        var guards = List.of(at(GUARD_1, new Position(10, 0, 1)));
        var rest = new GuardOrder.Rest(GUARD_1, new Position(50, 0, 50));
        var orders = List.<GuardOrder>of(rest);

        assertThat(GateDuty.apply(orders, guards, List.of(GATE_A))).containsExactly(rest);
    }

    /** A guard mustering with the squad is never pulled off it for a gate. */
    @Test
    void a_mustering_guard_is_never_pulled_off_it_for_a_gate() {
        var guards = List.of(at(GUARD_1, new Position(10, 0, 1)));
        var muster = new GuardOrder.Muster(GUARD_1, new Position(50, 0, 50));
        var orders = List.<GuardOrder>of(muster);

        assertThat(GateDuty.apply(orders, guards, List.of(GATE_A))).containsExactly(muster);
    }

    /** A guard escorting a villager to safety (e.g. lent to a neighbour) is never pulled off it. */
    @Test
    void an_escorting_guard_is_never_pulled_off_it_for_a_gate() {
        var guards = List.of(at(GUARD_1, new Position(10, 0, 1)));
        var civilian = UUID.randomUUID();
        var escort = new GuardOrder.Escort(GUARD_1, civilian, new Position(50, 0, 50));
        var orders = List.<GuardOrder>of(escort);

        assertThat(GateDuty.apply(orders, guards, List.of(GATE_A))).containsExactly(escort);
    }

    /**
     * A guard already doing nothing more than watch a DIFFERENT gate (plain breach patrol, GateDuty's
     * own earlier assignment) is still fair game: it may be moved to the one gate that needs a
     * sentinel more urgently than the one it already covers, so a village is never left with two
     * gates needing a single spare guard between them.
     */
    @Test
    void a_guard_already_watching_a_gate_can_still_be_moved_to_cover_another_gate() {
        var guards = List.of(at(GUARD_1, new Position(GATE_B.x(), 0, 0)));
        var existingGatePost = new GuardOrder.Post(GUARD_1, GATE_B);
        var orders = List.<GuardOrder>of(existingGatePost);

        var result = GateDuty.apply(orders, guards, List.of(GATE_A, GATE_B));

        assertThat(result).as("the only guard is moved to the gate that still needs one; the other goes unwatched")
                .containsExactly(new GuardOrder.Post(GUARD_1, GATE_A));
    }
}
