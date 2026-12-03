package com.devscafe.citymustgrow.core.port;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Behaviour every {@link VillageRepository} implementation must honour (Liskov). Adapter
 * tests extend this class and only provide {@link #newRepository()}.
 */
public abstract class VillageRepositoryContract {

    protected abstract VillageRepository newRepository();

    protected static Village village(long idBits, String name) {
        return Village.found(new VillageId(new UUID(0, idBits)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS), name, 42L, 0L);
    }

    @Test
    void unknown_village_is_absent() {
        assertThat(newRepository().find(new VillageId(new UUID(9, 9)))).isEmpty();
    }

    @Test
    void saved_village_can_be_found() {
        var repository = newRepository();
        var village = village(1, "Pedra Alta");

        repository.save(village);

        assertThat(repository.find(village.id()))
                .hasValueSatisfying(found -> assertThat(found.snapshot()).isEqualTo(village.snapshot()));
    }

    @Test
    void all_is_sorted_by_id_for_determinism() {
        var repository = newRepository();
        repository.save(village(3, "C"));
        repository.save(village(1, "A"));
        repository.save(village(2, "B"));

        assertThat(repository.all()).extracting(Village::name).containsExactly("A", "B", "C");
    }

    @Test
    void saving_again_replaces_instead_of_duplicating() {
        var repository = newRepository();
        var village = village(1, "A");
        repository.save(village);
        village.growPopulation(3);

        repository.save(village);

        assertThat(repository.all()).hasSize(1);
        assertThat(repository.find(village.id())).hasValueSatisfying(v -> assertThat(v.population()).isEqualTo(3));
    }

    @Test
    void removed_village_is_gone() {
        var repository = newRepository();
        var village = village(1, "A");
        repository.save(village);

        repository.remove(village.id());

        assertThat(repository.find(village.id())).isEmpty();
        assertThat(repository.all()).isEmpty();
    }
}
