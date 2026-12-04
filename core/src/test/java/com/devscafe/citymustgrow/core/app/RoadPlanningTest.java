package com.devscafe.citymustgrow.core.app;

import static com.devscafe.citymustgrow.core.network.NetworkFixture.SETTINGS;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.village;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.network.Link;
import com.devscafe.citymustgrow.core.network.NetworkFixture;
import com.devscafe.citymustgrow.core.network.RoadGround;
import com.devscafe.citymustgrow.core.network.RoadGround.Cell;
import com.devscafe.citymustgrow.core.network.RoadGround.Ground;
import com.devscafe.citymustgrow.core.network.RoadPlanner;
import com.devscafe.citymustgrow.core.network.VillageNetwork;
import com.devscafe.citymustgrow.core.port.InMemoryVillageRepository;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RoadPlanningTest {

    private final InMemoryVillageRepository repository = new InMemoryVillageRepository();
    private final VillageNetwork network = new VillageNetwork();
    private final RoadPlanning planning = new RoadPlanning(repository, NetworkFixture.store(network),
            new RoadPlanner(RoadPlanner.Settings.defaults()), SETTINGS);
    private int reads;
    private final RoadGround flat = (x, z) -> {
        reads++;
        return new Cell(64, Ground.OPEN);
    };

    @Test
    void plans_one_missing_road_per_call_between_neighbours_only() {
        var a = village(1, 0, 2, Map.of());
        var b = village(2, 100, 2, Map.of());
        var c = village(3, 200, 2, Map.of());
        var far = village(4, 5_000, 2, Map.of());
        for (var village : List.of(a, b, c, far)) {
            repository.save(village);
        }
        befriend(a, b);
        befriend(a, c);
        befriend(b, c);
        befriend(a, far);

        assertThat(planning.planNext(flat)).contains(Link.between(a.id(), b.id()));
        assertThat(planning.planNext(flat)).contains(Link.between(a.id(), c.id()));
        assertThat(planning.planNext(flat)).contains(Link.between(b.id(), c.id()));
        assertThat(planning.planNext(flat)).isEmpty();

        assertThat(network.roads()).hasSize(3);
    }

    @Test
    void strangers_get_no_road_until_trade_brings_them_close() {
        var a = village(1, 0, 2, Map.of());
        var b = village(2, 100, 2, Map.of());
        repository.save(a);
        repository.save(b);
        network.restoreAffinity(Link.between(a.id(), b.id()), SETTINGS.roadAffinity() - 1);

        assertThat(planning.planNext(flat)).isEmpty();
        assertThat(reads).isZero();

        befriend(a, b);
        assertThat(planning.planNext(flat)).contains(Link.between(a.id(), b.id()));
    }

    @Test
    void on_demand_a_village_plans_roads_to_all_its_neighbours_friends_or_not() {
        var a = village(1, 0, 2, Map.of());
        var b = village(2, 100, 2, Map.of());
        var c = village(3, -100, 2, Map.of());
        var far = village(4, 5_000, 2, Map.of());
        List.of(a, b, c, far).forEach(repository::save);

        assertThat(planning.planFor(a.id(), flat)).containsExactly(Link.between(a.id(), b.id()), Link.between(a.id(), c.id()));
        assertThat(network.roads()).hasSize(2);
    }

    private void befriend(Village one, Village other) {
        network.restoreAffinity(Link.between(one.id(), other.id()), SETTINGS.roadAffinity());
    }

    @Test
    void a_link_without_a_route_is_not_retried_on_every_call() {
        var a = village(1, 0, 2, Map.of());
        var b = village(2, 100, 2, Map.of());
        repository.save(a);
        repository.save(b);
        befriend(a, b);
        RoadGround sea = (x, z) -> {
            reads++;
            return x > 30 && x < 60 ? new Cell(62, Ground.WATER) : new Cell(64, Ground.OPEN);
        };

        assertThat(planning.planNext(sea)).isEmpty();
        int firstAttempt = reads;
        assertThat(planning.planNext(sea)).isEmpty();

        assertThat(firstAttempt).isPositive();
        assertThat(reads).isEqualTo(firstAttempt);
        assertThat(network.roads()).isEmpty();
    }
}
