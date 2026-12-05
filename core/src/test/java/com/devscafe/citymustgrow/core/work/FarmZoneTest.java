package com.devscafe.citymustgrow.core.work;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class FarmZoneTest {

    private final Village village = Village.found(new VillageId(new UUID(0, 1)),
            VillageSite.at(new Position(0, 64, 0), Landscape.PLAINS), "Quintas", 1L, 0L);

    @Test
    void crops_near_the_center_are_the_villages() {
        assertThat(FarmZone.contains(village, new Position(10, 64, 10))).isTrue();
        assertThat(FarmZone.contains(village, new Position(15, 64, 15))).isFalse();
    }

    @Test
    void crops_on_a_farm_lot_are_the_villages_even_far_from_the_center() {
        village.plan().add(new Lot(FarmZone.FARM, new Position(40, 64, 40), 6, 6));

        assertThat(FarmZone.contains(village, new Position(43, 64, 43))).isTrue();
        assertThat(FarmZone.contains(village, new Position(40, 64, 40 - 1))).isTrue();
        assertThat(FarmZone.contains(village, new Position(40, 64, 36))).isFalse();
    }

    @Test
    void only_farm_lots_count() {
        village.plan().add(new Lot(com.devscafe.citymustgrow.api.ResourceId.parse("citymustgrow:house"),
                new Position(40, 64, 40), 6, 6));

        assertThat(FarmZone.contains(village, new Position(43, 64, 43))).isFalse();
    }
}
