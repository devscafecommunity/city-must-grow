package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.core.port.GameClock;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.sim.VillageSimulator;
import com.devscafe.citymustgrow.core.village.Lifecycle;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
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
    private final Consumer<Village> syncFromWorld;
    private VillageId lastAdvanced;
    private java.util.function.Predicate<Village> enabled = village -> true;
    private Supplier<Lifecycle.Deadlines> deadlines = () -> Lifecycle.Deadlines.NEVER;

    /**
     * @param simulator the simulator to use; asked on every advance so that reloaded content
     *                  (economy, rules) takes effect without restarting
     */
    public SimulationService(VillageRepository repository, GameClock clock, Supplier<VillageSimulator> simulator) {
        this(repository, clock, simulator, village -> { });
    }

    /**
     * @param syncFromWorld applied to a village right before it is simulated, so that changes made
     *                      in the world (goods taken from its warehouse) count before it eats or builds
     */
    public SimulationService(VillageRepository repository, GameClock clock, Supplier<VillageSimulator> simulator,
                             Consumer<Village> syncFromWorld) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.simulator = Objects.requireNonNull(simulator, "simulator");
        this.syncFromWorld = Objects.requireNonNull(syncFromWorld, "syncFromWorld");
    }

    /** Villages for which {@code enabled} is false are left as they are (config switch); they catch up when it turns on. */
    public SimulationService skipping(java.util.function.Predicate<Village> enabled) {
        this.enabled = Objects.requireNonNull(enabled, "enabled");
        return this;
    }

    /** Villages empty past these deadlines are dissolved (R0.3); asked each time so a config reload counts. */
    public SimulationService dissolving(Supplier<Lifecycle.Deadlines> deadlines) {
        this.deadlines = Objects.requireNonNull(deadlines, "deadlines");
        return this;
    }

    public void advanceNext() {
        nextVillage(repository.all().stream().filter(enabled).toList()).ifPresent(this::advance);
    }

    private void advance(Village village) {
        syncFromWorld.accept(village);
        simulator.get().advanceTo(village, clock.gameTime());
        lastAdvanced = village.id();
        if (deadlines.get().of(village.life().emptyDays()) == Lifecycle.DISSOLVED) {
            repository.remove(village.id());
            return;
        }
        repository.save(village);
    }

    private Optional<Village> nextVillage(List<Village> villages) {
        return villages.stream()
                .filter(village -> lastAdvanced == null || village.id().compareTo(lastAdvanced) > 0)
                .findFirst()
                .or(() -> villages.stream().findFirst());
    }
}
