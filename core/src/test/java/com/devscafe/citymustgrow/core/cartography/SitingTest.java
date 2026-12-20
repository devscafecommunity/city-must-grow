package com.devscafe.citymustgrow.core.cartography;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Land;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class SitingTest {

    private static final ResourceId HOUSE = ResourceId.parse("citymustgrow:house");
    private static final ResourceId FORGE = ResourceId.parse("citymustgrow:forge");
    private static final Land LAND = Land.around(new Position(0, 64, 0), 40);

    private static Orders zoned(Zone... zones) {
        return Orders.NONE.withZones(list -> {
            list.addAll(java.util.List.of(zones));
            return list;
        });
    }

    @Test
    void with_nothing_ordered_the_land_is_the_village_s_own() {
        assertThat(Siting.lands(Orders.NONE, LAND, Use.RESIDENTIAL, HOUSE, 7, 7)).containsExactly(LAND);
    }

    @Test
    void no_lot_whose_ground_touches_land_kept_clear_has_its_middle_on_the_land() {
        var orders = zoned(Zone.between(ZoneKind.KEEP_CLEAR, 10, 10, 19, 19));

        var lands = Siting.lands(orders, LAND, Use.RESIDENTIAL, HOUSE, 7, 7);

        assertThat(lands).hasSize(1);
        var land = lands.getFirst();
        // A 7 by 7 lot reaches three columns round its middle: its middle stays four columns off.
        assertThat(land.contains(6, 15)).isTrue();
        assertThat(land.contains(7, 15)).isFalse();
        assertThat(land.contains(15, 15)).isFalse();
        assertThat(land.contains(22, 15)).isFalse();
        assertThat(land.contains(23, 15)).isTrue();
        assertThat(land.contains(-20, -20)).isTrue();
        // What was never the village's stays outside.
        assertThat(land.contains(39, 39)).isFalse();
    }

    @Test
    void land_kept_for_another_kind_is_closed_and_land_of_its_own_kind_is_tried_first() {
        var orders = zoned(Zone.between(ZoneKind.WORKSHOP, -30, -30, -15, -15), Zone.between(ZoneKind.RESIDENTIAL, 15, 15, 30, 30));

        var house = Siting.lands(orders, LAND, Use.RESIDENTIAL, HOUSE, 5, 5);

        assertThat(house).hasSize(2);
        assertThat(house.getFirst().contains(22, 22)).isTrue();
        assertThat(house.getFirst().contains(0, 0)).isFalse(); // first its own zone alone
        assertThat(house.getLast().contains(0, 0)).isTrue();
        assertThat(house.getLast().contains(-22, -22)).isFalse();

        var forge = Siting.lands(orders, LAND, Use.WORKSHOP, FORGE, 5, 5);
        assertThat(forge.getFirst().contains(-22, -22)).isTrue();
        assertThat(forge.getLast().contains(22, 22)).isFalse();
    }

    @Test
    void a_building_for_the_whole_village_goes_into_any_zone_but_land_kept_clear() {
        var orders = zoned(Zone.between(ZoneKind.WORKSHOP, -30, -30, -15, -15), Zone.between(ZoneKind.KEEP_CLEAR, 15, 15, 30, 30));

        var lands = Siting.lands(orders, LAND, Use.CIVIC, ResourceId.parse("citymustgrow:chapel"), 5, 5);

        assertThat(lands).hasSize(1);
        assertThat(lands.getFirst().contains(-22, -22)).isTrue();
        assertThat(lands.getFirst().contains(22, 22)).isFalse();
        assertThat(Siting.allows(orders, Use.CIVIC, -22, -22, -20, -20)).isTrue();
        assertThat(Siting.allows(orders, Use.CIVIC, 14, 14, 15, 15)).isFalse();
        assertThat(Siting.allows(orders, Use.RESIDENTIAL, -22, -22, -20, -20)).isFalse();
    }

    @Test
    void the_pinned_building_is_looked_for_round_its_spot_first() {
        var orders = Orders.NONE.withPin(Optional.of(new Pin(HOUSE, Optional.of(new Position(-25, 64, 5)), Optional.empty())));

        var lands = Siting.lands(orders, LAND, Use.RESIDENTIAL, HOUSE, 5, 5);

        assertThat(lands).hasSize(2);
        assertThat(lands.getFirst().contains(-25, 5)).isTrue();
        assertThat(lands.getFirst().contains(-25 + OrderDesk.PIN_REACH, 5)).isTrue();
        assertThat(lands.getFirst().contains(-25 + OrderDesk.PIN_REACH + 1, 5)).isFalse();
        assertThat(lands.getFirst().contains(0, 0)).isFalse();
        // Another building is not drawn to the spot.
        assertThat(Siting.lands(orders, LAND, Use.WORKSHOP, FORGE, 5, 5)).containsExactly(LAND);
    }

    @Test
    void no_lot_is_planned_over_a_road_drawn() {
        var orders = Orders.NONE.withRoads(list -> {
            list.add(Road.between(new Position(-30, 64, 0), new Position(30, 64, 0)));
            return list;
        });

        var land = Siting.lands(orders, LAND, Use.RESIDENTIAL, HOUSE, 5, 5).getFirst();

        assertThat(land.contains(0, 3)).isFalse(); // a 5-wide lot round z=3 reaches z=1, the road's edge
        assertThat(land.contains(0, 4)).isTrue();
        assertThat(land.contains(0, -4)).isTrue();
        assertThat(land.contains(33, 0)).isTrue(); // past the road's end
        assertThat(Siting.allows(orders, Use.RESIDENTIAL, 0, 2, 3, 5)).isTrue();
        assertThat(Siting.allows(orders, Use.RESIDENTIAL, 0, 1, 3, 5)).isFalse();
    }
}
