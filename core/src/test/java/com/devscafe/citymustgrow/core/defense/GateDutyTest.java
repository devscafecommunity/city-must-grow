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
}
