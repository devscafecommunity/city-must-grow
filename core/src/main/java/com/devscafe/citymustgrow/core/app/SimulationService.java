package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.core.port.GameClock;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.sim.VillageSimulator;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Use case: keep every village's abstract simulation up to date with the game clock.
 *
 * <p>Each call advances exactly one village, cycling through all of them in id order. Run it
 * as a {@link com.devscafe.citymustgrow.core.kernel.TickScheduler} job so the cost per tick
 * stays flat no matter how many villages exist.
 */
public final class SimulationService {

    private final VillageRepository repository;
    private final GameClock clock;
    private final Supplier<VillageSimulator> simulator;
    private VillageId lastAdvanced;

    /**
     * @param simulator the simulator to use; asked on every advance so that reloaded content
     *                  (economy, rules) takes effect without restarting
     */
    public SimulationService(VillageRepository repository, GameClock clock, Supplier<VillageSimulator> simulator) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.simulator = Objects.requireNonNull(simulator, "simulator");
    }

    public void advanceNext() {
        nextVillage(repository.all()).ifPresent(this::advance);
    }

    private void advance(Village village) {
        simulator.get().advanceTo(village, clock.gameTime());
        repository.save(village);
        lastAdvanced = village.id();
    }

    private Optional<Village> nextVillage(List<Village> villages) {
        return villages.stream()
                .filter(village -> lastAdvanced == null || village.id().compareTo(lastAdvanced) > 0)
                .findFirst()
                .or(() -> villages.stream().findFirst());
    }
}
