package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import java.util.Objects;

/**
 * Aggregate root of a village: the single source of truth that entities in the world only
 * represent. Mutated exclusively on the server thread; use {@link #snapshot()} to share it.
 */
public final class Village {

    private final VillageId id;
    private final String name;
    private final VillageSite site;
    private final Stockpile stockpile;
    private final SimRandom random;
    private int population;
    private long simulatedUntil;

    private Village(VillageId id, String name, VillageSite site, Stockpile stockpile, SimRandom random,
                    int population, long simulatedUntil) {
        this.id = Objects.requireNonNull(id, "id");
        this.name = Objects.requireNonNull(name, "name");
        this.site = Objects.requireNonNull(site, "site");
        this.stockpile = Objects.requireNonNull(stockpile, "stockpile");
        this.random = Objects.requireNonNull(random, "random");
        this.population = population;
        this.simulatedUntil = simulatedUntil;
    }

    /**
     * Founds a new, empty village. Its random stream is derived from the world seed and the
     * village id, so the same world always produces the same village history.
     */
    public static Village found(VillageId id, VillageSite site, String name, long worldSeed, long gameTime) {
        var random = SimRandom.seeded(worldSeed).fork(id.value().getMostSignificantBits())
                .fork(id.value().getLeastSignificantBits());
        return new Village(id, name, site, new Stockpile(), random, 0, gameTime);
    }

    /** Rebuilds a village from persisted state; the result shares nothing with the snapshot. */
    public static Village restore(VillageSnapshot snapshot) {
        var stockpile = new Stockpile();
        snapshot.stock().forEach(stockpile::deposit);
        return new Village(snapshot.id(), snapshot.name(), snapshot.site(), stockpile,
                SimRandom.fromState(snapshot.randomState()), snapshot.population(), snapshot.simulatedUntil());
    }

    public VillageId id() {
        return id;
    }

    public String name() {
        return name;
    }

    public VillageSite site() {
        return site;
    }

    public int population() {
        return population;
    }

    public Stockpile stockpile() {
        return stockpile;
    }

    /** The village's own deterministic random stream; its state is part of the save data. */
    public SimRandom random() {
        return random;
    }

    /** Game time (ticks) up to which the abstract simulation has been applied. */
    public long simulatedUntil() {
        return simulatedUntil;
    }

    public void growPopulation(int amount) {
        requireNonNegative(amount);
        population += amount;
    }

    /** Removes up to {@code amount} villagers; population never drops below zero. */
    public void shrinkPopulation(int amount) {
        requireNonNegative(amount);
        population = Math.max(0, population - amount);
    }

    public void markSimulatedUntil(long gameTime) {
        simulatedUntil = gameTime;
    }

    public VillageSnapshot snapshot() {
        return new VillageSnapshot(id, name, site, population, stockpile.snapshot(), random.state(), simulatedUntil);
    }

    private static void requireNonNegative(int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("amount must be >= 0: " + amount);
        }
    }
}
