package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.cartography.Use;
import java.util.Map;

/**
 * What each building is for, as the governor's zones see it (decision mao-do-cartografo): told by
 * the need it answers. Houses answer shelter and prosperity; the farm, food; workshops, the market,
 * the storehouse and the inn answer trades, commerce, storage and hospitality. Anything else (the
 * hall, the church, the towers, a data pack's own needs) is for the whole village.
 */
public final class Uses {

    /** The use of what answers each need, by the need's path. */
    private static final Map<String, Use> BY_NEED = Map.of(
            "shelter", Use.RESIDENTIAL,
            "prosperity", Use.RESIDENTIAL,
            "food", Use.FARMLAND,
            "trades", Use.WORKSHOP,
            "commerce", Use.WORKSHOP,
            "storage", Use.WORKSHOP,
            "hospitality", Use.WORKSHOP);

    private Uses() {
    }

    /** What {@code building} is for: the use of the first need (by id) that has it for an answer. */
    public static Use of(Progression progression, ResourceId building) {
        return progression.needs().stream()
                .sorted(java.util.Comparator.comparing(com.devscafe.citymustgrow.core.rules.Need::id))
                .filter(need -> need.answers().stream().anyMatch(answer -> !answer.work() && answer.id().equals(building)))
                .map(need -> BY_NEED.get(need.id().path()))
                .filter(java.util.Objects::nonNull)
                .findFirst()
                .orElse(Use.CIVIC);
    }
}
