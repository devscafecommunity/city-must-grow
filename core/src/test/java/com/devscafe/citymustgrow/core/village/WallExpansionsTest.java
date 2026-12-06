package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class WallExpansionsTest {

    private static Village village() {
        return Village.found(new VillageId(new UUID(3, 3)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "Muro", 1L, 0L);
    }

    @Test
    void a_mark_is_a_one_block_plot_that_keeps_buildings_off_and_is_not_a_building() {
        var village = village();

        assertThat(WallExpansions.mark(village, new Position(40, 64, -10))).isEqualTo(WallExpansions.Outcome.MARKED);

        var mark = WallExpansions.marks(village).getFirst();
        assertThat(mark).isEqualTo(new Lot(WallExpansions.MARK, new Position(40, 64, -10), 1, 1));
        assertThat(Plots.isPlot(mark)).isTrue();
    }

    @Test
    void marks_far_away_on_a_lot_or_past_the_limit_are_refused() {
        var village = village();
        village.plan().add(new Lot(ResourceId.parse("citymustgrow:house"), new Position(10, 64, 10), 7, 7));

        assertThat(WallExpansions.mark(village, new Position(WallExpansions.MAX_REACH + 1, 64, 0)))
                .isEqualTo(WallExpansions.Outcome.TOO_FAR);
        assertThat(WallExpansions.mark(village, new Position(12, 64, 12))).isEqualTo(WallExpansions.Outcome.ON_A_LOT);
        for (int i = 0; i < WallExpansions.MAX_MARKS; i++) {
            assertThat(WallExpansions.mark(village, new Position(-50, 64, i * 2))).isEqualTo(WallExpansions.Outcome.MARKED);
        }
        assertThat(WallExpansions.mark(village, new Position(-60, 64, 0))).isEqualTo(WallExpansions.Outcome.TOO_MANY);
    }

    @Test
    void clearing_takes_only_the_marks_away() {
        var village = village();
        var house = new Lot(ResourceId.parse("citymustgrow:house"), new Position(10, 64, 10), 7, 7);
        village.plan().add(house);
        WallExpansions.mark(village, new Position(40, 64, 0));
        WallExpansions.mark(village, new Position(-40, 64, 0));

        assertThat(WallExpansions.clear(village)).isEqualTo(2);
        assertThat(village.plan().lots()).containsExactly(house);
    }
}
