package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.building.Grades;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.rules.Condition;
import com.devscafe.citymustgrow.core.rules.Metrics;
import com.devscafe.citymustgrow.core.rules.Need;
import com.devscafe.citymustgrow.core.rules.VillageMetrics;
import com.devscafe.citymustgrow.core.rules.VillageWork;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.ToIntFunction;
import java.util.function.ToLongFunction;

/**
 * How a village chooses what to build: it looks at its needs first, and only then at buildings.
 * Each need presses with its pressure ({@link Need#pressureFor}); its answers are the buildings of
 * its ladder the village can raise now, in order: open to its level, with the cartographer they
 * ask for, a template in the village's style and their own condition holding (and, for a building
 * others are improved into, one of those standing: {@link BuildingType#upgradesTo}). A need looking to
 * the next level answers first with what that level asks for and the village has too few of, the
 * cheapest first. Answers that are no building ({@link VillageWork}) are its {@code works}: the
 * village does every open one of a need that presses ({@link #ordered}), whatever it is building.
 *
 * <p>A need's score is its pressure, less {@link #COST_WEIGHT} per unit of material its first
 * answer costs (at most {@link #MOST_COST_PENALTY}, so cost breaks near ties but never turns the
 * data pack's pressures around), plus {@link #COMMITMENT} if the village was already set on one of
 * its answers (hysteresis, R2.12: a village saving for a farm does not switch to a house because the
 * house crept past it by a hair, and back the next day). Pure: costs come from the caller.
 */
public final class GrowthNeeds {

    /** Pressure points one unit of material weighs. */
    public static final double COST_WEIGHT = 0.05;
    /** The most cost takes off a need's pressure. */
    public static final double MOST_COST_PENALTY = 10;
    /** What sticking to the building already chosen is worth. */
    public static final double COMMITMENT = 8;

    /** Why a building of a need's ladder is, or is not, an answer now. */
    public enum Standing {
        /** The village can raise it for this need. */
        OPEN,
        /** Its own condition does not hold (there is one already, the question it asks says no). */
        NOT_NEEDED,
        /** The village has not reached its level. */
        LOCKED,
        NEEDS_CARTOGRAPHER,
        /** No template for the village's landscape, and the generator does not draw it. */
        NO_TEMPLATE,
        /** The data pack has no such building. */
        UNKNOWN
    }

    /**
     * An answer of a need's ladder (a building, or a {@code work} that is none) as the village sees
     * it now; {@code forNextLevel} if its next level asks for it.
     */
    public record Considered(ResourceId id, Standing standing, boolean forNextLevel, boolean work) {

        /** A building. */
        public Considered(ResourceId building, Standing standing, boolean forNextLevel) {
            this(building, standing, forNextLevel, false);
        }
    }

    /**
     * A need with why it ranks where it does: how hard it presses, every answer of its ladder with
     * its standing, {@code answers}, the open buildings in the order the village tries them, and
     * {@code works}, the open works that are no building.
     */
    public record Ranked(Need need, double pressure, List<Considered> considered, List<BuildingType> answers,
                         List<VillageWork> works, long cost, boolean committed, double score, boolean climbing) {

        public Ranked {
            considered = List.copyOf(considered);
            answers = List.copyOf(answers);
            works = List.copyOf(works);
        }

        /** Whether the village builds for it now: it presses and has a building for an answer. */
        public boolean wanted() {
            return pressure > 0 && !answers.isEmpty();
        }

        /**
         * Whether a building its next level asks for comes first in its answers, and the village
         * already has the people for that level ({@link #ready}): it is tried before any other need,
         * and the village saves for it rather than build anything else.
         */
        public boolean climbs(ResourceId building) {
            return climbing && considered.stream().anyMatch(answer -> answer.forNextLevel() && answer.id().equals(building));
        }

        /** Whether the village does anything about it now: a building, or a work that is none. */
        public boolean acts() {
            return pressure > 0 && (!answers.isEmpty() || !works.isEmpty());
        }
    }

    private GrowthNeeds() {
    }

    /** As {@link #rank(Village, Progression, Diet, Metrics, ToIntFunction, ToLongFunction, Optional)}, nobody watching the world. */
    public static List<Ranked> rank(Village village, Progression progression, Diet diet, ToIntFunction<Village> cartographer,
                                    ToLongFunction<BuildingType> cost, Optional<ResourceId> committed) {
        return rank(village, progression, diet, VillageProgress.NOTHING_SEEN, cartographer, cost, committed);
    }

    /**
     * Every need ranked: the ones the village acts on first, best score first (then by id), then
     * the rest. {@code world} is what only the world knows about the village
     * ({@link VillageProgress#seen}): its guards, its wall, its dark spots.
     */
    public static List<Ranked> rank(Village village, Progression progression, Diet diet, Metrics world,
                                    ToIntFunction<Village> cartographer, ToLongFunction<BuildingType> cost,
                                    Optional<ResourceId> committed) {
        var metrics = VillageMetrics.of(village, diet).orElse(world);
        int planner = cartographer.applyAsInt(village);
        boolean ready = ready(village, progression, metrics);
        return progression.needs().stream()
                .map(need -> {
                    var considered = new ArrayList<Considered>();
                    var answers = new ArrayList<BuildingType>();
                    var works = new ArrayList<VillageWork>();
                    for (var step : ladder(need, village, progression, cost)) {
                        var answer = step.answer();
                        if (answer.work()) {
                            var work = VillageWork.of(answer.id());
                            var standing = work.map(found -> standing(found, answer.when(), village, metrics))
                                    .orElse(Standing.UNKNOWN);
                            considered.add(new Considered(answer.id(), standing, false, true));
                            if (standing == Standing.OPEN && !works.contains(work.get())) {
                                works.add(work.get());
                            }
                            continue;
                        }
                        var type = progression.building(answer.id());
                        var standing = type.map(found -> standing(found, answer.when(), village, metrics, planner, progression))
                                .orElse(Standing.UNKNOWN);
                        considered.add(new Considered(answer.id(), standing, step.forNextLevel()));
                        if (standing == Standing.OPEN && !answers.contains(type.get())) {
                            answers.add(type.get());
                        }
                    }
                    double pressure = need.pressureFor(metrics);
                    long units = answers.isEmpty() ? 0 : Math.max(0, cost.applyAsLong(answers.getFirst()));
                    boolean sticking = committed.filter(building -> answers.stream().anyMatch(type -> type.id().equals(building)))
                            .isPresent();
                    double score = pressure - Math.min(MOST_COST_PENALTY, units * COST_WEIGHT) + (sticking ? COMMITMENT : 0);
                    boolean climbing = ready && considered.stream().anyMatch(answer -> answer.forNextLevel()
                            && answer.standing() == Standing.OPEN);
                    return new Ranked(need, pressure, considered, answers, works, units, sticking, score, climbing);
                })
                // A village with the people for its next level raises what that level asks before
                // anything else (playtest of the dry run: with settlers always camping, shelter
                // pressed for ever and the cheaper house always won, so no village passed level 2).
                .sorted(Comparator.comparing((Ranked ranked) -> !ranked.acts())
                        .thenComparing(ranked -> !(ranked.climbing() && ranked.wanted()))
                        .thenComparingDouble(ranked -> -ranked.score())
                        .thenComparing(ranked -> ranked.need().id()))
                .toList();
    }

    /**
     * Whether the village has the people its next level asks for: every requirement of that level
     * on its population is met. False at the top, or when the next level asks nothing of its people
     * (the first, which asks only for a town hall, presses hard enough of its own).
     */
    public static boolean ready(Village village, Progression progression, Metrics metrics) {
        return progression.levels().above(village.level()).map(rule -> {
            var people = rule.requires().stream()
                    .filter(requirement -> requirement.asks().filter(asked -> asked.metric().equals(POPULATION)).isPresent())
                    .toList();
            return !people.isEmpty() && people.stream().allMatch(requirement -> requirement.condition().test(metrics));
        }).orElse(false);
    }

    /** The metric of a village's people. */
    static final String POPULATION = "population";

    /**
     * The works that are no building the village does now: every open one of every need that
     * presses. Cheap (no building is weighed), so whoever does a work can ask before each stretch.
     */
    public static Set<VillageWork> ordered(Village village, Progression progression, Diet diet, Metrics world) {
        var metrics = VillageMetrics.of(village, diet).orElse(world);
        var ordered = EnumSet.noneOf(VillageWork.class);
        for (var need : progression.needs()) {
            if (need.answers().stream().noneMatch(Need.Answer::work) || need.pressureFor(metrics) <= 0) {
                continue;
            }
            need.answers().stream()
                    .filter(Need.Answer::work)
                    .forEach(answer -> VillageWork.of(answer.id())
                            .filter(work -> standing(work, answer.when(), village, metrics) == Standing.OPEN)
                            .ifPresent(ordered::add));
        }
        return ordered;
    }

    private record Step(Need.Answer answer, boolean forNextLevel) {
    }

    /** The need's ladder for this village: what its next level asks for (cheapest first), then its own answers. */
    private static List<Step> ladder(Need need, Village village, Progression progression, ToLongFunction<BuildingType> cost) {
        var steps = new ArrayList<Step>();
        if (need.nextLevel()) {
            progression.levels().above(village.level()).ifPresent(rule -> rule.buildingsAsked().entrySet().stream()
                    .filter(asked -> planned(village, asked.getKey()) < asked.getValue())
                    .map(asked -> asked.getKey())
                    .sorted(Comparator.comparingLong((ResourceId id) -> progression.building(id)
                            .map(cost::applyAsLong).orElse(Long.MAX_VALUE)).thenComparing(Comparator.naturalOrder()))
                    .forEach(id -> steps.add(new Step(new Need.Answer(id), true))));
        }
        need.answers().forEach(answer -> steps.add(new Step(answer, false)));
        return steps;
    }

    /**
     * Lots of this kind, the one going up too: what the village has already decided to have; a
     * building of a higher grade counts for its lower ones ({@link Grades}).
     */
    private static long planned(Village village, ResourceId building) {
        if (building.equals(VillageLevel.TOWN_HALL)) {
            return VillageLevel.townHallLots(village);
        }
        return village.plan().lots().stream().filter(lot -> Grades.counts(lot.building(), building)).count();
    }

    private static Standing standing(VillageWork work, Condition when, Village village, Metrics metrics) {
        if (village.level() < work.level()) {
            return Standing.LOCKED;
        }
        return when.test(metrics) ? Standing.OPEN : Standing.NOT_NEEDED;
    }

    private static Standing standing(BuildingType type, Condition when, Village village, Metrics metrics, int planner,
                                     Progression progression) {
        if (village.level() < type.level()) {
            return Standing.LOCKED;
        }
        if (!when.test(metrics)) {
            return Standing.NOT_NEEDED;
        }
        // What other buildings turn into is never raised on new land: with none of them standing, nothing to improve.
        var from = progression.improvedFrom(type.id());
        if (!from.isEmpty() && from.stream().noneMatch(source -> village.standing(source) > 0)) {
            return Standing.NOT_NEEDED;
        }
        if (type.requiresCartographerLevel() > 0 && planner < type.requiresCartographerLevel()) {
            return Standing.NEEDS_CARTOGRAPHER;
        }
        // A building only the generator draws (a manor, a castle) needs no template.
        boolean drawn = type.generated().isPresent();
        return !drawn && type.templatesFor(village.site().landscape()).isEmpty() ? Standing.NO_TEMPLATE : Standing.OPEN;
    }
}
