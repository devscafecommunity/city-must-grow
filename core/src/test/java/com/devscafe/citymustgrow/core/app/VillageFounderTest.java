package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.core.port.InMemoryVillageRepository;
import com.devscafe.citymustgrow.core.port.ManualGameClock;
import com.devscafe.citymustgrow.core.village.VillageId;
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

        var village = founder.found(id, "Vale Verde");

        assertThat(repository.find(id)).containsSame(village);
        assertThat(village.simulatedUntil()).isEqualTo(500);
        assertThat(village.population()).isZero();
    }

    @Test
    void the_same_id_cannot_be_founded_twice() {
        var id = new VillageId(new UUID(1, 1));
        founder.found(id, "A");

        assertThatThrownBy(() -> founder.found(id, "B")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void names_must_not_be_blank() {
        assertThatThrownBy(() -> founder.found(new VillageId(new UUID(1, 2)), "  "))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
