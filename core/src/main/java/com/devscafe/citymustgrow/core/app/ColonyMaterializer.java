package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.core.colony.ColonyBook;
import com.devscafe.citymustgrow.core.colony.ColonySettings;
import com.devscafe.citymustgrow.core.colony.Settled;
import com.devscafe.citymustgrow.core.colony.SiteGround;
import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.network.NetworkStore;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.port.GameClock;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillagePlan;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Use case (R2.31, R2.32, R2.33): builds the colonies that were founded as data. A colony waits
 * until its chunks are loaded (nothing is force-loaded), then the real land is judged with the
 * lot planner: if {@code minLots} houses fit around the site the colony gets its bell; if not, the
 * center is moved around the site, a few places a turn. Land that never fits (a player built on
 * it, a claim covers it, it is not what the generator promised) makes the colony fail once
 * {@code returnAfterDays} have passed: its people go home, part of the kit is lost and the site is
 * remembered as unfit.
 *
 * <p>Player builds and claims need no check of their own: the terrain port already treats them as
 * blocked, so land in use simply never fits.
 */
public final class ColonyMaterializer {

    public static final String BUILT = "colony_built";
    public static final String RETURNED = "colony_returned";

    private static final ResourceId HOUSE = ResourceId.parse("house");
    private static final int HOUSE_SIZE = 6;

    private final VillageRepository repository;
    private final NetworkStore store;
    private final GameClock clock;
    private final Supplier<ColonySettings> settings;
    private final SiteGround ground;
    private final LotPlanner planner = new LotPlanner(LotPlanner.Settings.defaults());
    /** Which center each waiting colony tries next; starts over after a restart. */
    private final Map<com.devscafe.citymustgrow.core.village.VillageId, Integer> cursor = new TreeMap<>();

    public ColonyMaterializer(VillageRepository repository, NetworkStore store, GameClock clock,
                              Supplier<ColonySettings> settings, SiteGround ground) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.store = Objects.requireNonNull(store, "store");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.ground = Objects.requireNonNull(ground, "ground");
    }

    private Supplier<com.devscafe.citymustgrow.core.network.NetworkSettings> network =
            com.devscafe.citymustgrow.core.network.NetworkSettings::defaults;

    /** The network settings that say how much friendship plans a road (R2.35). */
    public ColonyMaterializer withNetwork(Supplier<com.devscafe.citymustgrow.core.network.NetworkSettings> settings) {
        this.network = Objects.requireNonNull(settings, "settings");
        return this;
    }

    /** One pass: every waiting colony with loaded land tries one place. */
    public void step() {
        var book = store.network().colonies();
        long day = GameTime.day(clock.gameTime());
        boolean changed = false;
        for (var colony : book.waiting()) {
            var village = repository.find(colony.village());
            if (village.isEmpty()) {
                book.built(colony.village());
                changed = true;
            } else if (ground.loaded(village.get().site().center())) {
                changed |= tryBuild(book, colony, village.get(), day);
            }
        }
        if (changed) {
            store.changed();
        }
    }

    private boolean tryBuild(ColonyBook book, Settled colony, Village village, long day) {
        var config = settings.get();
        var centers = centers(village.site().center(), config);
        int next = cursor.getOrDefault(colony.village(), 0);
        if (next < centers.size()) {
            var spot = centers.get(next);
            cursor.put(colony.village(), next + 1);
            if (fits(spot, config)) {
                var bell = ground.anchor(spot);
                village.relocate(bell);
                village.life().chronicle().record(day, BUILT, 0);
                repository.save(village);
                // The route to the mother village: friendly enough for a road, and she feeds the colony meanwhile (R2.35).
                var link = com.devscafe.citymustgrow.core.network.Link.between(colony.origin(), colony.village());
                var net = network.get();
                var meshed = store.network();
                meshed.adjustAffinity(link, Math.max(0, net.roadAffinity() - meshed.affinity(link)), net.maxAffinity());
                book.supportUntil(colony.village(), day + config.pace().supportDays());
                book.built(colony.village());
                cursor.remove(colony.village());
                return true;
            }
            return false;
        }
        // Every place tried: the land is unfit. Wait out the deadline, trying again, then give up.
        cursor.remove(colony.village());
        var failing = colony.failing(day);
        if (failing != colony) {
            book.settle(failing);
        }
        if (day - failing.failingSince().orElse(day) >= config.returnAfterDays()) {
            fail(book, colony, village, day);
        }
        return true;
    }

    /** The place itself, then eight directions at every step out to the shift radius. */
    private static List<Position> centers(Position site, ColonySettings config) {
        var centers = new ArrayList<Position>();
        centers.add(site);
        for (int reach = config.shiftStep(); reach <= config.shiftRadius(); reach += config.shiftStep()) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dz != 0) {
                        centers.add(new Position(site.x() + dx * reach, site.y(), site.z() + dz * reach));
                    }
                }
            }
        }
        return centers;
    }

    /** Whether {@code minLots} houses fit around {@code center}. */
    private boolean fits(Position center, ColonySettings config) {
        var scratch = new VillagePlan();
        for (int i = 0; i < config.minLots(); i++) {
            var lot = planner.plan(HOUSE, HOUSE_SIZE, HOUSE_SIZE, center, scratch, ground.terrain());
            if (lot.isEmpty()) {
                return false;
            }
            scratch.add(lot.get());
        }
        return true;
    }

    /** The colony failed: its people go home, half the kit is lost, the site is remembered as unfit (R2.32). */
    private void fail(ColonyBook book, Settled colony, Village village, long day) {
        int people = village.population();
        repository.find(colony.origin()).ifPresent(origin -> {
            origin.growPopulation(people);
            village.stockpile().snapshot().forEach((good, n) -> origin.stockpile().deposit(good, n / 2));
            origin.life().chronicle().record(day, RETURNED, people);
            repository.save(origin);
        });
        book.reject(colony.origin(), village.site().center());
        repository.remove(village.id());
        store.network().forget(village.id());
        book.built(colony.village());
    }
}
