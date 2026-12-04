package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.rules.VillageMetrics;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Use case: a village decides what to build next. Its needs are the building types whose condition
 * holds, most urgent first; each is tried in turn (one template in the village's style) until one
 * starts. A need it cannot afford or find room for does not block the others: a village short of
 * both beds and food but without wood for a house still builds the farm.
 */
public final class VillageGrowth {

    /** Starts building a template; {@link Outcome#NO_TEMPLATE} if there is no such template. */
    @FunctionalInterface
    public interface Starter {
        Outcome start(Village village, BuildingType type, ResourceId template);
    }

    public record Attempt(ResourceId building, ResourceId template, Outcome outcome) {
    }

    private static final Comparator<BuildingType> URGENCY = Comparator.comparingInt(BuildingType::priority).reversed()
            .thenComparing(BuildingType::id);

    private VillageGrowth() {
    }

    public static List<BuildingType> needs(Village village, List<BuildingType> types, Diet diet) {
        var metrics = VillageMetrics.of(village, diet);
        return types.stream()
                .filter(type -> type.when().test(metrics))
                .sorted(URGENCY)
                .toList();
    }

    public static List<Attempt> grow(Village village, List<BuildingType> types, Diet diet, Starter starter) {
        var attempts = new ArrayList<Attempt>();
        if (village.construction().isPresent()) {
            return attempts;
        }
        for (var type : needs(village, types, diet)) {
            var templates = type.templatesFor(village.site().landscape());
            if (templates.isEmpty()) {
                continue;
            }
            var template = templates.get(choice(village, templates.size()));
            var outcome = starter.start(village, type, template);
            attempts.add(new Attempt(type.id(), template, outcome));
            if (outcome == Outcome.STARTED) {
                break;
            }
        }
        return attempts;
    }

    /** Deterministic per village, and moves on with every lot so streets are not all alike. */
    private static int choice(Village village, int options) {
        long seed = village.id().value().getLeastSignificantBits() ^ village.id().value().getMostSignificantBits();
        return Math.floorMod(seed + village.plan().lots().size(), options);
    }
}
