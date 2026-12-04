package com.devscafe.citymustgrow.core.network;

import static com.devscafe.citymustgrow.core.network.NetworkFixture.BREAD;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.CARROT;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.COBBLE;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.LOG;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.SETTINGS;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.byId;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.needs;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.totalGoods;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.village;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Village;
import java.util.List;
import java.util.Map;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;
import org.junit.jupiter.api.Test;

class NetworkDayTest {

    private final VillageNetwork network = new VillageNetwork();

    private void run(List<Village> villages, long day) {
        new NetworkDay(needs(), SETTINGS).run(network, byId(villages), day);
    }

    @Test
    void surplus_leaves_at_once_and_arrives_after_the_journey() {
        var rich = village(1, 0, 2, Map.of(BREAD, 200L));
        var hungry = village(2, SETTINGS.blocksPerDay() + 1, 10, Map.of());
        var villages = List.of(rich, hungry);

        run(villages, 10);

        assertThat(rich.stockpile().amount(BREAD)).isLessThan(200);
        assertThat(hungry.stockpile().amount(BREAD)).isZero();
        assertThat(network.caravans()).singleElement().satisfies(caravan -> {
            assertThat(caravan.from()).isEqualTo(rich.id());
            assertThat(caravan.to()).isEqualTo(hungry.id());
            assertThat(caravan.departureDay()).isEqualTo(10);
            assertThat(caravan.arrivalDay()).isEqualTo(12);
        });

        run(villages, 11);
        assertThat(hungry.stockpile().amount(BREAD)).isZero();

        run(villages, 12);
        assertThat(hungry.stockpile().amount(BREAD)).isEqualTo(200 - rich.stockpile().amount(BREAD));
        assertThat(network.caravans()).isEmpty();
    }

    @Test
    void even_next_door_the_journey_takes_a_day() {
        var rich = village(1, 0, 2, Map.of(BREAD, 200L));
        var hungry = village(2, 0, 10, Map.of());

        run(List.of(rich, hungry), 3);

        assertThat(network.caravans()).singleElement().extracting(Caravan::arrivalDay).isEqualTo(4L);
    }

    @Test
    void every_delivered_caravan_strengthens_the_relation_and_its_next_caravans() {
        var rich = village(1, 0, 0, Map.of(BREAD, 100_000L));
        var hungry = village(2, 10, 1_000, Map.of());
        var link = Link.between(rich.id(), hungry.id());

        run(List.of(rich, hungry), 0);
        long first = network.caravans().get(0).size();
        assertThat(network.affinity(link)).isZero();
        run(List.of(rich, hungry), 1);

        assertThat(network.affinity(link)).isEqualTo(1);
        assertThat(first).isEqualTo(SETTINGS.baseCapacity());
        assertThat(network.caravans()).singleElement().extracting(Caravan::size)
                .isEqualTo((long) SETTINGS.baseCapacity() + SETTINGS.capacityPerAffinity());
    }

    @Test
    void affinity_is_capped() {
        var rich = village(1, 0, 0, Map.of(BREAD, 1_000_000L));
        var hungry = village(2, 10, 100_000, Map.of());
        for (int day = 0; day < SETTINGS.maxAffinity() + 20; day++) {
            run(List.of(rich, hungry), day);
        }

        assertThat(network.affinity(Link.between(rich.id(), hungry.id()))).isEqualTo(SETTINGS.maxAffinity());
    }

    @Test
    void a_caravan_whose_destination_vanished_goes_home() {
        var rich = village(1, 0, 2, Map.of(BREAD, 200L));
        var hungry = village(2, 10, 10, Map.of());
        run(List.of(rich, hungry), 0);

        run(List.of(rich), 1);

        assertThat(rich.stockpile().amount(BREAD)).isEqualTo(200);
        assertThat(network.caravans()).isEmpty();
    }

    @Test
    void villages_out_of_reach_do_not_trade() {
        var rich = village(1, 0, 2, Map.of(BREAD, 200L));
        var hungry = village(2, SETTINGS.neighbourRadius() + 1, 10, Map.of());

        run(List.of(rich, hungry), 0);

        assertThat(network.caravans()).isEmpty();
    }

    @Test
    void a_village_shares_its_surplus_with_the_dearest_neighbour_first() {
        var rich = village(2, 0, 0, Map.of(BREAD, 10L));
        var friend = village(3, 100, 10, Map.of());
        var stranger = village(1, 50, 10, Map.of());
        network.restoreAffinity(Link.between(rich.id(), friend.id()), 5);

        run(List.of(rich, friend, stranger), 0);

        assertThat(network.caravans()).singleElement().extracting(Caravan::to).isEqualTo(friend.id());
    }

    @Property(tries = 100)
    void nothing_is_created_or_lost_on_the_road(
            @ForAll @Size(min = 2, max = 5) List<@IntRange(max = 600) Integer> positions,
            @ForAll @Size(min = 5, max = 5) List<@IntRange(max = 300) Integer> amounts,
            @ForAll @IntRange(min = 1, max = 30) int days) {
        var villages = new java.util.ArrayList<Village>();
        for (int i = 0; i < positions.size(); i++) {
            int a = amounts.get(i);
            villages.add(village(i + 1, positions.get(i), a % 13,
                    Map.of(BREAD, (long) a, CARROT, (long) (300 - a), LOG, (long) (a * 7 % 200), COBBLE, (long) (a * 3 % 150))));
        }
        var fresh = new VillageNetwork();
        var before = totalGoods(villages, fresh);

        for (int day = 0; day < days; day++) {
            new NetworkDay(needs(), SETTINGS).run(fresh, byId(villages), day);
            assertThat(totalGoods(villages, fresh)).isEqualTo(before);
        }
    }

    @Test
    void the_same_world_trades_the_same_way() {
        var first = new VillageNetwork();
        var second = new VillageNetwork();
        for (var network : List.of(first, second)) {
            var villages = List.of(village(1, 0, 3, Map.of(BREAD, 300L, LOG, 200L)),
                    village(2, 300, 12, Map.of(COBBLE, 400L)), village(3, 500, 9, Map.of(CARROT, 90L)));
            for (int day = 0; day < 20; day++) {
                new NetworkDay(needs(), SETTINGS).run(network, byId(villages), day);
            }
        }

        assertThat(first.snapshot()).isEqualTo(second.snapshot());
    }
}
