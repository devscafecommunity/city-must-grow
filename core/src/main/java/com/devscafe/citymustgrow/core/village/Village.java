package com.devscafe.citymustgrow.core.village;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Aggregate root of a village: the single source of truth that entities in the world only
 * represent. Mutated exclusively on the server thread; use {@link #snapshot()} to share it.
 */
public final class Village {

    private final VillageId id;
    private final String name;
    private VillageSite site;
    private final Stockpile stockpile;
    private final Workforce workforce;
    private final Policies policies = new Policies();
    private final WorkLedger workLedger = new WorkLedger();
    private final VillagePlan plan = new VillagePlan();
    private final Life life = new Life();
    private final SimRandom random;
    private Storehouse storehouse;
    private Construction construction;
    private final Census census;
    private int homes;
    private int level = VillageLevel.HAMLET;
    private long simulatedUntil;

    private Village(VillageId id, String name, VillageSite site, Stockpile stockpile, Workforce workforce,
                    SimRandom random, int homes, long simulatedUntil) {
        this.id = Objects.requireNonNull(id, "id");
        this.name = Objects.requireNonNull(name, "name");
        this.site = Objects.requireNonNull(site, "site");
        this.stockpile = Objects.requireNonNull(stockpile, "stockpile");
        this.stockpile.limitedBy(good -> Storage.capacity(this, good));
        this.workforce = Objects.requireNonNull(workforce, "workforce");
        this.random = Objects.requireNonNull(random, "random");
        this.census = new Census(id.value().getMostSignificantBits() ^ Long.rotateLeft(id.value().getLeastSignificantBits(), 1));
        this.homes = homes;
        this.simulatedUntil = simulatedUntil;
    }

    /**
     * Founds a new, empty village. Its random stream is derived from the world seed and the
     * village id, so the same world always produces the same village history.
     */
    public static Village found(VillageId id, VillageSite site, String name, long worldSeed, long gameTime) {
        var random = SimRandom.seeded(worldSeed).fork(id.value().getMostSignificantBits())
                .fork(id.value().getLeastSignificantBits());
        return new Village(id, name, site, new Stockpile(), new Workforce(), random, 0, gameTime);
    }

    /** Rebuilds a village from persisted state; the result shares nothing with the snapshot. */
    public static Village restore(VillageSnapshot snapshot) {
        var stockpile = new Stockpile();
        snapshot.stock().forEach(stockpile::deposit);
        var workforce = new Workforce();
        workforce.assign(snapshot.workforce());
        var village = new Village(snapshot.id(), snapshot.name(), snapshot.site(), stockpile, workforce,
                SimRandom.fromState(snapshot.randomState()), snapshot.homes(),
                snapshot.simulatedUntil());
        village.policies.restore(snapshot.jobModifiers(), snapshot.rulesLastFired());
        village.workLedger.restore(snapshot.workDelivered());
        village.storehouse = snapshot.storehouse().orElse(null);
        village.plan.restore(snapshot.lots());
        village.construction = snapshot.construction().map(Construction::restore).orElse(null);
        village.life.restore(snapshot.life());
        village.level = Math.max(VillageLevel.HAMLET, snapshot.level());
        village.census.restore(snapshot.census());
        // A village saved before it had a census counted its people only: they come, unnamed till now.
        while (village.census.living() < snapshot.population()) {
            village.census.arrive(village.day());
        }
        return village;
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

    /** The meeting point moved (the bell went into the finished town hall): the village centers there now. */
    public void relocate(Position center) {
        site = new VillageSite(center, site.landscape());
    }

    /** How many live in the village: the living of its {@link #census()}. */
    public int population() {
        return census.living();
    }

    /** The village's people by name, their families and who is in the world. */
    public Census census() {
        return census;
    }

    /** Beds observed around the meeting point: the housing capacity of the village. */
    public int homes() {
        return homes;
    }

    /** How far along the village is ({@link VillageLevel}): it starts a hamlet and only rises. */
    public int level() {
        return level;
    }

    /** Raises the village to {@code reached}; a level already passed is never lost. True if it rose. */
    public boolean raiseLevel(int reached) {
        if (reached <= level) {
            return false;
        }
        level = reached;
        return true;
    }

    /**
     * Debug: puts the village at {@code level}, up or down. Nothing else goes by this way: a
     * village earns its levels ({@link #raiseLevel}) and keeps them.
     */
    public void setLevel(int level) {
        if (level < 1) {
            throw new IllegalArgumentException("no level " + level);
        }
        this.level = level;
    }

    /** Buildings of this kind that stand (the one going up does not count yet). */
    public int standing(ResourceId building) {
        var rising = underway();
        return (int) plan.lots().stream()
                .filter(lot -> lot.building().equals(building))
                .filter(lot -> rising.filter(lot::equals).isEmpty())
                .count();
    }

    public void updateHomes(int observedHomes) {
        requireNonNegative(observedHomes);
        homes = observedHomes;
    }

    /** Decisions taken by the village's rules (job priorities, rule cooldowns). */
    public Policies policies() {
        return policies;
    }

    /** Work physically delivered since the last simulated day. */
    public WorkLedger workLedger() {
        return workLedger;
    }

    /** Where the village's buildings go. */
    public VillagePlan plan() {
        return plan;
    }

    /** Hunger, emptiness and the village's log. */
    public Life life() {
        return life;
    }

    /** The building currently going up, if any (one at a time). */
    public Optional<Construction> construction() {
        return Optional.ofNullable(construction);
    }

    /** The lot of a new building going up (a repair is not: its building still stands). */
    public Optional<Lot> underway() {
        return construction().filter(work -> !work.repair()).map(Construction::lot);
    }

    public void startConstruction(Construction started) {
        if (construction != null) {
            throw new IllegalStateException(name + " is already building " + construction.blueprint());
        }
        construction = Objects.requireNonNull(started, "started");
    }

    public void finishConstruction() {
        construction = null;
    }

    /** The village chest in the world, once the village has built one. */
    public Optional<Storehouse> storehouse() {
        return Optional.ofNullable(storehouse);
    }

    public Storehouse establishStorehouse(Position chest) {
        storehouse = new Storehouse(chest);
        return storehouse;
    }

    /** The village chest was moved to {@code chest}. */
    public void moveStorehouse(Position chest) {
        if (storehouse != null) {
            storehouse = new Storehouse(chest);
        }
    }

    /** The village chest is gone; the stock it opened onto stays the village's. */
    public void loseStorehouse() {
        storehouse = null;
    }

    public Workforce workforce() {
        return workforce;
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

    /** The day the village is living, by its own clock (what its chronicle dates by). */
    public long day() {
        return GameTime.day(simulatedUntil);
    }

    /** {@code amount} more of {@code kind} happened to the village today ({@link Incidents}). */
    public void witness(Incidents.Kind kind, long amount) {
        life.incidents().record(day(), kind, amount);
    }

    /** How many of {@code kind} the village counted these last {@link Incidents#WINDOW_DAYS} days. */
    public long lately(Incidents.Kind kind) {
        return life.incidents().recent(kind, day());
    }

    /** {@code amount} grown newcomers come to live in the village. */
    public void growPopulation(int amount) {
        requireNonNegative(amount);
        for (int i = 0; i < amount; i++) {
            census.arrive(day());
        }
    }

    /** {@code amount} children are born today to the village's couples. */
    public void bear(int amount) {
        requireNonNegative(amount);
        census.bear(amount, day());
    }

    /** Up to {@code amount} villagers leave; population never drops below zero. Returns who left. */
    public List<Inhabitant> shrinkPopulation(int amount) {
        requireNonNegative(amount);
        return census.depart(amount, day());
    }

    /** People of another village come to live here as they are. */
    public void receive(List<Inhabitant> newcomers) {
        census.receive(newcomers, day());
    }

    public void markSimulatedUntil(long gameTime) {
        simulatedUntil = gameTime;
    }

    public VillageSnapshot snapshot() {
        return new VillageSnapshot(id, name, site, population(), homes, stockpile.snapshot(), workforce.assignments(),
                policies.jobModifiers(), policies.lastFired(), workLedger.entries(), storehouse(), plan.lots(),
                construction().map(Construction::state), life.state(),
                random.state(), simulatedUntil, level, census.state());
    }

    private static void requireNonNegative(int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("amount must be >= 0: " + amount);
        }
    }
}
