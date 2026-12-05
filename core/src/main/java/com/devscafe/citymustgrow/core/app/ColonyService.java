package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.core.colony.ColonyBook;
import com.devscafe.citymustgrow.core.colony.ColonySettings;
import com.devscafe.citymustgrow.core.colony.Eligibility;
import com.devscafe.citymustgrow.core.colony.SiteProbe;
import com.devscafe.citymustgrow.core.colony.SiteSearch;
import com.devscafe.citymustgrow.core.economy.Economy;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.network.NetworkStore;
import com.devscafe.citymustgrow.core.port.GameClock;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.List;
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
 * <p>Nothing here moves people or founds villages: the proposal waits in the {@link ColonyBook}.
 */
public final class ColonyService {

    public static final String SEARCH_BEGINS = "colony_search_begins";
    public static final String SITE_FOUND = "colony_site_found";
    public static final String SEARCH_FAILED = "colony_search_failed";
    public static final String CONTACT = "colony_contact";

    private final VillageRepository repository;
    private final NetworkStore store;
    private final GameClock clock;
    private final Supplier<ColonySettings> settings;
    private final Supplier<Economy> economy;
    private final SiteProbe probe;
    private final ToIntFunction<Village> cartographerLevel;
    private final Predicate<Village> allowed;
    private final long worldSeed;

    /**
     * @param cartographerLevel level of a village's cartographer, 0 if it has none
     * @param allowed           villages the server's switches let colonize
     */
    public ColonyService(VillageRepository repository, NetworkStore store, GameClock clock,
                         Supplier<ColonySettings> settings, Supplier<Economy> economy, SiteProbe probe,
                         ToIntFunction<Village> cartographerLevel, Predicate<Village> allowed, long worldSeed) {
        this.repository = Objects.requireNonNull(repository, "repository");
        this.store = Objects.requireNonNull(store, "store");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.economy = Objects.requireNonNull(economy, "economy");
        this.probe = Objects.requireNonNull(probe, "probe");
        this.cartographerLevel = Objects.requireNonNull(cartographerLevel, "cartographerLevel");
        this.allowed = Objects.requireNonNull(allowed, "allowed");
        this.worldSeed = worldSeed;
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
        long foodDays = need == 0 ? Long.MAX_VALUE : food.nutritionIn(village.stockpile()) / need;
        var root = lineage.map(line -> line.root());
        return Eligibility.of(config, new Eligibility.Facts(lineage,
                root.filter(book::contacted).isPresent(),
                book.process(village.id()).isPresent(),
                root.map(book::members).orElse(0L),
                villages.stream().filter(other -> book.lineage(other.id()).isPresent() && sameRegion(config, village, other)).count(),
                book.childrenOf(village.id()), village.population(), foodDays, cartographerLevel.applyAsInt(village),
                book.lastSearch(village.id()), GameTime.day(clock.gameTime())));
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
        int left = budget;
        var search = new SiteSearch(config, worldSeed);
        for (var village : villages) {
            var process = book.process(village.id());
            if (process.isPresent() && !process.get().done()) {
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

    private int advance(ColonySettings config, SiteSearch search, ColonyBook book, Village village,
                        ColonyBook.Process start, int budget, long day) {
        var others = repository.all().stream().filter(other -> !other.id().equals(village.id()))
                .map(other -> other.site().center()).toList();
        var potential = probe.vanillaVillagesWithin(village.site().center(), config.maxDistance() + config.site().minVillageDistance());
        var known = java.util.stream.Stream.concat(others.stream(), potential.stream()).toList();
        var process = start;
        int spent = 0;
        while (spent < budget && process.next() < search.candidates()) {
            var spot = search.candidate(village.id(), village.site().center(), process.next());
            var verdict = search.judge(probe, village.site().center(), spot, known);
            int minScore = config.requirements(book.lineage(village.id()).orElseThrow().generation()).minScore();
            process = process.tried(verdict.site().filter(site -> site.score() >= minScore));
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

    /** The site a village proposes, once its search is done. */
    public java.util.Optional<ColonyBook.Site> proposal(Village village) {
        return book().process(village.id()).filter(ColonyBook.Process::done).flatMap(ColonyBook.Process::best);
    }

    /** Last day the village searched, if it did. */
    public OptionalLong lastSearch(Village village) {
        return book().lastSearch(village.id());
    }
}
