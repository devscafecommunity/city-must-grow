package com.devscafe.citymustgrow.core.defense.troop;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Landscape;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Every culture's troop tree, as loaded from data packs (decision {@code arvores-de-tropas}): who a
 * village enlists, who it fields in its founding garrison, and what a soldier with enough experience
 * becomes. Pure: the adapter pays the kit and changes the body's persona.
 */
public final class TroopTree {

    /** The culture of a landscape no culture claims, nor its kin's. */
    public static final ResourceId DEFAULT_CULTURE = ResourceId.of("citymustgrow", "plains");
    public static final TroopTree EMPTY = new TroopTree(List.of(), List.of());

    private final Map<ResourceId, Troop> troops = new TreeMap<>();
    private final Map<ResourceId, Culture> cultures = new TreeMap<>();
    private final Map<ResourceId, ResourceId> aliases = new TreeMap<>();

    public TroopTree(Collection<Troop> troops, Collection<Culture> cultures) {
        troops.forEach(troop -> this.troops.put(troop.id(), troop));
        cultures.forEach(culture -> {
            this.cultures.put(culture.id(), culture);
            this.aliases.putAll(culture.aliases());
        });
    }

    public boolean isEmpty() {
        return troops.isEmpty() || cultures.isEmpty();
    }

    public Collection<Troop> troops() {
        return troops.values();
    }

    public Collection<Culture> cultures() {
        return cultures.values();
    }

    /** The troop of a persona id, or of an older persona aliased to one ({@code citymustgrow:guard}). */
    public Optional<Troop> troop(ResourceId persona) {
        var found = troops.get(persona);
        return found != null ? Optional.of(found) : Optional.ofNullable(aliases.get(persona)).map(troops::get);
    }

    public Optional<Culture> culture(ResourceId id) {
        return Optional.ofNullable(cultures.get(id));
    }

    /**
     * The culture of a village in {@code landscape}: the one that claims it, else the one that claims
     * its kin ({@link Landscape#kin}), else {@link #DEFAULT_CULTURE}, else any. Empty only when no
     * culture is loaded.
     */
    public Optional<Culture> cultureOf(Landscape landscape) {
        return claiming(landscape)
                .or(() -> claiming(landscape.kin()))
                .or(() -> culture(DEFAULT_CULTURE))
                .or(() -> cultures.values().stream().findFirst());
    }

    private Optional<Culture> claiming(Landscape landscape) {
        return cultures.values().stream().filter(culture -> culture.landscapes().contains(landscape)).findFirst();
    }

    /** The troops of a culture, by tier then id. */
    public List<Troop> of(ResourceId culture) {
        return troops.values().stream().filter(troop -> troop.culture().equals(culture))
                .sorted(Comparator.comparingInt(Troop::tier).thenComparing(Troop::id)).toList();
    }

    /** What {@code troop} may become next. */
    public List<Troop> branches(Troop troop) {
        return troop.upgradesTo().stream().flatMap(id -> Optional.ofNullable(troops.get(id)).stream()).toList();
    }

    /**
     * What a soldier of {@code troop} is upgraded into: the branch the player chose ({@code choice}, if
     * it is one of its branches), else the branch whose line the garrison lacks most against its
     * culture's {@link Culture#mix} ({@code garrison}: how many of the village's soldiers serve in each
     * line now), ties in the order the troop lists them. Empty at the top of its line.
     */
    public Optional<Troop> next(Troop troop, Map<TroopLine, Integer> garrison, Optional<ResourceId> choice) {
        var branches = branches(troop);
        if (branches.isEmpty()) {
            return Optional.empty();
        }
        var chosen = choice.flatMap(id -> branches.stream().filter(branch -> branch.id().equals(id)).findFirst());
        if (chosen.isPresent()) {
            return chosen;
        }
        var culture = cultures.get(troop.culture());
        // The line with the lowest share of its weight is the one the garrison lacks most.
        Comparator<Troop> lacking = Comparator.comparingDouble(branch -> (garrison.getOrDefault(branch.line(), 0) + 1.0)
                / (culture == null ? 1 : culture.weight(branch.line())));
        return branches.stream().min(lacking);
    }

    /** How many of {@code soldiers} (persona ids) serve in each line. */
    public Map<TroopLine, Integer> lines(Collection<ResourceId> soldiers) {
        var lines = new EnumMap<TroopLine, Integer>(TroopLine.class);
        soldiers.forEach(id -> troop(id).ifPresent(troop -> lines.merge(troop.line(), 1, Integer::sum)));
        return lines;
    }

    /**
     * What is wrong with the trees, for content tests and the log: every upgrade target exists, is of
     * the same culture and one tier up; no cycles; every troop below the top of its line needs
     * experience and every troop above the recruits costs something; every culture has a recruit of
     * tier 1, a founding garrison of its own troops and the required lines; aliases point at troops.
     */
    public List<String> problems() {
        var problems = new ArrayList<String>();
        troops.values().forEach(troop -> {
            if (!cultures.containsKey(troop.culture())) {
                problems.add(troop.id() + ": no culture " + troop.culture());
            }
            troop.upgradesTo().forEach(target -> {
                var next = troops.get(target);
                if (next == null) {
                    problems.add(troop.id() + ": upgrades to unknown " + target);
                } else {
                    if (next.tier() != troop.tier() + 1) {
                        problems.add(troop.id() + ": upgrades from tier " + troop.tier() + " to tier " + next.tier());
                    }
                    if (!next.culture().equals(troop.culture())) {
                        problems.add(troop.id() + ": upgrades into another culture " + target);
                    }
                }
            });
            if (!troop.top() && troop.xp() <= 0) {
                problems.add(troop.id() + ": no experience asked to upgrade");
            }
            if (troop.tier() > 1 && troop.cost().isEmpty()) {
                problems.add(troop.id() + ": costs nothing");
            }
            if (troop.tier() == 1 && troop.line() != TroopLine.RECRUIT || troop.line() == TroopLine.RECRUIT && troop.tier() != 1) {
                problems.add(troop.id() + ": recruits are tier 1, and only they");
            }
            if (cyclic(troop)) {
                problems.add(troop.id() + ": its upgrades come back to it");
            }
        });
        cultures.values().forEach(culture -> {
            var recruit = troops.get(culture.recruit());
            if (recruit == null || recruit.tier() != 1 || !recruit.culture().equals(culture.id())) {
                problems.add(culture.id() + ": its recruit " + culture.recruit() + " is no tier 1 troop of its own");
            }
            culture.founding().forEach(id -> {
                var troop = troops.get(id);
                if (troop == null || !troop.culture().equals(culture.id())) {
                    problems.add(culture.id() + ": founding troop " + id + " is no troop of its own");
                }
            });
            if (!troops.containsKey(culture.signature())) {
                problems.add(culture.id() + ": no signature troop " + culture.signature());
            }
            var lines = new TreeSet<TroopLine>();
            of(culture.id()).forEach(troop -> lines.add(troop.line()));
            REQUIRED.stream().filter(line -> !lines.contains(line))
                    .forEach(line -> problems.add(culture.id() + ": no " + line.key() + " line"));
            if (recruit != null && !reachesAll(recruit, culture)) {
                problems.add(culture.id() + ": not every troop is reached from its recruit");
            }
            culture.aliases().forEach((alias, troop) -> {
                if (!troops.containsKey(troop)) {
                    problems.add(culture.id() + ": alias " + alias + " of unknown " + troop);
                }
            });
        });
        return problems;
    }

    /** The lines every culture's tree has. */
    public static final List<TroopLine> REQUIRED = List.of(TroopLine.RECRUIT, TroopLine.MILITIA, TroopLine.INFANTRY,
            TroopLine.POLEARM, TroopLine.ARCHER, TroopLine.SKIRMISHER);

    private boolean cyclic(Troop start) {
        var seen = new TreeSet<ResourceId>();
        var queue = new ArrayDeque<>(start.upgradesTo());
        while (!queue.isEmpty()) {
            var id = queue.poll();
            if (id.equals(start.id())) {
                return true;
            }
            if (seen.add(id) && troops.containsKey(id)) {
                queue.addAll(troops.get(id).upgradesTo());
            }
        }
        return false;
    }

    private boolean reachesAll(Troop recruit, Culture culture) {
        var seen = new TreeSet<ResourceId>();
        var queue = new ArrayDeque<ResourceId>();
        queue.add(recruit.id());
        while (!queue.isEmpty()) {
            var id = queue.poll();
            if (seen.add(id) && troops.containsKey(id)) {
                queue.addAll(troops.get(id).upgradesTo());
            }
        }
        return of(culture.id()).stream().allMatch(troop -> seen.contains(troop.id()));
    }
}
