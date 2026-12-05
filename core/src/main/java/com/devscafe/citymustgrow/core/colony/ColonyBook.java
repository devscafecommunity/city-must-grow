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
                        NavigableMap<VillageId, Process> processes, NavigableMap<VillageId, Long> lastSearch) {

        public static final State EMPTY = new State(new TreeMap<>(), new TreeSet<>(), new TreeMap<>(), new TreeMap<>());

        public State {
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

    public static ColonyBook restore(State state) {
        var book = new ColonyBook();
        book.lineages.putAll(state.lineages());
        book.contacted.addAll(state.contacted());
        book.processes.putAll(state.processes());
        book.lastSearch.putAll(state.lastSearch());
        return book;
    }

    public State state() {
        return new State(lineages, contacted, processes, lastSearch);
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

    /** A village is gone: its lineage, its process and its memory of searches go with it. */
    public void forget(VillageId village) {
        lineages.remove(village);
        processes.remove(village);
        lastSearch.remove(village);
    }
}
