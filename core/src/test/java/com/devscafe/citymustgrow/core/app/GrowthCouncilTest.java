package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.sim.VillageSimulator;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GrowthCouncilTest {

    private static final long DAY = VillageSimulator.TICKS_PER_DAY;
    private static final long SETTLE = GrowthCouncil.SETTLE_TICKS;
    private static final VillageId A = new VillageId(new UUID(0, 1));
    private static final VillageId B = new VillageId(new UUID(0, 2));

    private final GrowthCouncil council = new GrowthCouncil();

    @Test
    void a_village_first_meets_the_day_it_is_seen_once_settled_and_then_once_a_day() {
        assertThat(council.meets(A, 5 * DAY + 100)).isFalse();
        assertThat(council.meets(A, 5 * DAY + 100 + SETTLE - 1)).isFalse();
        assertThat(council.meets(A, 5 * DAY + 100 + SETTLE)).isTrue();
        assertThat(council.meets(A, 5 * DAY + 20_000)).isFalse();
        assertThat(council.meets(A, 6 * DAY)).isTrue();
        assertThat(council.meets(A, 6 * DAY + 50)).isFalse();
        assertThat(council.meets(A, 7 * DAY + 1)).isTrue();
    }

    @Test
    void each_village_keeps_its_own_calendar() {
        council.meets(A, 0);
        assertThat(council.meets(A, SETTLE)).isTrue();

        assertThat(council.meets(B, DAY)).isFalse();
        assertThat(council.meets(B, DAY + SETTLE)).isTrue();
        assertThat(council.meets(B, DAY + SETTLE + 1)).isFalse();
    }

    @Test
    void villages_due_together_meet_one_per_check_so_decisions_never_pile_up_in_one_tick() {
        var c = new VillageId(new UUID(0, 3));
        var all = List.of(A, B, c);
        assertThat(council.nextToMeet(all, 0)).isEmpty(); // all just seen: settling in

        assertThat(council.nextToMeet(all, SETTLE)).contains(A);
        assertThat(council.nextToMeet(all, SETTLE + 1)).contains(B);
        assertThat(council.nextToMeet(all, SETTLE + 2)).contains(c);
        assertThat(council.nextToMeet(all, SETTLE + 3)).isEmpty();
        assertThat(council.nextToMeet(all, DAY)).contains(A);
    }
}
