package com.devscafe.citymustgrow.common.defense;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.defense.Squad;
import com.devscafe.citymustgrow.core.defense.Threat;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Playtest 2026-12-19: a slime beyond the village's moat, that no guard could get to, stayed among
 * its threats for days, and the village, never calm, never built again.
 */
class DefenseReportTest {

    private static final Threat SLIME = new Threat(new UUID(9, 1), new Position(157, -60, 233), 0);
    private static final Threat ZOMBIE = new Threat(new UUID(9, 2), new Position(120, -60, 200), 0);

    private static LevelDefense.Report report(boolean alarm, List<Threat> threats, Set<UUID> outOfReach) {
        return new LevelDefense.Report(0, alarm, Squad.Phase.MUSTER, threats, List.of(), List.of(), List.of(), 0, 0,
                List.of(), outOfReach);
    }

    @Test
    void a_threat_the_guards_found_no_way_to_does_not_hold_the_village() {
        var report = report(false, List.of(SLIME), Set.of(SLIME.id()));

        assertThat(report.pressing()).isEmpty();
        assertThat(report.calm()).isTrue();
    }

    @Test
    void a_threat_the_guards_can_get_to_holds_it() {
        var report = report(false, List.of(SLIME, ZOMBIE), Set.of(SLIME.id()));

        assertThat(report.pressing()).containsExactly(ZOMBIE);
        assertThat(report.calm()).isFalse();
    }

    @Test
    void a_threat_off_the_villages_land_does_not_stop_the_works() {
        var report = report(false, List.of(SLIME, ZOMBIE), Set.of());

        assertThat(report.calm(position -> position.equals(ZOMBIE.position()))).isFalse();
        assertThat(report(false, List.of(SLIME), Set.of()).calm(position -> !position.equals(SLIME.position()))).isTrue();
    }

    @Test
    void the_alarm_holds_it_whatever_the_threats() {
        assertThat(report(true, List.of(), Set.of()).calm()).isFalse();
    }

    @Test
    void nothing_known_is_calm() {
        assertThat(report(false, List.of(), Set.of()).calm()).isTrue();
    }
}
