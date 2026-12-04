package com.devscafe.citymustgrow.core.app;

import static com.devscafe.citymustgrow.core.network.NetworkFixture.SETTINGS;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.store;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.village;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.network.Link;
import com.devscafe.citymustgrow.core.network.RoadGround;
import com.devscafe.citymustgrow.core.network.RoadGround.Cell;
import com.devscafe.citymustgrow.core.network.RoadGround.Ground;
import com.devscafe.citymustgrow.core.network.RoadPlanner;
import com.devscafe.citymustgrow.core.network.VillageNetwork;
import com.devscafe.citymustgrow.core.port.InMemoryVillageRepository;
import java.util.Map;
import org.junit.jupiter.api.Test;

class BlindRoadsTest {

    private final InMemoryVillageRepository repository = new InMemoryVillageRepository();
    private final VillageNetwork network = new VillageNetwork();
    private final RoadPlanning planning = new RoadPlanning(repository, store(network),
            new RoadPlanner(RoadPlanner.Settings.defaults()), SETTINGS);

    @Test
    void a_road_across_unloaded_land_is_blind_until_the_land_is_known_then_follows_it() {
        var west = village(1, 0, 4, Map.of());
        var east = village(2, 80, 4, Map.of());
        repository.save(west);
        repository.save(east);
        var link = Link.between(west.id(), east.id());
        network.restoreAffinity(link, SETTINGS.roadAffinity());
        RoadGround unknown = (x, z) -> x > 20 && x < 60 ? new Cell(0, Ground.UNKNOWN) : new Cell(64, Ground.OPEN);
        // Once loaded, the middle turns out to be a lake with a way round to the north.
        RoadGround known = (x, z) -> x > 30 && x < 50 && z > -20 ? new Cell(64, Ground.WATER) : new Cell(64, Ground.OPEN);

        planning.planNext(unknown);

        assertThat(network.blindRoads()).containsExactly(link);
        assertThat(network.road(link).orElseThrow().columns()).allMatch(point -> point.z() == 0);
        assertThat(planning.replanNextBlind(unknown)).as("still unknown: not re-planned").isEmpty();

        assertThat(planning.replanNextBlind(known)).contains(link);
        assertThat(network.blindRoads()).isEmpty();
        assertThat(network.road(link).orElseThrow().columns())
                .noneMatch(point -> known.cell(point.x(), point.z()).ground() == Ground.WATER)
                .anyMatch(point -> point.z() <= -20);
    }
}
