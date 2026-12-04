package com.devscafe.citymustgrow.core.defense;

import static com.devscafe.citymustgrow.core.defense.Actors.SETTINGS;
import static com.devscafe.citymustgrow.core.defense.Actors.at;
import static com.devscafe.citymustgrow.core.defense.Actors.id;
import static com.devscafe.citymustgrow.core.defense.Actors.pos;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Sight radius 16, relay radius 12 (defaults). */
class AlertNetworkTest {

    private final AlertNetwork network = new AlertNetwork(SETTINGS);

    @Test
    void a_villager_who_sees_a_hostile_warns_the_guard_next_to_him() {
        var zombie = at(100, 20, 0);
        var alert = network.propagate(List.of(at(1, 10, 0)), List.of(at(50, 0, 0)), List.of(zombie));

        assertThat(alert.reported()).containsExactly(zombie);
        assertThat(alert.alertedCivilians()).containsExactly(id(1));
        assertThat(alert.alertedGuards()).containsExactly(id(50));
    }

    @Test
    void the_warning_travels_from_villager_to_villager_until_it_reaches_a_guard() {
        var zombie = at(100, 40, 0);
        var civilians = List.of(at(1, 30, 0), at(2, 20, 0), at(3, 10, 0));
        var alert = network.propagate(civilians, List.of(at(50, 0, 0)), List.of(zombie));

        assertThat(alert.reported()).containsExactly(zombie);
        assertThat(alert.alertedCivilians()).containsExactlyInAnyOrder(id(1), id(2), id(3));
        assertThat(alert.alertedGuards()).containsExactly(id(50));
    }

    @Test
    void a_warning_nobody_can_relay_to_a_guard_is_not_reported() {
        var zombie = at(100, 50, 0);
        var lonelySpotter = at(1, 40, 0);
        var alert = network.propagate(List.of(lonelySpotter, at(2, 10, 0)), List.of(at(50, 0, 0)), List.of(zombie));

        assertThat(alert.reported()).isEmpty();
        assertThat(alert.alertedCivilians()).containsExactly(id(1));
        assertThat(alert.alertedGuards()).isEmpty();
    }

    @Test
    void the_relay_reach_is_a_hard_limit() {
        var zombie = at(100, 25, 0);
        var spotter = at(1, 13, 0);

        assertThat(network.propagate(List.of(spotter), List.of(at(50, 0, 0)), List.of(zombie)).reported()).isEmpty();
        assertThat(network.propagate(List.of(spotter), List.of(at(50, 1, 0)), List.of(zombie)).reported())
                .containsExactly(zombie);
    }

    @Test
    void guards_report_what_they_see_themselves() {
        var zombie = at(100, 16, 0);
        var alert = network.propagate(List.of(), List.of(at(50, 0, 0)), List.of(zombie, at(101, 17, 0)));

        assertThat(alert.reported()).containsExactly(zombie);
    }

    @Test
    void the_alert_reaches_every_guard_linked_to_the_spotter() {
        var zombie = at(100, 20, 0);
        var alert = network.propagate(List.of(at(1, 10, 0)), List.of(at(50, 0, 0), at(51, -10, 0), at(52, -40, 0)),
                List.of(zombie));

        assertThat(alert.alertedGuards()).containsExactlyInAnyOrder(id(50), id(51));
    }

    @Test
    void hostiles_out_of_everyones_sight_raise_no_alarm() {
        var alert = network.propagate(List.of(at(1, 0, 0)), List.of(at(50, 0, 0)), List.of(at(100, 17, 0)));

        assertThat(alert.reported()).isEmpty();
        assertThat(alert.alertedCivilians()).isEmpty();
    }

    @Test
    void reports_are_ordered_by_id_whatever_the_scan_order() {
        var first = at(100, 10, 0);
        var second = at(101, 5, 0);
        var alert = network.propagate(List.of(), List.of(at(50, 0, 0)), List.of(second, first));

        assertThat(alert.reported()).containsExactly(first, second);
    }

    @Test
    void a_watchtower_reports_a_distant_hostile_with_no_relay_chain() {
        var zombie = at(100, 1000, 0);
        var watchtower = pos(1000, 0);

        assertThat(network.propagate(List.of(), List.of(), List.of(zombie), List.of(watchtower)).reported())
                .containsExactly(zombie);
    }

    @Test
    void a_watchtower_warns_the_whole_village_not_just_a_local_group() {
        var zombie = at(100, 1000, 0);
        var farCivilian = at(1, -1000, 0);
        var farGuard = at(50, -2000, 0);
        var watchtower = pos(1000, 0);

        var alert = network.propagate(List.of(farCivilian), List.of(farGuard), List.of(zombie), List.of(watchtower));

        assertThat(alert.alertedCivilians()).containsExactly(id(1));
        assertThat(alert.alertedGuards()).containsExactly(id(50));
    }

    @Test
    void a_hostile_out_of_every_watchtowers_reach_is_not_reported_by_one() {
        var zombie = at(100, 1000, 0);
        var farTower = pos(2000, 0);

        assertThat(network.propagate(List.of(), List.of(), List.of(zombie), List.of(farTower)).reported()).isEmpty();
    }
}
