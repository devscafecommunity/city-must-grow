package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VillageRestoreTest {

    @Test
    void restoring_a_snapshot_reproduces_the_same_state_and_future() {
        var original = Village.found(new VillageId(new UUID(4, 2)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "Porto Névoa", 77L, 100L);
        original.growPopulation(6);
        original.stockpile().deposit(ResourceId.parse("bread"), 30);
        original.random().nextLong();
        original.markSimulatedUntil(48_000L);

        var restored = Village.restore(original.snapshot());

        assertThat(restored.snapshot()).isEqualTo(original.snapshot());
        assertThat(restored.random().nextLong()).isEqualTo(original.random().nextLong());
    }

    @Test
    void restored_village_is_independent_of_the_snapshot_source() {
        var original = Village.found(new VillageId(new UUID(4, 2)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "A", 1L, 0L);
        var restored = Village.restore(original.snapshot());

        restored.stockpile().deposit(ResourceId.parse("bread"), 5);

        assertThat(original.stockpile().amount(ResourceId.parse("bread"))).isZero();
    }
}
