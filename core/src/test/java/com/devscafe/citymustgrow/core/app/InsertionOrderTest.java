package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.economy.DefaultEconomy;
import com.devscafe.citymustgrow.core.port.InMemoryVillageRepository;
import com.devscafe.citymustgrow.core.port.ManualGameClock;
import com.devscafe.citymustgrow.core.rules.DefaultRules;
import com.devscafe.citymustgrow.core.sim.StandardSystems;
import com.devscafe.citymustgrow.core.sim.VillageSimulator;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.core.village.VillageSnapshot;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;

/**
 * Determinism audit (R0.13): a village's randomness comes from its own stable id, never from the
 * order villages were loaded or saved in, so the same villages simulated after being added in any
 * order come out identical, snapshot for snapshot.
 */
class InsertionOrderTest {

    private static final long DAY = VillageSimulator.TICKS_PER_DAY;
    private static final long WORLD_SEED = 20_261_205L;

    private static List<VillageSnapshot> simulate(List<Integer> order, int days) {
        var repository = new InMemoryVillageRepository();
        var clock = new ManualGameClock();
        var simulator = new VillageSimulator(StandardSystems.of(DefaultEconomy.create(), DefaultRules.book()), 10_000);
        var service = new SimulationService(repository, clock, () -> simulator);
        for (int index : order) {
            var village = Village.found(new VillageId(new UUID(7, index)),
                    VillageSite.at(new Position(index * 100, 64, 0), Landscape.PLAINS), "Vila " + index, WORLD_SEED, 0L);
            village.growPopulation(3 + index);
            village.updateHomes(4 + index);
            village.stockpile().deposit(ResourceId.parse("bread"), 20L * index);
            repository.save(village);
        }
        for (int day = 0; day < days; day++) {
            clock.advance(DAY);
            for (int turn = 0; turn < order.size(); turn++) {
                service.advanceNext();
            }
        }
        return repository.all().stream().map(Village::snapshot).toList();
    }

    @Property(tries = 25)
    void villages_added_in_any_order_simulate_to_the_same_snapshots(@ForAll @IntRange(min = 0, max = 10_000) int shuffleSeed,
                                                                    @ForAll @IntRange(min = 5, max = 40) int days) {
        var inOrder = new ArrayList<>(List.of(1, 2, 3, 4, 5, 6));
        var shuffled = new ArrayList<>(inOrder);
        Collections.shuffle(shuffled, new Random(shuffleSeed));

        assertThat(simulate(shuffled, days)).isEqualTo(simulate(inOrder, days));
    }
}
