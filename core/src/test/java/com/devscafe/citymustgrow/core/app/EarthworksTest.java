package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.BuildOrder;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EarthworksTest {

    private static final Lot LOT = new Lot(ResourceId.parse("citymustgrow:house"), new Position(0, 64, 0), 4, 4);

    @Test
    void flat_ground_needs_no_earthworks() {
        var works = Earthworks.of(LOT, (x, z) -> new Terrain.Column(64, Terrain.Surface.BUILDABLE));

        assertThat(works).isEqualTo(Earthworks.NONE);
        assertThat(works.cost()).isEmpty();
    }

    @Test
    void a_slope_is_cut_above_the_level_and_filled_below_it_stone_under_the_edge() {
        // Ground falls one block per column eastwards: 65, 64, 63, 62.
        var works = Earthworks.of(LOT, (x, z) -> new Terrain.Column(65 - x, Terrain.Surface.BUILDABLE));

        assertThat(works.cut()).isEqualTo(4); // the west column, one block too high
        // Under the levelled lot (first layer at 64) the only hollow is at 63 over the east column
        // (ground 62): that column is the lot's east edge, so it all goes into the foundation.
        assertThat(works.fill()).isZero();
        assertThat(works.foundation()).isEqualTo(4);
        assertThat(works.cost()).containsExactly(Map.entry(new MaterialKey.Item(Earthworks.STONE), 4L));
    }

    @Test
    void a_dip_inside_the_lot_is_filled_with_soil() {
        var works = Earthworks.of(LOT, (x, z) -> new Terrain.Column(x == 1 && z == 1 ? 62 : 63, Terrain.Surface.BUILDABLE));

        assertThat(works.fill()).isEqualTo(1);
        assertThat(works.foundation()).isZero();
        assertThat(works.cost()).isEmpty();
    }

    @Test
    void the_hollow_under_a_lot_is_filled_two_layers_deep_at_most() {
        var works = Earthworks.of(LOT, (x, z) -> new Terrain.Column(58, Terrain.Surface.BUILDABLE));

        assertThat(works.foundation()).isEqualTo(12L * BuildOrder.FILL_DEPTH);
        assertThat(works.fill()).isEqualTo(4L * BuildOrder.FILL_DEPTH);
    }

    @Test
    void the_foundation_is_added_to_what_the_building_costs() {
        var logs = MaterialKey.parse("#minecraft:logs");
        var works = new Earthworks(0, 0, 5);

        assertThat(works.addedTo(Map.of(logs, 3L, new MaterialKey.Item(Earthworks.STONE), 2L)))
                .containsEntry(logs, 3L)
                .containsEntry(new MaterialKey.Item(Earthworks.STONE), 7L);
    }
}
