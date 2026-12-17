package com.devscafe.citymustgrow.core.colony;

import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Collections;
import java.util.List;
import java.util.NavigableMap;
import java.util.NavigableSet;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The colonization state of a dimension (R2.17, R2.19, R2.25): the lineage of each village, the
 * lines that made contact with another, and each village's search (or the site it proposed).
 * Kept with the village network, mutated on the server thread only.
 */
public final class ColonyBook {

    /** A site a search found, with the landscape there and its score (0..100). */
    public record Site(Position center, Landscape landscape, int score) {
    }

    /**
     * A village's colonization process. While {@code done} is false it is searching, {@code next}
     * candidates already tried and {@code best} the best so far. Done, with a best site, it is a
     * proposal waiting for its settlers; without one the search failed and is dropped.
     */
    public record Process(long startedDay, int next, Optional<Site> best, boolean done) {

        public Process {
            best = best == null ? Optional.empty() : best;
        }

        public static Process started(long day) {
            return new Process(day, 0, Optional.empty(), false);
        }

        public Process tried(Optional<Site> candidate) {
            var kept = best;
            if (candidate.isPresent() && (best.isEmpty() || candidate.get().score() > best.get().score())) {
                kept = candidate;
            }
            return new Process(startedDay, next + 1, kept, false);
        }

        public Process finished() {
            return new Process(startedDay, next, best, true);
        }
    }

    /** The saved form. */
    public record State(NavigableMap<VillageId, Lineage> lineages, NavigableSet<VillageId> contacted,
                        NavigableMap<VillageId, Process> processes, NavigableMap<VillageId, Long> lastSearch,
                        NavigableMap<VillageId, Expedition> expeditions, NavigableMap<VillageId, Settled> settled,
                        NavigableMap<VillageId, List<Position>> rejected, NavigableMap<VillageId, Long> founded,
                        NavigableMap<VillageId, Long> support, NavigableMap<VillageId, VillageId> capitals) {

        /** No kingdoms (saves from before the first capital). */
        public State(NavigableMap<VillageId, Lineage> lineages, NavigableSet<VillageId> contacted,
                     NavigableMap<VillageId, Process> processes, NavigableMap<VillageId, Long> lastSearch,
                     NavigableMap<VillageId, Expedition> expeditions, NavigableMap<VillageId, Settled> settled,
                     NavigableMap<VillageId, List<Position>> rejected, NavigableMap<VillageId, Long> founded,
                     NavigableMap<VillageId, Long> support) {
            this(lineages, contacted, processes, lastSearch, expeditions, settled, rejected, founded, support, new TreeMap<>());
        }

        /** No support agreements (saves from before the first support). */
        public State(NavigableMap<VillageId, Lineage> lineages, NavigableSet<VillageId> contacted,
                     NavigableMap<VillageId, Process> processes, NavigableMap<VillageId, Long> lastSearch,
                     NavigableMap<VillageId, Expedition> expeditions, NavigableMap<VillageId, Settled> settled,
                     NavigableMap<VillageId, List<Position>> rejected, NavigableMap<VillageId, Long> founded) {
            this(lineages, contacted, processes, lastSearch, expeditions, settled, rejected, founded, new TreeMap<>());
        }

        /** No founding days recorded (saves from before the pace limits). */
        public State(NavigableMap<VillageId, Lineage> lineages, NavigableSet<VillageId> contacted,
                     NavigableMap<VillageId, Process> processes, NavigableMap<VillageId, Long> lastSearch,
                     NavigableMap<VillageId, Expedition> expeditions, NavigableMap<VillageId, Settled> settled,
                     NavigableMap<VillageId, List<Position>> rejected) {
            this(lineages, contacted, processes, lastSearch, expeditions, settled, rejected, new TreeMap<>(), new TreeMap<>());
        }

        public static final State EMPTY = new State(new TreeMap<>(), new TreeSet<>(), new TreeMap<>(), new TreeMap<>());

        /** No expeditions, colonies waiting or rejected sites (saves from before the foundation). */
        public State(NavigableMap<VillageId, Lineage> lineages, NavigableSet<VillageId> contacted,
                     NavigableMap<VillageId, Process> processes, NavigableMap<VillageId, Long> lastSearch) {
            this(lineages, contacted, processes, lastSearch, new TreeMap<>(), new TreeMap<>(), new TreeMap<>());
        }

        public State {
            capitals = Collections.unmodifiableNavigableMap(new TreeMap<>(capitals));
            founded = Collections.unmodifiableNavigableMap(new TreeMap<>(founded));
            support = Collections.unmodifiableNavigableMap(new TreeMap<>(support));
            expeditions = Collections.unmodifiableNavigableMap(new TreeMap<>(expeditions));
            settled = Collections.unmodifiableNavigableMap(new TreeMap<>(settled));
            var copy = new TreeMap<VillageId, List<Position>>();
            rejected.forEach((origin, sites) -> copy.put(origin, List.copyOf(sites)));
            rejected = Collections.unmodifiableNavigableMap(copy);
            lineages = Collections.unmodifiableNavigableMap(new TreeMap<>(lineages));
            contacted = Collections.unmodifiableNavigableSet(new TreeSet<>(contacted));
            processes = Collections.unmodifiableNavigableMap(new TreeMap<>(processes));
            lastSearch = Collections.unmodifiableNavigableMap(new TreeMap<>(lastSearch));
        }
    }

    private final TreeMap<VillageId, Lineage> lineages = new TreeMap<>();
    private final TreeSet<VillageId> contacted = new TreeSet<>();
    private final TreeMap<VillageId, Process> processes = new TreeMap<>();
    private final TreeMap<VillageId, Long> lastSearch = new TreeMap<>();
    private final TreeMap<VillageId, Expedition> expeditions = new TreeMap<>();
    private final TreeMap<VillageId, Settled> settled = new TreeMap<>();
    private final TreeMap<VillageId, List<Position>> rejected = new TreeMap<>();
    /** Day of the last founding of each line, by its root (R2.39). */
    private final TreeMap<VillageId, Long> founded = new TreeMap<>();
    /** Last day (inclusive) each new colony is fed by its origin (R2.35). */
    private final TreeMap<VillageId, Long> support = new TreeMap<>();
    /** The capital of each line that has one, by the line's root (a village of no line is its own root). */
    private final TreeMap<VillageId, VillageId> capitals = new TreeMap<>();
    /** Sites remembered per origin as unfit (R2.27, in part): the newest ones. */
    public static final int REJECTED_KEPT = 16;

    public static ColonyBook restore(State state) {
        var book = new ColonyBook();
        book.lineages.putAll(state.lineages());
        book.contacted.addAll(state.contacted());
        book.processes.putAll(state.processes());
        book.lastSearch.putAll(state.lastSearch());
        book.expeditions.putAll(state.expeditions());
        book.settled.putAll(state.settled());
        book.rejected.putAll(state.rejected());
        book.founded.putAll(state.founded());
        book.support.putAll(state.support());
        book.capitals.putAll(state.capitals());
        return book;
    }

    public State state() {
        return new State(lineages, contacted, processes, lastSearch, expeditions, settled, rejected, founded, support, capitals);
    }

    /** A colony of the line rooted at {@code root} was founded on {@code day}. */
    public void founding(VillageId root, long day) {
        founded.put(root, day);
    }

    public OptionalLong lastFounding(VillageId root) {
        var day = founded.get(root);
        return day == null ? OptionalLong.empty() : OptionalLong.of(day);
    }

    /** The origin feeds {@code colony} with priority up to and including {@code lastDay}. */
    public void supportUntil(VillageId colony, long lastDay) {
        support.put(colony, lastDay);
    }

    /** Colonies still supported on {@code day}, in village order; the others are dropped. */
    public List<VillageId> supported(long day) {
        support.values().removeIf(last -> last < day);
        return List.copyOf(support.keySet());
    }

    public OptionalLong supportEnds(VillageId colony) {
        var last = support.get(colony);
        return last == null ? OptionalLong.empty() : OptionalLong.of(last);
    }

    /** Colonies standing in the world (villages with a parent). */
    public long colonies() {
        return lineages.values().stream().filter(lineage -> lineage.parent().isPresent()).count();
    }

    public Optional<Lineage> lineage(VillageId village) {
        return Optional.ofNullable(lineages.get(village));
    }

    /** Makes {@code village} the root of a new line. */
    public Lineage enroll(VillageId village) {
        return lineages.computeIfAbsent(village, Lineage::rootedAt);
    }

    /** A colony founded by {@code parent} is born: it joins its line one generation on. */
    public Lineage adopt(VillageId colony, VillageId parent) {
        var lineage = lineages.get(parent);
        if (lineage == null) {
            throw new IllegalArgumentException("a village with no lineage cannot found a colony: " + parent);
        }
        var child = lineage.colonyOf(parent);
        lineages.put(colony, child);
        return child;
    }

    /** Villages of the line rooted at {@code root} (the root included). */
    public long members(VillageId root) {
        return lineages.values().stream().filter(lineage -> lineage.root().equals(root)).count();
    }

    /** Colonies {@code parent} founded that still stand. */
    public long childrenOf(VillageId parent) {
        return lineages.values().stream().filter(lineage -> lineage.parent().filter(parent::equals).isPresent()).count();
    }

    /** The root of the village's line; a village of no line stands alone, its own root. */
    public VillageId lineOf(VillageId village) {
        var lineage = lineages.get(village);
        return lineage == null ? village : lineage.root();
    }

    /** The villages of the line rooted at {@code root}, in village order; a village of no line is alone in its own. */
    public List<VillageId> line(VillageId root) {
        var members = new java.util.TreeSet<VillageId>();
        lineages.forEach((village, lineage) -> {
            if (lineage.root().equals(root)) {
                members.add(village);
            }
        });
        if (!lineages.containsKey(root)) {
            members.add(root);
        }
        return List.copyOf(members);
    }

    /**
     * The capital of the kingdom the village belongs to: the village of its line that was crowned
     * ({@link #crown}). A kingdom is a capital and the villages of its line.
     */
    public Optional<VillageId> capitalOf(VillageId village) {
        return Optional.ofNullable(capitals.get(lineOf(village)));
    }

    /**
     * Makes {@code village} the capital of its line, if the line has none yet: the first of a line
     * to become a capital keeps the crown while it stands. True if it was crowned now.
     */
    public boolean crown(VillageId village) {
        return capitals.putIfAbsent(lineOf(village), village) == null;
    }

    /** The kingdoms whose capital is not among {@code alive} lose it: another village of the line may be crowned. */
    public void uncrownAllBut(java.util.Collection<VillageId> alive) {
        capitals.values().removeIf(capital -> !alive.contains(capital));
    }

    /** The colonies {@code parent} founded that still stand, in village order. */
    public List<VillageId> coloniesOf(VillageId parent) {
        return lineages.entrySet().stream()
                .filter(entry -> entry.getValue().parent().filter(parent::equals).isPresent())
                .map(java.util.Map.Entry::getKey)
                .toList();
    }

    public boolean contacted(VillageId root) {
        return contacted.contains(root);
    }

    /** The line met another: it stops expanding for good (R2.19). True if this was news. */
    public boolean contact(VillageId root) {
        return contacted.add(root);
    }

    public Optional<Process> process(VillageId origin) {
        return Optional.ofNullable(processes.get(origin));
    }

    public void put(VillageId origin, Process process) {
        processes.put(origin, process);
    }

    /** Ends the process of {@code origin} (its settlers left, or the search failed) on {@code day}. */
    public void end(VillageId origin, long day) {
        processes.remove(origin);
        lastSearch.put(origin, day);
    }

    public OptionalLong lastSearch(VillageId origin) {
        var day = lastSearch.get(origin);
        return day == null ? OptionalLong.empty() : OptionalLong.of(day);
    }

    /** Processes of the villages, in village order. */
    public List<VillageId> searching() {
        return processes.entrySet().stream().filter(entry -> !entry.getValue().done()).map(java.util.Map.Entry::getKey).toList();
    }

    public Optional<Expedition> expedition(VillageId origin) {
        return Optional.ofNullable(expeditions.get(origin));
    }

    /** The proposal of {@code expedition.origin()} sets out: its process becomes the expedition. */
    public void launch(Expedition expedition) {
        processes.remove(expedition.origin());
        expeditions.put(expedition.origin(), expedition);
    }

    /** Expeditions on the road, in origin order. */
    public List<Expedition> expeditions() {
        return List.copyOf(expeditions.values());
    }

    /** The expedition of {@code origin} is over (it arrived, or was lost) on {@code day}. */
    public void conclude(VillageId origin, long day) {
        expeditions.remove(origin);
        lastSearch.put(origin, day);
    }

    public void settle(Settled colony) {
        settled.put(colony.village(), colony);
    }

    public Optional<Settled> settled(VillageId village) {
        return Optional.ofNullable(settled.get(village));
    }

    /** Colonies founded as data and not built yet, in village order. */
    public List<Settled> waiting() {
        return List.copyOf(settled.values());
    }

    public void built(VillageId village) {
        settled.remove(village);
    }

    /** {@code site} was unfit for a colony of {@code origin}: remembered, so nobody tries it again. */
    public void reject(VillageId origin, Position site) {
        var sites = new java.util.ArrayList<>(rejected.getOrDefault(origin, List.of()));
        sites.add(site);
        rejected.put(origin, List.copyOf(sites.subList(Math.max(0, sites.size() - REJECTED_KEPT), sites.size())));
    }

    public List<Position> rejected(VillageId origin) {
        return rejected.getOrDefault(origin, List.of());
    }

    /** A village is gone: its lineage, its process and its memory of searches go with it. */
    public void forget(VillageId village) {
        lineages.remove(village);
        processes.remove(village);
        lastSearch.remove(village);
        settled.remove(village);
        rejected.remove(village);
        support.remove(village);
        capitals.values().removeIf(village::equals);
    }
}
