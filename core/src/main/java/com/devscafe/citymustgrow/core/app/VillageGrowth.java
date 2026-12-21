package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.rules.Metrics;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import java.util.function.ToIntFunction;
import java.util.function.ToLongFunction;
import java.util.function.UnaryOperator;

/**
 * Use case: a village decides what to build next. It ranks its needs ({@link GrowthNeeds}: how hard
 * each presses, what its answer costs, a little loyalty to what it chose before, R2.12) and tries
 * the answers of each in turn (one template in the village's style) until one starts. An answer
 * with no room gives way to the next of the same need; one the village cannot afford it saves for,
 * and the next need has its turn: a village short of both beds and food but without wood for a
 * house still builds the farm. Except a blocking building (the town hall): the village saves for
 * it and builds nothing less pressing meanwhile.
 */
public final class VillageGrowth {

    /** Starts building a template; {@link Outcome#NO_TEMPLATE} if there is no such template. */
    @FunctionalInterface
    public interface Starter {
        Outcome start(Village village, BuildingType type, ResourceId template);
    }

    public record Attempt(ResourceId building, ResourceId template, Outcome outcome) {
    }

    /**
     * What weighs on the ranking besides need: what each type costs (in units of material), the
     * type the village was already set on, if any, and what only the {@code world} knows about the
     * village ({@link VillageProgress#seen}).
     */
    public record Weighing(ToLongFunction<BuildingType> cost, Optional<ResourceId> committed, Metrics world) {

        /** Need alone: every type free, nothing chosen before. */
        public static final Weighing NEED_ONLY = new Weighing(type -> 0, Optional.empty());

        /** Nobody watching the world. */
        public Weighing(ToLongFunction<BuildingType> cost, Optional<ResourceId> committed) {
            this(cost, committed, VillageProgress.NOTHING_SEEN);
        }
    }

    private VillageGrowth() {
    }

    /** A village's cartographer level that lets every work through (no cartographer is asked for). */
    public static final ToIntFunction<Village> ANY_LEVEL = village -> Integer.MAX_VALUE;

    public static List<BuildingType> needs(Village village, Progression progression, Diet diet) {
        return needs(village, progression, diet, ANY_LEVEL);
    }

    /**
     * What the village would build now with the cartographer it has (R2.21): a building that
     * requires a higher level than {@code cartographer} says is left out until the village has one.
     */
    public static List<BuildingType> needs(Village village, Progression progression, Diet diet,
                                           ToIntFunction<Village> cartographer) {
        return needs(village, progression, diet, cartographer, Weighing.NEED_ONLY);
    }

    /**
     * The answers to the village's needs in the order it would try them ({@link GrowthNeeds}): the
     * most pressing need first, each need's ladder in order, a building two needs ask for once.
     */
    public static List<BuildingType> needs(Village village, Progression progression, Diet diet,
                                           ToIntFunction<Village> cartographer, Weighing weighing) {
        return GrowthNeeds.rank(village, progression, diet, weighing.world(), cartographer, weighing.cost(), weighing.committed()).stream()
                .filter(GrowthNeeds.Ranked::wanted)
                .flatMap(ranked -> ranked.answers().stream())
                .distinct()
                .toList();
    }

    public static List<Attempt> grow(Village village, Progression progression, Diet diet, Starter starter) {
        return grow(village, progression, diet, ANY_LEVEL, starter);
    }

    public static List<Attempt> grow(Village village, Progression progression, Diet diet,
                                     ToIntFunction<Village> cartographer, Starter starter) {
        return grow(village, progression, diet, cartographer, Weighing.NEED_ONLY, starter);
    }

    public static List<Attempt> grow(Village village, Progression progression, Diet diet,
                                     ToIntFunction<Village> cartographer, Weighing weighing, Starter starter) {
        return grow(village, progression, diet, cartographer, weighing, starter, UnaryOperator.identity());
    }

    /**
     * As {@link #grow(Village, Progression, Diet, ToIntFunction, Weighing, Starter)}, the ranking
     * put in another order first ({@code steer}: a governor's, decision mao-do-cartografo).
     */
    public static List<Attempt> grow(Village village, Progression progression, Diet diet,
                                     ToIntFunction<Village> cartographer, Weighing weighing, Starter starter,
                                     UnaryOperator<List<GrowthNeeds.Ranked>> steer) {
        var attempts = new ArrayList<Attempt>();
        // Beside the works under way only as many as the village's builder's tables allow.
        if (!BuilderSlots.free(village)) {
            return attempts;
        }
        var tried = new TreeSet<ResourceId>();
        var ranking = steer.apply(GrowthNeeds.rank(village, progression, diet, weighing.world(), cartographer, weighing.cost(),
                weighing.committed()));
        for (var ranked : ranking) {
            if (!ranked.wanted()) {
                continue;
            }
            for (var type : ranked.answers()) {
                var found = templateFor(village, type);
                if (found.isEmpty() || !tried.add(type.id())) {
                    continue;
                }
                var outcome = starter.start(village, type, found.get());
                attempts.add(new Attempt(type.id(), found.get(), outcome));
                // Started; or saving up for a building that holds the rest back (the town hall, or
                // what the next level asks once the village has the people for it).
                if (outcome == Outcome.STARTED || outcome == Outcome.CANNOT_AFFORD && (type.blocking() || ranked.climbs(type.id()))) {
                    return attempts;
                }
                if (outcome == Outcome.CANNOT_AFFORD) {
                    break; // it saves for this answer rather than settle for a lesser one; the next need has its turn
                }
            }
        }
        return attempts;
    }

    /**
     * The blueprint the village would use for {@code type} now: the one the structure generator
     * draws for it ({@link VillageDesigns}), else one of the type's templates for its landscape;
     * empty if it has neither.
     */
    public static Optional<ResourceId> templateFor(Village village, BuildingType type) {
        var designed = VillageDesigns.fresh(village, type);
        if (designed.isPresent()) {
            return designed;
        }
        var templates = type.templatesFor(village.site().landscape());
        return templates.isEmpty() ? Optional.empty() : Optional.of(templates.get(choice(village, templates.size())));
    }

    /** Deterministic per village, and moves on with every lot so streets are not all alike. */
    private static int choice(Village village, int options) {
        long seed = village.id().value().getLeastSignificantBits() ^ village.id().value().getMostSignificantBits();
        return Math.floorMod(seed + village.plan().lots().size(), options);
    }
}
