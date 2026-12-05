package com.devscafe.citymustgrow.core.defense;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GuardCommitmentTest {

    private static final UUID GUARD = new UUID(0, 1);
    private static final UUID ORC = new UUID(0, 10);
    private static final UUID HUSK = new UUID(0, 11);
    private static final Position HERE = new Position(0, 64, 0);

    private final GuardCommitment commitment = new GuardCommitment(40);

    private static Situation situation() {
        return situationWith(List.of(new Actor(GUARD, HERE)));
    }

    private static Situation situationWith(List<Actor> guards) {
        return new Situation(HERE, List.of(), guards, List.of(), java.util.Set.of(), List.of(), List.of(), false, false,
                0, List.of(), List.of());
    }

    private static List<Threat> threats(UUID... ids) {
        return java.util.Arrays.stream(ids).map(id -> new Threat(id, HERE, 0)).toList();
    }

    private static GuardOrder intercept(UUID threat) {
        return new GuardOrder.Intercept(GUARD, threat, HERE);
    }

    @Test
    void a_guard_keeps_its_target_for_the_minimum_even_when_another_scores_higher() {
        commitment.apply(0, List.of(intercept(ORC)), situation(), threats(ORC, HUSK));

        var orders = commitment.apply(10, List.of(intercept(HUSK)), situation(), threats(ORC, HUSK));

        assertThat(orders).containsExactly(intercept(ORC));
        assertThat(commitment.why(GUARD)).hasValueSatisfying(text -> assertThat(text).contains("keeps intercept"));
    }

    @Test
    void after_the_minimum_the_guard_may_change_its_mind() {
        commitment.apply(0, List.of(intercept(ORC)), situation(), threats(ORC, HUSK));

        var orders = commitment.apply(40, List.of(intercept(HUSK)), situation(), threats(ORC, HUSK));

        assertThat(orders).containsExactly(intercept(HUSK));
    }

    @Test
    void a_target_that_is_gone_releases_the_guard_at_once() {
        commitment.apply(0, List.of(intercept(ORC)), situation(), threats(ORC, HUSK));

        var orders = commitment.apply(5, List.of(intercept(HUSK)), situation(), threats(HUSK));

        assertThat(orders).containsExactly(intercept(HUSK));
    }

    @Test
    void calm_orders_never_hold_a_guard_back_from_a_real_job() {
        commitment.apply(0, List.of(new GuardOrder.Patrol(GUARD)), situation(), threats());

        var orders = commitment.apply(1, List.of(intercept(ORC)), situation(), threats(ORC));

        assertThat(orders).containsExactly(intercept(ORC));
    }

    @Test
    void replaying_the_same_scores_flips_far_less_than_the_raw_orders_would() {
        long flips = 0;
        long rawFlips = 0;
        UUID last = null;
        UUID rawLast = null;
        for (long tick = 0; tick < 400; tick += 5) {
            var target = tick / 5 % 2 == 0 ? ORC : HUSK; // scores alternate every step
            rawFlips += rawLast != null && !rawLast.equals(target) ? 1 : 0;
            rawLast = target;
            var order = (GuardOrder.Intercept) commitment.apply(tick, List.of(intercept(target)), situation(),
                    threats(ORC, HUSK)).getFirst();
            flips += last != null && !last.equals(order.threat()) ? 1 : 0;
            last = order.threat();
        }

        assertThat(rawFlips).isEqualTo(79);
        assertThat(flips).isLessThanOrEqualTo(400 / 40);
    }

    @Test
    void a_guard_that_left_is_forgotten() {
        commitment.apply(0, List.of(intercept(ORC)), situation(), threats(ORC));
        var empty = situationWith(List.of());

        commitment.apply(1, List.of(), empty, threats(ORC));

        assertThat(commitment.known()).isEmpty();
    }
}
