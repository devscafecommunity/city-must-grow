package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.core.port.InMemoryVillageRepository;
import com.devscafe.citymustgrow.core.port.ManualGameClock;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VillageFounderTest {

    private final InMemoryVillageRepository repository = new InMemoryVillageRepository();
    private final ManualGameClock clock = new ManualGameClock();
    private final VillageFounder founder = new VillageFounder(repository, clock, 1234L);

    @Test
    void founds_and_stores_a_village_starting_at_the_current_game_time() {
        clock.advance(500);
        var id = new VillageId(new UUID(1, 1));

        var village = founder.found(id, VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "Vale Verde");

        assertThat(repository.find(id)).containsSame(village);
        assertThat(village.simulatedUntil()).isEqualTo(500);
        assertThat(village.population()).isZero();
    }

    @Test
    void the_same_id_cannot_be_founded_twice() {
        var id = new VillageId(new UUID(1, 1));
        founder.found(id, VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "A");

        assertThatThrownBy(() -> founder.found(id, VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "B")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void names_must_not_be_blank() {
        assertThatThrownBy(() -> founder.found(new VillageId(new UUID(1, 2)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "  "))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
