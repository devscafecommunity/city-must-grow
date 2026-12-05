package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.naming.VillageNamer;
import com.devscafe.citymustgrow.core.port.GameClock;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.sim.VillageSimulator;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Use case: turn observed settlements into villages.
 *
 * <p>A meeting point that is already a village's center refreshes that village's homes.
 * Otherwise, one with at least {@link #MIN_HOMES} homes becomes a village unless another
 * village center is closer than {@link #MIN_SPACING} blocks. Identity and name are derived
 * from the world seed, the dimension and the position, so the same world always produces the
 * same villages regardless of exploration order. A new village starts with its founding stock.
 */
public final class SettlementDetector {

    public static final int MIN_HOMES = 3;
    public static final int MIN_SPACING = 96;

    private static final long NAME_SALT = 0x4E414D45L;
    private static final long MIN_SPACING_SQUARED = (long) MIN_SPACING * MIN_SPACING;

    private final VillageRepository repository;
    private final GameClock clock;
    private final VillageFounder founder;
    private final VillageNamer namer;
    private final long worldSeed;
    private final long dimensionSalt;
    private final Supplier<Map<ResourceId, Long>> founding;
    private Supplier<DetectionRules> rules = () -> DetectionRules.DEFAULT;
    private java.util.function.IntSupplier mergeWithin = () -> VillageMerger.DEFAULT_DISTANCE;

    public SettlementDetector(VillageRepository repository, GameClock clock, VillageNamer namer,
                              long worldSeed, long dimensionSalt) {
        this(repository, clock, namer, worldSeed, dimensionSalt, Map::of);
    }

    /**
     * @param founding what a village found in the world starts with (data packs): it already lived
     *                 there, so it has some wood, stone, food and emeralds to begin with
     */
    public SettlementDetector(VillageRepository repository, GameClock clock, VillageNamer namer,
                              long worldSeed, long dimensionSalt, Supplier<Map<ResourceId, Long>> founding) {
        this.founding = founding;
        this.repository = repository;
        this.clock = clock;
        this.founder = new VillageFounder(repository, clock, worldSeed);
        this.namer = namer;
        this.worldSeed = worldSeed;
        this.dimensionSalt = dimensionSalt;
    }

    /** Villages whose centers are closer than this many blocks (0: never) are merged on every scan. */
    public SettlementDetector mergingWithin(java.util.function.IntSupplier blocks) {
        this.mergeWithin = blocks;
        return this;
    }

    /** The minimums a settlement must meet (configurable); the default asks for {@link #MIN_HOMES} beds. */
    public SettlementDetector withRules(Supplier<DetectionRules> rules) {
        this.rules = rules;
        return this;
    }

    /**
     * Why a settlement is not (or would not become) a village: missing beds or free villagers, or
     * another village's center too near. Empty when it passes, or when it is already a village.
     */
    public List<String> whyNot(Settlement settlement) {
        var existing = repository.all();
        if (existing.stream().anyMatch(village -> village.site().center().equals(settlement.meetingPoint()))) {
            return List.of();
        }
        var reasons = new ArrayList<>(rules.get().shortfalls(settlement));
        existing.stream()
                .filter(village -> village.site().center().horizontalDistanceSquared(settlement.meetingPoint()) < MIN_SPACING_SQUARED)
                .map(village -> "too close to " + village.name() + " (less than " + MIN_SPACING + " blocks)")
                .forEach(reasons::add);
        return reasons;
    }

    /** Founds every new village among {@code candidates}; returns the villages created. */
    public List<Village> detect(List<Settlement> candidates) {
        new VillageMerger(repository, mergeWithin.getAsInt()).mergeNeighbours(clock.gameTime() / VillageSimulator.TICKS_PER_DAY);
        var existing = repository.all();
        refreshHomes(existing, candidates);
        var centers = new ArrayList<Position>(existing.stream().map(village -> village.site().center()).toList());
        var names = new LinkedHashSet<String>(existing.stream().map(Village::name).toList());
        var founded = new ArrayList<Village>();

        var eligible = candidates.stream()
                .filter(candidate -> rules.get().shortfalls(candidate).isEmpty())
                .sorted(Comparator.comparing(Settlement::meetingPoint))
                .toList();
        for (var candidate : eligible) {
            if (!isFarFromAll(candidate.meetingPoint(), centers)) {
                continue;
            }
            var village = found(candidate, names);
            centers.add(candidate.meetingPoint());
            names.add(village.name());
            founded.add(village);
        }
        return founded;
    }

    private void refreshHomes(List<Village> villages, List<Settlement> candidates) {
        // Several villages may share a center (e.g. founded by command); the lowest id owns it.
        var byCenter = villages.stream().collect(Collectors.toMap(
                village -> village.site().center(), village -> village, (first, ignored) -> first, LinkedHashMap::new));
        for (var candidate : candidates) {
            var village = byCenter.get(candidate.meetingPoint());
            if (village != null && village.homes() != candidate.homes()) {
                village.updateHomes(candidate.homes());
                repository.save(village);
            }
        }
    }

    private Village found(Settlement settlement, Set<String> takenNames) {
        var random = SimRandom.seeded(worldSeed).fork(dimensionSalt).fork(settlement.meetingPoint().seedKey());
        var id = new VillageId(new UUID(random.nextLong(), random.nextLong()));
        var name = namer.name(settlement.landscape(), random.fork(NAME_SALT), takenNames);
        var village = founder.found(id, VillageSite.at(settlement.meetingPoint(), settlement.landscape()), name);
        village.growPopulation(settlement.residents());
        village.updateHomes(settlement.homes());
        founding.get().forEach((item, amount) -> {
            if (amount > 0) {
                village.stockpile().deposit(item, amount);
            }
        });
        repository.save(village);
        return village;
    }

    private static boolean isFarFromAll(Position point, List<Position> centers) {
        return centers.stream().allMatch(center -> center.horizontalDistanceSquared(point) >= MIN_SPACING_SQUARED);
    }
}
