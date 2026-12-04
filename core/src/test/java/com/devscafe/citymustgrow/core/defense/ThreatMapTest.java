package com.devscafe.citymustgrow.core.defense;

import static com.devscafe.citymustgrow.core.defense.Actors.SETTINGS;
import static com.devscafe.citymustgrow.core.defense.Actors.at;
import static com.devscafe.citymustgrow.core.defense.Actors.id;
import static com.devscafe.citymustgrow.core.defense.Actors.pos;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class ThreatMapTest {

    private final ThreatMap map = new ThreatMap(SETTINGS.threatMemoryTicks());

    @Test
    void remembers_reported_threats_where_they_were_last_reported() {
        map.update(List.of(at(100, 5, 5)), List.of(at(100, 5, 5)), 10);
        map.update(List.of(at(100, 9, 9)), List.of(), 20);

        assertThat(map.known()).containsExactly(new Threat(id(100), pos(5, 5), 10));
    }

    @Test
    void a_new_report_moves_the_threat() {
        map.update(List.of(at(100, 5, 5)), List.of(at(100, 5, 5)), 10);
        map.update(List.of(at(100, 7, 5)), List.of(at(100, 7, 5)), 20);

        assertThat(map.known()).containsExactly(new Threat(id(100), pos(7, 5), 20));
    }

    @Test
    void forgets_hostiles_that_died_or_left_the_watched_area() {
        map.update(List.of(at(100, 5, 5), at(101, 6, 6)), List.of(at(100, 5, 5), at(101, 6, 6)), 10);
        map.update(List.of(at(101, 6, 6)), List.of(), 20);

        assertThat(map.known()).extracting(Threat::id).containsExactly(id(101));
    }

    @Test
    void forgets_threats_nobody_reported_for_a_while() {
        long memory = SETTINGS.threatMemoryTicks();
        map.update(List.of(at(100, 5, 5)), List.of(at(100, 5, 5)), 10);

        map.update(List.of(at(100, 5, 5)), List.of(), 10 + memory);
        assertThat(map.known()).hasSize(1);
        map.update(List.of(at(100, 5, 5)), List.of(), 11 + memory);
        assertThat(map.known()).isEmpty();
    }

    @Test
    void unreported_hostiles_are_unknown() {
        map.update(List.of(at(100, 5, 5)), List.of(), 10);

        assertThat(map.known()).isEmpty();
    }
}
