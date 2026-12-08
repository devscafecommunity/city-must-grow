package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;
import java.util.function.ToLongFunction;

/**
 * Use case: a village decides what to build next. Its needs are the building types whose condition
 * holds, ranked by urgency and cost with a little loyalty to what it chose before
 * ({@link GrowthPriorities}, R2.12); each is tried in turn (one template in the village's style) until one
 * starts. A need it cannot afford or find room for does not block the others: a village short of
 * both beds and food but without wood for a house still builds the farm; except a blocking need
 * (the town hall): the village saves for it and builds nothing less urgent meanwhile.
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
     * What weighs on the ranking besides need: what each type costs (in units of material) and the
     * type the village was already set on, if any.
     */
    public record Weighing(ToLongFunction<BuildingType> cost, Optional<ResourceId> committed) {

        /** Need alone: every type free, nothing chosen before. */
        public static final Weighing NEED_ONLY = new Weighing(type -> 0, Optional.empty());
    }

    private VillageGrowth() {
    }

    /** A village's cartographer level that lets every work through (no cartographer is asked for). */
    public static final ToIntFunction<Village> ANY_LEVEL = village -> Integer.MAX_VALUE;

    public static List<BuildingType> needs(Village village, List<BuildingType> types, Diet diet) {
        return needs(village, types, diet, ANY_LEVEL);
    }

    /**
     * The needs a village can start with the cartographer it has (R2.21): a type that requires a
     * higher level than {@code cartographer} says is left out until the village has one.
     */
    public static List<BuildingType> needs(Village village, List<BuildingType> types, Diet diet,
                                           ToIntFunction<Village> cartographer) {
        return needs(village, types, diet, cartographer, Weighing.NEED_ONLY);
    }

    /** The needs ranked by {@link GrowthPriorities}: need, cost and the village's last choice. */
    public static List<BuildingType> needs(Village village, List<BuildingType> types, Diet diet,
                                           ToIntFunction<Village> cartographer, Weighing weighing) {
        return GrowthPriorities.rank(village, types, diet, cartographer, weighing.cost(), weighing.committed()).stream()
                .filter(GrowthPriorities.Ranked::wanted)
                .map(GrowthPriorities.Ranked::type)
                .toList();
    }

    public static List<Attempt> grow(Village village, List<BuildingType> types, Diet diet, Starter starter) {
        return grow(village, types, diet, ANY_LEVEL, starter);
    }

    public static List<Attempt> grow(Village village, List<BuildingType> types, Diet diet,
                                     ToIntFunction<Village> cartographer, Starter starter) {
        return grow(village, types, diet, cartographer, Weighing.NEED_ONLY, starter);
    }

    public static List<Attempt> grow(Village village, List<BuildingType> types, Diet diet,
                                     ToIntFunction<Village> cartographer, Weighing weighing, Starter starter) {
        var attempts = new ArrayList<Attempt>();
        if (village.construction().isPresent()) {
            return attempts;
        }
        for (var type : needs(village, types, diet, cartographer, weighing)) {
            var found = templateFor(village, type);
            if (found.isEmpty()) {
                continue;
            }
            var template = found.get();
            var outcome = starter.start(village, type, template);
            attempts.add(new Attempt(type.id(), template, outcome));
            // Started; or saving up for a building that holds the rest back (the town hall).
            if (outcome == Outcome.STARTED || outcome == Outcome.CANNOT_AFFORD && type.blocking()) {
                break;
            }
        }
        return attempts;
    }

    /** The template the village would use for {@code type} now, in its style; empty if it has none. */
    public static Optional<ResourceId> templateFor(Village village, BuildingType type) {
        var templates = type.templatesFor(village.site().landscape());
        return templates.isEmpty() ? Optional.empty() : Optional.of(templates.get(choice(village, templates.size())));
    }

    /** Deterministic per village, and moves on with every lot so streets are not all alike. */
    private static int choice(Village village, int options) {
        long seed = village.id().value().getLeastSignificantBits() ^ village.id().value().getMostSignificantBits();
        return Math.floorMod(seed + village.plan().lots().size(), options);
    }
}
