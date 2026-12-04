package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.port.InMemoryVillageRepository;
import com.devscafe.citymustgrow.core.port.ManualGameClock;
import com.devscafe.citymustgrow.core.sim.VillageSimulator;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class SimulationServiceTest {

    private static final long DAY = VillageSimulator.TICKS_PER_DAY;

    private final InMemoryVillageRepository repository = new InMemoryVillageRepository();
    private final ManualGameClock clock = new ManualGameClock();
    private final List<String> simulated = new ArrayList<>();
    private final VillageSimulator simulator =
            new VillageSimulator(List.of((village, day) -> simulated.add(village.name())), 100);
    private final SimulationService service = new SimulationService(repository, clock, () -> simulator);

    private Village add(long idBits, String name) {
        var village = Village.found(new VillageId(new UUID(0, idBits)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS), name, 1L, 0L);
        repository.save(village);
        return village;
    }

    @Test
    void advances_one_village_per_call_in_id_order_and_wraps_around() {
        add(2, "B");
        add(1, "A");
        clock.advance(DAY);

        service.advanceNext();
        service.advanceNext();
        clock.advance(DAY);
        service.advanceNext();

        assertThat(simulated).containsExactly("A", "B", "A");
    }

    @Test
    void picks_up_villages_founded_after_it_started() {
        add(1, "A");
        clock.advance(DAY);
        service.advanceNext();

        add(2, "B");
        service.advanceNext();

        assertThat(simulated).containsExactly("A", "B");
    }

    @Test
    void uses_the_current_simulator_on_every_advance() {
        add(1, "A");
        var swapped = new ArrayList<String>();
        var current = new AtomicReference<>(simulator);
        var dynamic = new SimulationService(repository, clock, current::get);
        clock.advance(DAY);
        dynamic.advanceNext();

        current.set(new VillageSimulator(List.of((village, day) -> swapped.add(village.name())), 100));
        clock.advance(DAY);
        dynamic.advanceNext();

        assertThat(simulated).containsExactly("A");
        assertThat(swapped).containsExactly("A");
    }

    @Test
    void does_nothing_without_villages() {
        service.advanceNext();

        assertThat(simulated).isEmpty();
    }

    @Test
    void persists_the_advanced_village() {
        var saved = new ArrayList<VillageId>();
        var village = add(1, "A");
        var recording = new RecordingRepository(repository, saved);
        clock.advance(2 * DAY);

        new SimulationService(recording, clock, () -> simulator).advanceNext();

        assertThat(saved).containsExactly(village.id());
        assertThat(village.simulatedUntil()).isEqualTo(2 * DAY);
    }

    @Test
    void the_world_is_synced_into_a_village_right_before_it_is_simulated() {
        var order = new ArrayList<String>();
        var village = add(1, "A");
        var sim = new VillageSimulator(List.of((v, day) -> order.add("simulate " + v.name())), 100);
        var withSync = new SimulationService(repository, clock, () -> sim, v -> order.add("sync " + v.name()));
        clock.advance(DAY);

        withSync.advanceNext();

        assertThat(order).containsExactly("sync A", "simulate A");
        assertThat(village.simulatedUntil()).isEqualTo(DAY);
    }
}
