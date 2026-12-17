package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.village.Incidents.Kind;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** A village counts what threatened it day by day and looks at the last three days. */
class IncidentsTest {

    @Test
    void what_happened_counts_for_three_days_and_then_no_more() {
        var incidents = new Incidents();
        incidents.record(10, Kind.HOSTILES_SEEN, 4);
        incidents.record(10, Kind.HOSTILES_SEEN, 2);
        incidents.record(11, Kind.VILLAGERS_KILLED, 1);

        assertThat(incidents.recent(Kind.HOSTILES_SEEN, 10)).isEqualTo(6);
        assertThat(incidents.recent(Kind.HOSTILES_SEEN, 12)).isEqualTo(6);
        assertThat(incidents.recent(Kind.HOSTILES_SEEN, 13)).as("the fourth day").isZero();
        assertThat(incidents.recent(Kind.VILLAGERS_KILLED, 13)).isEqualTo(1);
        assertThat(incidents.recent(Kind.VILLAGERS_KILLED, 10)).as("not before it happened").isZero();
        assertThat(incidents.recent(Kind.BUILDINGS_DAMAGED, 12)).isZero();
    }

    @Test
    void nothing_is_nothing_and_old_days_are_forgotten() {
        var incidents = new Incidents();
        incidents.record(1, Kind.HOSTILES_SEEN, 0);
        incidents.record(1, Kind.HOSTILES_SEEN, -3);
        assertThat(incidents.counts()).isEmpty();

        incidents.record(1, Kind.HOSTILES_SEEN, 5);
        incidents.record(1 + Incidents.DAYS_KEPT, Kind.HOSTILES_KILLED, 2);

        assertThat(incidents.counts()).containsExactly(new Incidents.Count(1 + Incidents.DAYS_KEPT, Kind.HOSTILES_KILLED, 2));
    }

    @Test
    void every_kind_is_found_by_the_name_it_is_saved_under() {
        for (var kind : Kind.values()) {
            assertThat(Kind.of(kind.key())).hasValue(kind);
        }
        assertThat(Kind.of("dragons_seen")).isEmpty();
    }

    @Test
    void a_village_dates_what_it_witnesses_by_its_own_day_and_keeps_it_through_a_save() {
        var village = Village.found(new VillageId(new UUID(4, 4)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS),
                "Vigia", 1L, 0L);
        village.markSimulatedUntil(5 * GameTime.TICKS_PER_DAY);
        village.witness(Kind.HOSTILES_SEEN, 3);
        village.witness(Kind.BUILDINGS_DAMAGED, 1);

        var restored = Village.restore(village.snapshot());

        assertThat(restored.lately(Kind.HOSTILES_SEEN)).isEqualTo(3);
        assertThat(restored.lately(Kind.BUILDINGS_DAMAGED)).isEqualTo(1);
        assertThat(restored.life().incidents().counts()).containsExactly(
                new Incidents.Count(5, Kind.HOSTILES_SEEN, 3), new Incidents.Count(5, Kind.BUILDINGS_DAMAGED, 1));
        restored.markSimulatedUntil(8 * GameTime.TICKS_PER_DAY);
        assertThat(restored.lately(Kind.HOSTILES_SEEN)).as("three days later").isZero();
    }
}
