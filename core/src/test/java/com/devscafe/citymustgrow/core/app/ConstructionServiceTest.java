package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.building.Blueprint;
import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.economy.ItemGroups;
import com.devscafe.citymustgrow.core.economy.MaterialCosts;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.port.InMemoryVillageRepository;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ConstructionServiceTest {

    private static final ResourceId PLANKS = ResourceId.parse("oak_planks");
    private static final ResourceId OAK_LOG = ResourceId.parse("oak_log");
    private static final Blueprint SHED = new Blueprint(ResourceId.parse("citymustgrow:shed"), 3, 1, 3,
            List.of(new Placement(0, 0, 0, 0, Placement.Kind.SOLID), new Placement(1, 0, 0, 0, Placement.Kind.SOLID),
                    new Placement(2, 0, 0, 0, Placement.Kind.SOLID), new Placement(0, 0, 1, 0, Placement.Kind.SOLID)),
            Map.of(0, PLANKS), Facing.WEST);
    private static final MaterialCosts COSTS = new MaterialCosts(Map.of(PLANKS, Map.of(MaterialKey.parse("#minecraft:logs"), 0.25)));
    private static final ItemGroups GROUPS = (group, item) -> item.path().endsWith("_log");
    private static final Terrain FLAT = (x, z) -> new Terrain.Column(63, Terrain.Surface.BUILDABLE);
    private static final Terrain LAKE = (x, z) -> new Terrain.Column(62, Terrain.Surface.WATER);

    private final InMemoryVillageRepository repository = new InMemoryVillageRepository();
    private final ConstructionService service = new ConstructionService(repository,
            new LotPlanner(LotPlanner.Settings.defaults()), COSTS, GROUPS);
    private final Village village = Village.found(new VillageId(new UUID(0, 9)),
            VillageSite.at(new Position(0, 64, 0), Landscape.PLAINS), "Obras", 1L, 0L);

    @Test
    void starting_reserves_a_lot_pays_the_materials_and_records_the_construction() {
        village.stockpile().deposit(OAK_LOG, 3);

        var outcome = service.start(village, SHED, FLAT);

        assertThat(outcome).isEqualTo(Outcome.STARTED);
        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(2); // 4 planks = 1 log
        assertThat(village.plan().lots()).hasSize(1);
        assertThat(village.construction()).hasValueSatisfying(c -> {
            assertThat(c.lot()).isEqualTo(village.plan().lots().getFirst());
            assertThat(c.blueprint()).isEqualTo(SHED.id());
        });
        assertThat(repository.find(village.id())).containsSame(village);
    }

    @Test
    void one_construction_at_a_time() {
        village.stockpile().deposit(OAK_LOG, 3);
        service.start(village, SHED, FLAT);

        assertThat(service.start(village, SHED, FLAT)).isEqualTo(Outcome.BUSY);
        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(2);
    }

    @Test
    void without_materials_nothing_is_reserved_or_paid() {
        assertThat(service.start(village, SHED, FLAT)).isEqualTo(Outcome.CANNOT_AFFORD);
        assertThat(village.plan().lots()).isEmpty();
        assertThat(village.construction()).isEmpty();
    }

    @Test
    void without_land_nothing_is_paid() {
        village.stockpile().deposit(OAK_LOG, 3);

        assertThat(service.start(village, SHED, LAKE)).isEqualTo(Outcome.NO_ROOM);
        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(3);
        assertThat(village.construction()).isEmpty();
    }

    @Test
    void finishing_clears_the_construction_and_keeps_the_lot() {
        village.stockpile().deposit(OAK_LOG, 3);
        service.start(village, SHED, FLAT);

        service.finish(village);

        assertThat(village.construction()).isEmpty();
        assertThat(village.plan().lots()).hasSize(1);
    }

    @Test
    void the_lot_records_the_kind_of_building() {
        village.stockpile().deposit(OAK_LOG, 3);
        var house = ResourceId.parse("citymustgrow:house");

        service.start(village, house, SHED, FLAT);

        assertThat(village.plan().lots()).singleElement().extracting(lot -> lot.building()).isEqualTo(house);
        assertThat(village.construction().orElseThrow().blueprint()).isEqualTo(SHED.id());
    }
}
