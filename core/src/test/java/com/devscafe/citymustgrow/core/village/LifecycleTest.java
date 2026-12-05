package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class LifecycleTest {

    private final Lifecycle.Deadlines deadlines = new Lifecycle.Deadlines(7, 30);

    @Test
    void a_village_with_people_is_active_and_an_empty_one_ages_into_dissolution() {
        assertThat(deadlines.of(0)).isEqualTo(Lifecycle.ACTIVE);
        assertThat(deadlines.of(1)).isEqualTo(Lifecycle.DORMANT);
        assertThat(deadlines.of(6)).isEqualTo(Lifecycle.DORMANT);
        assertThat(deadlines.of(7)).isEqualTo(Lifecycle.ABANDONED);
        assertThat(deadlines.of(29)).isEqualTo(Lifecycle.ABANDONED);
        assertThat(deadlines.of(30)).isEqualTo(Lifecycle.DISSOLVED);
    }

    @Test
    void never_dissolves_when_the_deadline_is_off() {
        assertThat(Lifecycle.Deadlines.NEVER.of(1_000_000)).isEqualTo(Lifecycle.DORMANT);
    }

    @Test
    void deadlines_must_be_in_order() {
        assertThatThrownBy(() -> new Lifecycle.Deadlines(10, 5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Lifecycle.Deadlines(0, 5)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void the_log_keeps_only_the_latest_entries_oldest_first() {
        var chronicle = new Chronicle();
        for (int day = 0; day < Chronicle.CAPACITY + 5; day++) {
            chronicle.record(day, "event", day);
        }

        assertThat(chronicle.entries()).hasSize(Chronicle.CAPACITY);
        assertThat(chronicle.entries().get(0).day()).isEqualTo(5);
        assertThat(chronicle.entries().get(Chronicle.CAPACITY - 1).day()).isEqualTo(Chronicle.CAPACITY + 4);
    }

    @Test
    void life_round_trips_through_the_snapshot() {
        var village = Village.found(new VillageId(new java.util.UUID(1, 1)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "A", 1, 0);
        village.life().hungryDay();
        village.life().emptyDay();
        village.life().chronicle().record(3, LEFT_HUNGRY, 2);

        var restored = Village.restore(village.snapshot());

        assertThat(restored.snapshot()).isEqualTo(village.snapshot());
        assertThat(restored.life().hungerDays()).isEqualTo(1);
        assertThat(restored.life().chronicle().entries()).hasSize(1);
    }

    private static final String LEFT_HUNGRY = "left_hungry";
}
