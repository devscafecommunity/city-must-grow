package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.rules.Condition;
import com.devscafe.citymustgrow.core.rules.Metrics;
import com.devscafe.citymustgrow.core.rules.Need;
import com.devscafe.citymustgrow.core.rules.VillageMetrics;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;
import java.util.function.ToLongFunction;

/**
 * How a village chooses what to build: it looks at its needs first, and only then at buildings.
 * Each need presses with its pressure ({@link Need#pressureFor}); its answers are the buildings of
 * its ladder the village can raise now, in order: open to its level, with the cartographer they
 * ask for, a template in the village's style and their own condition holding. A need looking to
 * the next level answers first with what that level asks for and the village has too few of, the
 * cheapest first.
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
        /** No template for the village's landscape. */
        NO_TEMPLATE,
        /** The data pack has no such building. */
        UNKNOWN
    }

    /** A building of a need's ladder as the village sees it now; {@code forNextLevel} if its next level asks for it. */
    public record Considered(ResourceId building, Standing standing, boolean forNextLevel) {
    }

    /**
     * A need with why it ranks where it does: how hard it presses, every building of its ladder
     * with its standing, and {@code answers}, the open ones in the order the village tries them.
     */
    public record Ranked(Need need, double pressure, List<Considered> considered, List<BuildingType> answers, long cost,
                         boolean committed, double score) {

        public Ranked {
            considered = List.copyOf(considered);
            answers = List.copyOf(answers);
        }

        /** Whether the village acts on it now: it presses and has an answer. */
        public boolean wanted() {
            return pressure > 0 && !answers.isEmpty();
        }
    }

    private GrowthNeeds() {
    }

    /** Every need ranked: the wanted ones first, best score first (then by id), then the rest. */
    public static List<Ranked> rank(Village village, Progression progression, Diet diet, ToIntFunction<Village> cartographer,
                                    ToLongFunction<BuildingType> cost, Optional<ResourceId> committed) {
        var metrics = VillageMetrics.of(village, diet);
        int planner = cartographer.applyAsInt(village);
        return progression.needs().stream()
                .map(need -> {
                    var considered = new ArrayList<Considered>();
                    var answers = new ArrayList<BuildingType>();
                    for (var step : ladder(need, village, progression, cost)) {
                        var type = progression.building(step.answer().building());
                        var standing = type.map(found -> standing(found, step.answer().when(), village, metrics, planner))
                                .orElse(Standing.UNKNOWN);
                        considered.add(new Considered(step.answer().building(), standing, step.forNextLevel()));
                        if (standing == Standing.OPEN && !answers.contains(type.get())) {
                            answers.add(type.get());
                        }
                    }
                    double pressure = need.pressureFor(metrics);
                    long units = answers.isEmpty() ? 0 : Math.max(0, cost.applyAsLong(answers.getFirst()));
                    boolean sticking = committed.filter(building -> answers.stream().anyMatch(type -> type.id().equals(building)))
                            .isPresent();
                    double score = pressure - Math.min(MOST_COST_PENALTY, units * COST_WEIGHT) + (sticking ? COMMITMENT : 0);
                    return new Ranked(need, pressure, considered, answers, units, sticking, score);
                })
                .sorted(Comparator.comparing((Ranked ranked) -> !ranked.wanted())
                        .thenComparingDouble(ranked -> -ranked.score())
                        .thenComparing(ranked -> ranked.need().id()))
                .toList();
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

    /** Lots of this kind, the one going up too: what the village has already decided to have. */
    private static long planned(Village village, ResourceId building) {
        return village.plan().lots().stream().filter(lot -> lot.building().equals(building)).count();
    }

    private static Standing standing(BuildingType type, Condition when, Village village, Metrics metrics, int planner) {
        if (village.level() < type.level()) {
            return Standing.LOCKED;
        }
        if (!when.test(metrics)) {
            return Standing.NOT_NEEDED;
        }
        if (type.requiresCartographerLevel() > 0 && planner < type.requiresCartographerLevel()) {
            return Standing.NEEDS_CARTOGRAPHER;
        }
        return type.templatesFor(village.site().landscape()).isEmpty() ? Standing.NO_TEMPLATE : Standing.OPEN;
    }
}
