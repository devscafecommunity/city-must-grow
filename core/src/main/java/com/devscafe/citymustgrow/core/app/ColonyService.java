package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.colony.ColonyBook;
import com.devscafe.citymustgrow.core.colony.ColonySettings;
import com.devscafe.citymustgrow.core.colony.Eligibility;
import com.devscafe.citymustgrow.core.colony.Lineage;
import com.devscafe.citymustgrow.core.colony.Expedition;
import com.devscafe.citymustgrow.core.colony.Settled;
import com.devscafe.citymustgrow.core.colony.SiteProbe;
import com.devscafe.citymustgrow.core.colony.SiteSearch;
import com.devscafe.citymustgrow.core.economy.Economy;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.naming.VillageNamer;
import com.devscafe.citymustgrow.core.network.NetworkSettings;
import com.devscafe.citymustgrow.core.network.NetworkStore;
import com.devscafe.citymustgrow.core.port.GameClock;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.Objects;
import java.util.OptionalLong;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * Use case: the decision half of colonization (R2.17-R2.20, R2.24-R2.26). A village with no line
 * that stands alone becomes the root of one; a line that meets another village stops expanding for
 * good; a village that is ready and free of obstacles starts a search; searches advance a few
 * candidates at a time without loading a chunk, and end in a proposed site (kept until its settlers
 * go) or in nothing, after which the village rests for its cooldown.
 *
 * <p>A proposal then sets out as an {@link Expedition} (R2.28): its people and kit leave the origin's
 * population and stock at once and travel for {@link NetworkSettings#travelDays} days (R2.29), with a
 * small chance of disaster. On arrival the colony is founded as data (R2.31): a village with its
 * lineage, people and kit, waiting for {@link ColonyMaterializer} to build it.
 */
public final class ColonyService {

    public static final String SEARCH_BEGINS = "colony_search_begins";
    public static final String SITE_FOUND = "colony_site_found";
    public static final String SEARCH_FAILED = "colony_search_failed";
    public static final String CONTACT = "colony_contact";
    public static final String DEPARTS = "colony_departs";
    public static final String ARRIVED = "colony_arrived";
    public static final String LOST = "colony_lost";
    public static final String FOUNDED = "colony_founded";

    private final VillageRepository repository;
    private final NetworkStore store;
    private final GameClock clock;
    private final Supplier<ColonySettings> settings;
    private final Supplier<Economy> economy;
    private final SiteProbe probe;
    private final ToIntFunction<Village> cartographerLevel;
    private final Predicate<Village> allowed;
    private final long worldSeed;
    private final Supplier<NetworkSettings> network;
    private final VillageNamer namer;
    private final VillageFounder founder;

    /**
     * @param cartographerLevel level of a village's cartographer, 0 if it has none
     * @param allowed           villages the server's switches let colonize
     */
    public ColonyService(VillageRepository repository, NetworkStore store, GameClock clock,
                         Supplier<ColonySettings> settings, Supplier<Economy> economy, SiteProbe probe,
                         ToIntFunction<Village> cartographerLevel, Predicate<Village> allowed, long worldSeed) {
        this(repository, store, clock, settings, economy, probe, cartographerLevel, allowed, worldSeed,
                NetworkSettings::defaults, VillageNamer.defaults());
    }

    /**
     * @param network asked for the travel speed of expeditions
     * @param namer   gives the colonies their names
     */
    public ColonyService(VillageRepository repository, NetworkStore store, GameClock clock,
                         Supplier<ColonySettings> settings, Supplier<Economy> economy, SiteProbe probe,
                         ToIntFunction<Village> cartographerLevel, Predicate<Village> allowed, long worldSeed,
                         Supplier<NetworkSettings> network, VillageNamer namer) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.store = Objects.requireNonNull(store, "store");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.economy = Objects.requireNonNull(economy, "economy");
        this.probe = Objects.requireNonNull(probe, "probe");
        this.cartographerLevel = Objects.requireNonNull(cartographerLevel, "cartographerLevel");
        this.allowed = Objects.requireNonNull(allowed, "allowed");
        this.worldSeed = worldSeed;
        this.network = Objects.requireNonNull(network, "network");
        this.namer = Objects.requireNonNull(namer, "namer");
        this.founder = new VillageFounder(repository, clock, worldSeed);
    }

    private ColonyBook book() {
        return store.network().colonies();
    }

    /** Why {@code village} may not look for a site now ({@code GO} if it may). */
    public Eligibility.Verdict verdict(Village village) {
        var config = settings.get();
        var book = book();
        var lineage = book.lineage(village.id());
        var villages = repository.all();
        var food = economy.get().diet();
        long need = food.dailyNeed(village.population());
        long kitFood = food.dailyNeed(config.people()) * config.composition().foodDays();
        long foodDays = need == 0 ? Long.MAX_VALUE : Math.max(0, food.nutritionIn(village.stockpile()) - kitFood) / need;
        boolean kitReady = config.composition().materials().entrySet().stream()
                .allMatch(entry -> village.stockpile().amount(entry.getKey()) >= entry.getValue());
        var root = lineage.map(line -> line.root());
        return Eligibility.of(config, new Eligibility.Facts(lineage,
                root.filter(book::contacted).isPresent(),
                book.process(village.id()).isPresent() || book.expedition(village.id()).isPresent(),
                root.map(book::members).orElse(0L),
                villages.stream().filter(other -> book.lineage(other.id()).isPresent() && sameRegion(config, village, other)).count(),
                book.childrenOf(village.id()), village.population(), foodDays, kitReady, cartographerLevel.applyAsInt(village),
                book.lastSearch(village.id()), GameTime.day(clock.gameTime()), book.colonies(),
                root.map(book::lastFounding).orElse(OptionalLong.empty())));
    }

    /**
     * One pass: enrolls isolated roots, notes contact, starts the searches that may start and
     * advances the running ones by at most {@code budget} candidates in all.
     */
    public void step(int budget) {
        var config = settings.get();
        if (!config.enabled()) {
            return;
        }
        long day = GameTime.day(clock.gameTime());
        var book = book();
        var villages = repository.all().stream().filter(village -> village.population() > 0 && allowed.test(village)).toList();
        boolean changed = false;
        for (var village : villages) {
            changed |= enrollOrContact(config, book, village, repository.all(), day);
        }
        for (var expedition : book.expeditions()) {
            if (expedition.arrivalDay() <= day) {
                arrive(config, book, expedition, day);
                changed = true;
            }
        }
        changed |= support(config, book, day);
        int left = budget;
        var search = new SiteSearch(config, worldSeed);
        for (var village : villages) {
            var process = book.process(village.id());
            if (process.isPresent() && !hasCartographer(config, book, village)) {
                continue; // no cartographer (dead, away, unloaded): the process waits, it is not cancelled (R2.23)
            }
            if (process.isPresent() && process.get().done()) {
                if (book.lineage(village.id()).filter(line -> book.contacted(line.root())).isPresent()) {
                    book.end(village.id(), day); // met another village while the site was ready: nobody goes now (R2.19)
                    changed = true;
                } else {
                    changed |= depart(config, book, village, process.get().best().orElseThrow(), day);
                }
            } else if (process.isPresent()) {
                if (book.lineage(village.id()).filter(line -> book.contacted(line.root())).isPresent()) {
                    book.end(village.id(), day); // met another village mid-search: no new process (R2.19)
                    changed = true;
                } else {
                    int spent = advance(config, search, book, village, process.get(), left, day);
                    left -= spent;
                    changed |= spent > 0;
                }
            } else if (process.isEmpty() && verdict(village) == Eligibility.Verdict.GO) {
                book.put(village.id(), ColonyBook.Process.started(day));
                village.life().chronicle().record(day, SEARCH_BEGINS, 0);
                repository.save(village);
                changed = true;
            }
        }
        if (changed) {
            store.changed();
        }
    }

    private java.util.function.Supplier<java.util.Optional<com.devscafe.citymustgrow.core.village.Position>> spawn =
            java.util.Optional::empty;

    /** The world spawn, kept clear of colonies (R2.39). */
    public ColonyService awayFrom(java.util.function.Supplier<java.util.Optional<com.devscafe.citymustgrow.core.village.Position>> spawnPoint) {
        this.spawn = Objects.requireNonNull(spawnPoint, "spawnPoint");
        return this;
    }

    private boolean awayFromSpawn(ColonySettings config, com.devscafe.citymustgrow.core.village.Position site) {
        long least = config.pace().minSpawnDistance();
        return spawn.get().map(point -> point.horizontalDistanceSquared(site) >= least * least).orElse(true);
    }

    /** The days support was last given on (not saved: after a restart a day may be fed twice, never skipped). */
    private final java.util.TreeMap<VillageId, Long> fedOn = new java.util.TreeMap<>();

    /**
     * The origin of each new colony feeds it with priority for the agreed days (R2.35): each day
     * the best food it can spare, up to what the colony eats, never leaving the origin itself hungry.
     */
    private boolean support(ColonySettings config, ColonyBook book, long day) {
        boolean changed = false;
        var diet = economy.get().diet();
        for (var id : book.supported(day)) {
            if (fedOn.getOrDefault(id, -1L) >= day) {
                continue;
            }
            fedOn.put(id, day);
            var colony = repository.find(id);
            var origin = book.lineage(id).flatMap(Lineage::parent).flatMap(repository::find);
            if (colony.isEmpty() || origin.isEmpty()) {
                continue;
            }
            long want = diet.dailyNeed(colony.get().population());
            long spare = Math.max(0, diet.nutritionIn(origin.get().stockpile()) - diet.dailyNeed(origin.get().population()));
            long points = Math.min(want, spare);
            for (var food : diet.nutrition().keySet()) {
                int value = diet.nutrition().get(food);
                if (points <= 0 || value <= 0) {
                    continue;
                }
                long taken = origin.get().stockpile().withdrawUpTo(food, (points + value - 1) / value);
                if (taken > 0) {
                    colony.get().stockpile().deposit(food, taken);
                    points -= taken * value;
                    changed = true;
                }
            }
            repository.save(origin.get());
            repository.save(colony.get());
        }
        return changed;
    }

    /** Whether the village's cartographer is of the level its next founding asks for (R2.23). */
    private boolean hasCartographer(ColonySettings config, ColonyBook book, Village village) {
        int generation = book.lineage(village.id()).map(Lineage::generation).orElse(0);
        return cartographerLevel.applyAsInt(village) >= config.requirements(generation).cartographerLevel();
    }

    private int advance(ColonySettings config, SiteSearch search, ColonyBook book, Village village,
                        ColonyBook.Process start, int budget, long day) {
        var others = java.util.stream.Stream.concat(
                repository.all().stream().filter(other -> !other.id().equals(village.id())).map(other -> other.site().center()),
                book.rejected(village.id()).stream()).toList();
        var potential = probe.vanillaVillagesWithin(village.site().center(), config.maxDistance() + config.site().minVillageDistance());
        var known = java.util.stream.Stream.concat(others.stream(), potential.stream()).toList();
        var process = start;
        int spent = 0;
        while (spent < budget && process.next() < search.candidates()) {
            var spot = search.candidate(village.id(), village.site().center(), process.next());
            var verdict = search.judge(probe, village.site().center(), spot, known);
            int minScore = config.requirements(book.lineage(village.id()).orElseThrow().generation()).minScore();
            process = process.tried(verdict.site().filter(site -> site.score() >= minScore && awayFromSpawn(config, site.center())));
            spent++;
        }
        if (process.next() >= search.candidates()) {
            if (process.best().isPresent()) {
                book.put(village.id(), process.finished());
                village.life().chronicle().record(day, SITE_FOUND, process.best().get().score());
            } else {
                book.end(village.id(), day);
                village.life().chronicle().record(day, SEARCH_FAILED, 0);
            }
            repository.save(village);
        } else {
            book.put(village.id(), process);
        }
        return spent;
    }

    /** The proposal sets out if the village can still spare the people and the kit; true if it did. */
    private boolean depart(ColonySettings config, ColonyBook book, Village village, ColonyBook.Site site, long day) {
        int people = config.people();
        var diet = economy.get().diet();
        long points = diet.dailyNeed(people) * config.composition().foodDays();
        var materials = config.composition().materials();
        if (village.population() - people < config.originMinimum() || diet.nutritionIn(village.stockpile()) < points
                || !materials.entrySet().stream().allMatch(e -> village.stockpile().amount(e.getKey()) >= e.getValue())) {
            return false; // the village lost what it had: the proposal waits
        }
        var kit = new TreeMap<ResourceId, Long>();
        materials.forEach((good, n) -> {
            village.stockpile().tryWithdraw(good, n);
            kit.put(good, n);
        });
        var foods = diet.nutrition().keySet().stream()
                .sorted(Comparator.comparing((ResourceId food) -> -diet.nutrition().get(food)).thenComparing(Comparator.naturalOrder()))
                .toList();
        long missing = points;
        for (var food : foods) {
            if (missing <= 0) {
                break;
            }
            int value = diet.nutrition().get(food);
            long taken = village.stockpile().withdrawUpTo(food, (missing + value - 1) / value);
            if (taken > 0) {
                kit.merge(food, taken, Long::sum);
                missing -= taken * value;
            }
        }
        village.shrinkPopulation(people);
        int distance = (int) Math.round(Math.sqrt(village.site().center().horizontalDistanceSquared(site.center())));
        book.launch(new Expedition(village.id(), site, people, config.composition().llamas(), kit, day,
                day + network.get().travelDays(distance)));
        village.life().chronicle().record(day, DEPARTS, people);
        repository.save(village);
        return true;
    }

    /** The expedition reaches its site: lost on the road, or founds the colony (R2.29, R2.31). */
    private void arrive(ColonySettings config, ColonyBook book, Expedition trip, long day) {
        var random = SimRandom.seeded(worldSeed).fork(trip.origin().value().getMostSignificantBits())
                .fork(trip.origin().value().getLeastSignificantBits()).fork(trip.departureDay());
        int people = trip.people();
        var kit = new TreeMap<>(trip.kit());
        if (random.nextInt(1000) < config.lossPermille()) {
            // Disaster: a third of the time everybody is lost, otherwise half the people and the kit.
            people = random.nextInt(3) == 0 ? 0 : people / 2;
            kit.replaceAll((good, n) -> n / 2);
        }
        var origin = repository.find(trip.origin());
        if (people == 0) {
            origin.ifPresent(village -> {
                village.life().chronicle().record(day, LOST, trip.people());
                repository.save(village);
            });
            book.reject(trip.origin(), trip.site().center());
            book.conclude(trip.origin(), day);
            return;
        }
        var taken = repository.all().stream().map(Village::name).collect(Collectors.toCollection(java.util.TreeSet::new));
        var id = new VillageId(UUID.nameUUIDFromBytes((trip.origin().value() + ":" + trip.departureDay()).getBytes(
                java.nio.charset.StandardCharsets.UTF_8)));
        var name = namer.name(trip.site().landscape(), random.fork(77), taken);
        var colony = founder.found(id, VillageSite.at(trip.site().center(), trip.site().landscape()), name);
        colony.growPopulation(people);
        kit.forEach((good, n) -> colony.stockpile().deposit(good, n));
        var lineage = origin.isPresent() && book.lineage(trip.origin()).isPresent()
                ? book.adopt(id, trip.origin()) : book.enroll(id);
        book.founding(lineage.root(), day);
        colony.life().chronicle().record(day, FOUNDED, lineage.generation());
        repository.save(colony);
        long arrived = people;
        origin.ifPresent(village -> {
            village.life().chronicle().record(day, ARRIVED, arrived);
            repository.save(village);
        });
        book.settle(new Settled(id, trip.origin(), OptionalLong.empty()));
        book.conclude(trip.origin(), day);
    }

    /** A village with no line becomes a root if it stands alone; a line next to a stranger is contacted. */
    private boolean enrollOrContact(ColonySettings config, ColonyBook book, Village village, List<Village> all, long day) {
        var lineage = book.lineage(village.id());
        long radius = (long) config.isolationRadius() * config.isolationRadius();
        var center = village.site().center();
        boolean stranger = all.stream().anyMatch(other -> !other.id().equals(village.id())
                && other.site().center().horizontalDistanceSquared(center) <= radius
                && lineage.map(line -> !book.lineage(other.id()).filter(theirs -> theirs.root().equals(line.root())).isPresent())
                        .orElse(true))
                || !probe.vanillaVillagesWithin(center, config.isolationRadius()).isEmpty();
        if (lineage.isEmpty()) {
            if (stranger) {
                return false;
            }
            book.enroll(village.id());
            return true;
        }
        if (stranger && book.contact(lineage.get().root())) {
            village.life().chronicle().record(day, CONTACT, 0);
            repository.save(village);
            return true;
        }
        return false;
    }

    private static boolean sameRegion(ColonySettings config, Village one, Village other) {
        var a = one.site().center();
        var b = other.site().center();
        return Math.floorDiv(a.x(), config.regionSize()) == Math.floorDiv(b.x(), config.regionSize())
                && Math.floorDiv(a.z(), config.regionSize()) == Math.floorDiv(b.z(), config.regionSize());
    }

    /** Where a village is in colonization (R2.37), one value for the whole life of an attempt. */
    public enum Phase { IDLE, PREPARING, SEARCHING, READY, IN_TRANSIT, FOUNDED, MATERIALIZED, FAILED }

    public Phase phase(Village village) {
        var book = book();
        if (book.expedition(village.id()).isPresent()) {
            return Phase.IN_TRANSIT;
        }
        var process = book.process(village.id());
        if (process.isPresent()) {
            return process.get().done() ? Phase.READY : Phase.SEARCHING;
        }
        if (book.settled(village.id()).isPresent()) {
            return Phase.FOUNDED;
        }
        var lineage = book.lineage(village.id());
        if (lineage.isEmpty() || book.contacted(lineage.get().root()) || !settings.get().enabled()) {
            return lineage.filter(line -> line.parent().isPresent()).isPresent() ? Phase.MATERIALIZED : Phase.IDLE;
        }
        var verdict = verdict(village);
        if (verdict == Eligibility.Verdict.COOLDOWN && book.childrenOf(village.id()) == 0
                && !book.rejected(village.id()).isEmpty()) {
            return Phase.FAILED;
        }
        return lineage.get().parent().isPresent() && verdict != Eligibility.Verdict.GO ? Phase.MATERIALIZED : Phase.PREPARING;
    }

    /** Starts a search now, whatever the verdict says but the village having no process; true if it started. */
    public boolean force(Village village) {
        var book = book();
        if (!settings.get().enabled() || book.process(village.id()).isPresent() || book.expedition(village.id()).isPresent()) {
            return false;
        }
        if (book.lineage(village.id()).isEmpty()) {
            book.enroll(village.id());
        }
        long day = GameTime.day(clock.gameTime());
        book.put(village.id(), ColonyBook.Process.started(day));
        village.life().chronicle().record(day, SEARCH_BEGINS, 0);
        repository.save(village);
        store.changed();
        return true;
    }

    /** Sites remembered as unfit for the village's colonies. */
    public List<com.devscafe.citymustgrow.core.village.Position> rejectedSites(Village village) {
        return book().rejected(village.id());
    }

    /** The site a village proposes, once its search is done. */
    public java.util.Optional<ColonyBook.Site> proposal(Village village) {
        return book().process(village.id()).filter(ColonyBook.Process::done).flatMap(ColonyBook.Process::best);
    }

    /** Last day the village searched, if it did. */
    public OptionalLong lastSearch(Village village) {
        return book().lastSearch(village.id());
    }
}
