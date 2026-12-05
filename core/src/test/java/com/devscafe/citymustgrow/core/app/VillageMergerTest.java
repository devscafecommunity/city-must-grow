package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.port.InMemoryVillageRepository;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VillageMergerTest {

    private static final ResourceId BREAD = ResourceId.parse("bread");

    private final InMemoryVillageRepository repository = new InMemoryVillageRepository();
    private final VillageMerger merger = new VillageMerger(repository, 32);

    private Village village(long id, int x, int people, long bread) {
        var village = Village.found(new VillageId(new UUID(0, id)),
                VillageSite.at(new Position(x, 64, 0), Landscape.PLAINS), "V" + id, 1, 0);
        village.growPopulation(people);
        village.stockpile().deposit(BREAD, bread);
        repository.save(village);
        return village;
    }

    @Test
    void near_villages_become_one_and_the_stock_moves_exactly_once() {
        var first = village(1, 0, 5, 100);
        var second = village(2, 20, 3, 40);
        var elsewhere = village(3, 500, 4, 10);

        var absorbed = merger.mergeNeighbours(7);

        assertThat(absorbed).containsExactly(second);
        assertThat(repository.all()).containsExactly(first, elsewhere);
        assertThat(first.stockpile().amount(BREAD)).isEqualTo(140);
        assertThat(first.population()).isEqualTo(8);
        assertThat(second.stockpile().amount(BREAD)).isZero();
        assertThat(first.life().chronicle().entries()).extracting(entry -> entry.key()).contains(VillageMerger.MERGED);
    }

    @Test
    void merging_twice_changes_nothing_more() {
        var first = village(1, 0, 5, 100);
        village(2, 20, 3, 40);
        merger.mergeNeighbours(0);

        assertThat(merger.mergeNeighbours(1)).isEmpty();
        assertThat(first.stockpile().amount(BREAD)).isEqualTo(140);
    }

    @Test
    void villages_founded_at_one_spot_on_purpose_are_left_alone() {
        village(1, 0, 5, 100);
        village(2, 0, 3, 40);

        assertThat(merger.mergeNeighbours(0)).isEmpty();
        assertThat(repository.all()).hasSize(2);
    }

    @Test
    void what_the_warehouse_chest_shows_stays_in_the_chest_not_in_two_places() {
        var first = village(1, 0, 5, 0);
        var second = village(2, 20, 3, 100);
        second.establishStorehouse(new Position(20, 64, 1));
        second.storehouse().orElseThrow().reconcile(second.stockpile(), java.util.Map.of(BREAD, 100L), 27, item -> 64);

        merger.mergeNeighbours(0);

        assertThat(first.stockpile().amount(BREAD)).isZero();
    }
}
