package com.devscafe.citymustgrow.core.building;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.rules.Condition;
import com.devscafe.citymustgrow.core.rules.Expression;
import com.devscafe.citymustgrow.core.rules.Metrics;
import com.devscafe.citymustgrow.core.village.Landscape;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A kind of building a village may decide to raise (a house, a farm): when it is needed (a rule
 * condition over village metrics), how urgent it is, and which structure templates it can use in
 * each landscape, with {@code fallback} for landscapes without their own style. A {@code shelter}
 * (a house, a storehouse) is somewhere villagers can hide once it is built.
 *
 * <p>Urgency is the fixed {@code priority} plus {@code urgency}, an expression over the same metrics
 * (never below zero): a farm grows more urgent as food runs out, a house as the village crowds. A
 * {@code blocking} building (the town hall) holds everything less urgent back while the village
 * cannot afford it: it saves for it instead of spending its stock on something else.
 */
public record BuildingType(ResourceId id, int priority, Condition when, Map<Landscape, List<ResourceId>> byLandscape,
                           List<ResourceId> fallback, boolean shelter, Expression urgency, boolean blocking) {

    private static final Expression NONE = new Expression.Number(0);

    public BuildingType {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(when, "when");
        Objects.requireNonNull(urgency, "urgency");
        byLandscape = Map.copyOf(byLandscape);
        fallback = List.copyOf(fallback);
    }

    /** A fixed priority, not blocking. */
    public BuildingType(ResourceId id, int priority, Condition when, Map<Landscape, List<ResourceId>> byLandscape,
                        List<ResourceId> fallback, boolean shelter) {
        this(id, priority, when, byLandscape, fallback, shelter, NONE, false);
    }

    /** Not a shelter. */
    public BuildingType(ResourceId id, int priority, Condition when, Map<Landscape, List<ResourceId>> byLandscape,
                        List<ResourceId> fallback) {
        this(id, priority, when, byLandscape, fallback, false);
    }

    /** How urgent the building is for a village with these metrics: the priority plus the urgency, if positive. */
    public double urgencyFor(Metrics metrics) {
        return priority + Math.max(0, urgency.evaluate(metrics));
    }

    public List<ResourceId> templatesFor(Landscape landscape) {
        var own = byLandscape.getOrDefault(landscape, List.of());
        return own.isEmpty() ? fallback : own;
    }
}
