package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.building.Blueprint;
import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.cartography.Orders;
import com.devscafe.citymustgrow.core.cartography.Pin;
import com.devscafe.citymustgrow.core.cartography.Siting;
import com.devscafe.citymustgrow.core.cartography.Use;
import com.devscafe.citymustgrow.core.cartography.Zone;
import com.devscafe.citymustgrow.core.cartography.ZoneKind;
import com.devscafe.citymustgrow.core.economy.MaterialCosts;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.port.InMemoryVillageRepository;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** The governor's orders reach the lot planner through the construction service's sites. */
class HandSitingTest {

    private static final ResourceId HOUSE = ResourceId.parse("citymustgrow:house");
    private static final Blueprint HUT = new Blueprint(ResourceId.parse("citymustgrow:hut"), 5, 1, 5,
            List.of(new Placement(0, 0, 0, 0, Placement.Kind.SOLID)), Map.of(0, ResourceId.parse("dirt")), Facing.WEST);
    private static final Terrain FLAT = (x, z) -> new Terrain.Column(63, Terrain.Surface.BUILDABLE);

    private final Village village = Village.found(new VillageId(new UUID(0, 11)),
            VillageSite.at(new Position(0, 64, 0), Landscape.PLAINS), "Ordenada", 1L, 0L);

    private Optional<Lot> built(Orders orders) {
        var service = new ConstructionService(new InMemoryVillageRepository(), new LotPlanner(LotPlanner.Settings.defaults()),
                new MaterialCosts(Map.of()), (group, item) -> false)
                .sitedBy((target, building, width, depth, land) -> Siting.lands(orders, land, Use.RESIDENTIAL, building, width, depth));
        var outcome = service.start(village, HOUSE, HUT, FLAT, com.devscafe.citymustgrow.core.village.Placement.CENTER, false);
        return outcome == Outcome.STARTED ? village.construction().map(work -> work.lot()) : Optional.empty();
    }

    private static boolean touches(Lot lot, Zone zone) {
        return zone.overlaps(lot.origin().x(), lot.origin().z(), lot.maxX(), lot.maxZ());
    }

    @Test
    void the_house_goes_where_it_would_go_but_off_the_land_kept_clear_there() {
        var free = new ConstructionService(new InMemoryVillageRepository(), new LotPlanner(LotPlanner.Settings.defaults()),
                new MaterialCosts(Map.of()), (group, item) -> false);
        var probe = Village.found(new VillageId(new UUID(0, 12)), VillageSite.at(new Position(0, 64, 0), Landscape.PLAINS), "Livre", 1L, 0L);
        assertThat(free.start(probe, HOUSE, HUT, FLAT)).isEqualTo(Outcome.STARTED);
        var where = probe.construction().orElseThrow().lot();
        var clear = Zone.between(ZoneKind.KEEP_CLEAR, where.origin().x() - 6, where.origin().z() - 6, where.maxX() + 6, where.maxZ() + 6);

        var lot = built(Orders.NONE.withZones(list -> {
            list.add(clear);
            return list;
        }));

        assertThat(lot).hasValueSatisfying(placed -> assertThat(touches(placed, clear)).as("%s in %s", placed, clear).isFalse());
    }

    @Test
    void the_house_goes_into_the_zone_kept_for_houses_even_far_out() {
        var houses = Zone.between(ZoneKind.RESIDENTIAL, 25, -10, 40, 5);

        var lot = built(Orders.NONE.withZones(list -> {
            list.add(houses);
            return list;
        }));

        assertThat(lot).hasValueSatisfying(placed -> assertThat(houses.contains(placed.origin().x() + 2, placed.origin().z() + 2))
                .as("%s in %s", placed, houses).isTrue());
    }

    @Test
    void the_pinned_house_goes_by_the_spot_the_governor_pointed_at() {
        var spot = new Position(-30, 64, 20);

        var lot = built(Orders.NONE.withPin(Optional.of(new Pin(HOUSE, Optional.of(spot), Optional.empty()))));

        assertThat(lot).hasValueSatisfying(placed -> assertThat(placed.distanceSquaredTo(spot)).isLessThanOrEqualTo(12L * 12));
    }
}
