package com.devscafe.citymustgrow.core.work;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class GoverningTradesTest {

    private static final Map<String, ResourceId> TRADES = Map.of(
            "maria", ResourceId.parse("cartographer"), "rui", ResourceId.parse("cartographer"),
            "alice", ResourceId.parse("librarian"), "leonor", ResourceId.parse("cleric"));

    private static Optional<ResourceId> tradeOf(String who) {
        return Optional.ofNullable(TRADES.get(who));
    }

    @Test
    void the_only_cartographer_and_the_only_librarian_stay() {
        assertThat(GoverningTrades.mayLeave(List.of("maria", "alice", "leonor", "joao"), GoverningTradesTest::tradeOf))
                .containsExactly("leonor", "joao");
    }

    @Test
    void with_two_cartographers_either_may_go() {
        assertThat(GoverningTrades.mayLeave(List.of("maria", "rui"), GoverningTradesTest::tradeOf))
                .containsExactly("maria", "rui");
    }

    @Test
    void the_others_go_in_the_order_they_came() {
        assertThat(GoverningTrades.mayLeave(List.of("joao", "leonor"), GoverningTradesTest::tradeOf))
                .containsExactly("joao", "leonor");
    }

    @Test
    void one_who_keeps_the_post_elsewhere_lets_a_second_go() {
        // rui is a cartographer who cannot be asked (a player trades with him): maria may still go.
        assertThat(GoverningTrades.mayLeave(List.of("maria"), List.of("maria", "rui"), GoverningTradesTest::tradeOf))
                .containsExactly("maria");
        assertThat(GoverningTrades.mayLeave(List.of("maria"), List.of("maria"), GoverningTradesTest::tradeOf)).isEmpty();
    }

    @Test
    void the_governing_trades_are_the_librarian_and_the_cartographer() {
        assertThat(GoverningTrades.TRADES).containsExactlyInAnyOrder(ResourceId.parse("librarian"), ResourceId.parse("cartographer"));
    }
}
