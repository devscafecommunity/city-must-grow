package com.devscafe.citymustgrow.core.network;

import static com.devscafe.citymustgrow.core.network.NetworkFixture.BREAD;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.DIAMOND;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.SETTINGS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class WindfallsTest {

    private static final ResourceId IRON = ResourceId.parse("iron_ingot");
    private static final Windfalls TABLE = new Windfalls(List.of(new Windfalls.Entry(DIAMOND, 1, 1, 2),
            new Windfalls.Entry(IRON, 3, 4, 8)), 150, 3, 30, 25, 10, 10, 2, 1, 256);

    /** Two villages 300 blocks apart and a caravan between them every day. */
    private static final class Route {
        final VillageNetwork network = new VillageNetwork();
        final Village a = NetworkFixture.village(1, 0, 4, Map.of(BREAD, 10L));
        final Village b = NetworkFixture.village(2, 300, 4, Map.of(BREAD, 10L));
        final java.util.TreeMap<VillageId, Village> villages = NetworkFixture.byId(List.of(a, b));
        final NetworkDay day;

        Route(Windfalls table) {
            day = new NetworkDay(NetworkFixture.needs(), SETTINGS, table);
        }

        /** A caravan of one bread arrives on {@code arrival}. */
        void arrive(long arrival) {
            network.dispatch(Caravan.of(a.id(), b.id(), Map.of(BREAD, 1L), arrival - 1, arrival));
            day.deliver(network, villages, caravan -> true);
        }

        long rare(Village village) {
            return village.stockpile().amount(DIAMOND) + village.stockpile().amount(IRON);
        }

        long total() {
            return rare(a) + rare(b);
        }
    }

    @Test
    void the_chance_is_zero_in_the_cooldown_then_climbs_to_certain() {
        assertThat(TABLE.chance(0, 0)).isZero();
        assertThat(TABLE.chance(2, 0)).isZero();
        assertThat(TABLE.chance(3, 0)).isEqualTo(0.15);
        assertThat(TABLE.chance(16, 0)).isGreaterThan(TABLE.chance(10, 0));
        assertThat(TABLE.chance(30, 0)).isEqualTo(1.0);
        assertThat(TABLE.chance(500, 0)).isEqualTo(1.0);
    }

    @Test
    void roads_affinity_and_distance_raise_the_chance_but_never_past_certain() {
        assertThat(TABLE.chance(3, 100)).isGreaterThan(TABLE.chance(3, 0));
        assertThat(TABLE.chance(3, 100_000)).isLessThanOrEqualTo(1.0);
    }

    @Test
    void the_network_budget_grows_less_than_the_villages() {
        assertThat(TABLE.networkBudget(1)).isEqualTo(2);
        assertThat(TABLE.networkBudget(4)).isEqualTo(4);
        assertThat(TABLE.networkBudget(100)).isEqualTo(20);
        assertThat(TABLE.networkBudget(100)).isLessThan(100 * TABLE.networkBudget(1));
    }

    @Test
    void a_new_route_has_no_windfall_during_its_cooldown() {
        var route = new Route(TABLE);

        for (long day = 1; day <= 3; day++) {
            route.arrive(day);
        }

        assertThat(route.total()).isZero();
    }

    @Test
    void a_route_never_goes_a_whole_window_without_one() {
        var route = new Route(TABLE);

        for (long day = 1; day <= 40; day++) {
            route.arrive(day);
        }

        assertThat(route.total()).isPositive();
    }

    @Test
    void both_legs_roll_on_their_own_and_either_village_can_win() {
        long toDestination = 0;
        long toHome = 0;
        for (int seed = 0; seed < 40; seed++) {
            var route = new Route(TABLE);
            // A different route each time: shift the start day, which seeds the draws.
            for (long day = 1 + seed * 100L; day <= 40 + seed * 100L; day++) {
                route.arrive(day);
            }
            toDestination += route.rare(route.b);
            toHome += route.rare(route.a);
        }
        assertThat(toDestination).isPositive();
        assertThat(toHome).isPositive();
    }

    @Test
    void the_same_route_has_the_same_luck_every_time() {
        var first = new Route(TABLE);
        var second = new Route(TABLE);

        for (long day = 1; day <= 60; day++) {
            first.arrive(day);
            second.arrive(day);
        }

        assertThat(first.a.snapshot()).isEqualTo(second.a.snapshot());
        assertThat(first.b.snapshot()).isEqualTo(second.b.snapshot());
        assertThat(first.network.windfalls().state()).isEqualTo(second.network.windfalls().state());
    }

    @Test
    void a_village_receives_at_most_its_weekly_share_and_the_network_its_own() {
        var sure = new Windfalls(TABLE.entries(), 1000, 0, 1, 0, 0, 0, 1, 1, 1_000_000);
        var route = new Route(sure);

        for (long day = 1; day <= 6; day++) { // inside one week
            route.arrive(day);
        }

        assertThat(route.network.windfalls().villageCount(route.a.id())).isLessThanOrEqualTo(1);
        assertThat(route.network.windfalls().villageCount(route.b.id())).isLessThanOrEqualTo(1);
        assertThat(route.network.windfalls().networkCount()).isLessThanOrEqualTo(sure.networkBudget(2));
        // A new week, a new budget.
        long before = route.total();
        route.arrive(8);
        assertThat(route.total()).isGreaterThan(before);
    }

    @Test
    void a_village_never_holds_more_than_the_stock_ceiling_from_windfalls() {
        var capped = new Windfalls(List.of(new Windfalls.Entry(IRON, 1, 50, 50)), 1000, 0, 1, 0, 0, 0, 10, 10, 60);
        var route = new Route(capped);
        route.a.stockpile().deposit(IRON, 55);
        route.b.stockpile().deposit(IRON, 60);

        for (long day = 1; day <= 30; day++) {
            route.arrive(day);
        }

        assertThat(route.a.stockpile().amount(IRON)).isLessThanOrEqualTo(60);
        assertThat(route.b.stockpile().amount(IRON)).isEqualTo(60);
    }

    @Test
    void windfalls_only_add_the_prize_and_take_nothing_from_anyone() {
        var route = new Route(TABLE);
        long bread = route.a.stockpile().amount(BREAD) + route.b.stockpile().amount(BREAD);

        for (long day = 1; day <= 40; day++) {
            route.arrive(day);
        }

        // The caravans carried one bread each, so bread is conserved: 40 loaves left home and arrived at the other end.
        assertThat(route.a.stockpile().amount(BREAD) + route.b.stockpile().amount(BREAD)).isEqualTo(bread + 40);
        assertThat(route.a.stockpile().snapshot().keySet()).isSubsetOf(BREAD, DIAMOND, IRON);
    }

    @Test
    void no_table_no_windfalls_and_the_log_stays_empty() {
        var route = new Route(Windfalls.NONE);

        for (long day = 1; day <= 60; day++) {
            route.arrive(day);
        }

        assertThat(route.total()).isZero();
        assertThat(route.network.windfalls().state()).isEqualTo(WindfallLog.State.EMPTY);
    }

    @Test
    void the_log_survives_a_snapshot() {
        var route = new Route(TABLE);
        for (long day = 1; day <= 40; day++) {
            route.arrive(day);
        }

        assertThat(VillageNetwork.restore(route.network.snapshot()).snapshot()).isEqualTo(route.network.snapshot());
    }

    @Test
    void a_gone_village_takes_its_windfall_memory_with_it() {
        var route = new Route(TABLE);
        for (long day = 1; day <= 40; day++) {
            route.arrive(day);
        }

        route.network.forget(route.b.id());

        assertThat(route.network.windfalls().state().last()).isEmpty();
        assertThat(route.network.windfalls().villageCount(route.b.id())).isZero();
    }

    @Test
    void bad_settings_are_refused() {
        assertThatThrownBy(() -> new Windfalls(List.of(), 150, 5, 5, 0, 0, 0, 1, 1, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Windfalls.Entry(IRON, 1, 5, 4)).isInstanceOf(IllegalArgumentException.class);
    }
}
