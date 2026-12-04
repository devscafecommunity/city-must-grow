package com.devscafe.citymustgrow.core.network;

import static com.devscafe.citymustgrow.core.network.NetworkFixture.village;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class NeighbourhoodTest {

    private final NetworkSettings settings = NetworkSettings.defaults();

    @Test
    void villages_within_the_radius_are_linked_once_and_farther_ones_are_not() {
        var a = village(1, 0, 2, Map.of());
        var b = village(2, settings.neighbourRadius(), 2, Map.of());
        var c = village(3, settings.neighbourRadius() * 3, 2, Map.of());

        var lanes = Neighbourhood.of(List.of(c, b, a), settings.neighbourRadius()).lanes();

        assertThat(lanes).hasSize(1);
        assertThat(lanes.get(0).link()).isEqualTo(Link.between(b.id(), a.id()));
        assertThat(lanes.get(0).distance()).isEqualTo(settings.neighbourRadius());
    }

    @Test
    void links_are_unordered_pairs() {
        var a = village(1, 0, 2, Map.of());
        var b = village(2, 10, 2, Map.of());

        assertThat(Link.between(a.id(), b.id())).isEqualTo(Link.between(b.id(), a.id()));
        assertThat(Link.between(a.id(), b.id()).other(a.id())).isEqualTo(b.id());
    }

    @Test
    void lanes_are_sorted_so_trade_order_never_depends_on_input_order() {
        var a = village(1, 0, 2, Map.of());
        var b = village(2, 100, 2, Map.of());
        var c = village(3, 200, 2, Map.of());

        var one = Neighbourhood.of(List.of(a, b, c), settings.neighbourRadius()).lanes();
        var other = Neighbourhood.of(List.of(c, a, b), settings.neighbourRadius()).lanes();

        assertThat(one).hasSize(3).isEqualTo(other);
        assertThat(Neighbourhood.of(List.of(a, b, c), settings.neighbourRadius()).neighboursOf(a.id()))
                .containsExactly(b.id(), c.id());
    }
}
