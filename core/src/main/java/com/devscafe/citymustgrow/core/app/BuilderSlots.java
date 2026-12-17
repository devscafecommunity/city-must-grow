package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.Grades;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Village;

/**
 * How many works a village does at once (decision {@code oficinas-vivas} §3): one, and one more for
 * every builder's table of its builder's workshops that stand (a workshop of the n-th grade has n),
 * each with its builder. Only new buildings go up side by side: an improvement, a repair or a
 * demolition is a work of its own ({@link #alone}), begun only when nothing else is under way, and
 * nothing is begun beside it.
 */
public final class BuilderSlots {

    public static final ResourceId BUILDERS_WORKSHOP = ResourceId.of("citymustgrow", "builders_workshop");

    private BuilderSlots() {
    }

    /** The builder's tables of the village's builder's workshops that stand. */
    public static int tables(Village village) {
        return village.plan().lots().stream()
                .filter(lot -> Grades.family(lot.building()).equals(BUILDERS_WORKSHOP) && !village.isUnderway(lot))
                .mapToInt(lot -> Grades.grade(lot.building()))
                .sum();
    }

    /** Works the village may have under way at once. */
    public static int capacity(Village village) {
        return 1 + tables(village);
    }

    /** Whether a work is one nothing else goes on beside: an improvement, a repair, a demolition, a joining. */
    public static boolean alone(Construction work) {
        return work.repair() || work.demolition() || work.replaces().isPresent() || !work.absorbs().isEmpty();
    }

    /** Whether the village may begin another new building now. */
    public static boolean free(Village village) {
        var works = village.constructions();
        return works.size() < capacity(village) && works.stream().noneMatch(BuilderSlots::alone);
    }
}
