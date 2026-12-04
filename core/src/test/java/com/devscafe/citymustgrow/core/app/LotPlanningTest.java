package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.port.InMemoryVillageRepository;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LotPlanningTest {

    private static final ResourceId HOUSE = ResourceId.parse("citymustgrow:house");

    private final InMemoryVillageRepository repository = new InMemoryVillageRepository();
    private final LotPlanning planning = new LotPlanning(repository, new LotPlanner(LotPlanner.Settings.defaults()));
    private final Village village = Village.found(new VillageId(new UUID(0, 3)),
            VillageSite.at(new Position(0, 64, 0), Landscape.PLAINS), "Planalto", 1L, 0L);

    @Test
    void a_planned_lot_is_reserved_in_the_village_plan_and_saved() {
        Terrain flat = (x, z) -> new Terrain.Column(63, Terrain.Surface.BUILDABLE);

        var lot = planning.reserve(village, HOUSE, 5, 5, flat);

        assertThat(lot).isPresent();
        assertThat(village.plan().lots()).containsExactly(lot.get());
        assertThat(repository.find(village.id())).containsSame(village);
    }

    @Test
    void nothing_is_reserved_or_saved_when_there_is_no_room() {
        Terrain lake = (x, z) -> new Terrain.Column(62, Terrain.Surface.WATER);

        assertThat(planning.reserve(village, HOUSE, 5, 5, lake)).isEmpty();
        assertThat(village.plan().lots()).isEmpty();
        assertThat(repository.find(village.id())).isEmpty();
    }
}
