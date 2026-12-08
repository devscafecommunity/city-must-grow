package com.devscafe.citymustgrow.core.building;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Placement;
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
 * cannot afford it: it saves for it instead of spending its stock on something else. A building
 * that {@code requiresCartographerLevel} (R2.21: walls, towers, parallel works) waits for a village
 * cartographer of that level; 0, the default, needs none. Its {@code placement} is where the
 * cartographer prefers to put it ({@link Placement}).
 *
 * <p>The buildings form a line a village walks along as it grows: each has the {@code level} a
 * village must have reached to raise it ({@link com.devscafe.citymustgrow.core.village.VillageLevel});
 * 1, the default, is open to every village.
 */
public record BuildingType(ResourceId id, int priority, Condition when, Map<Landscape, List<ResourceId>> byLandscape,
                           List<ResourceId> fallback, boolean shelter, Expression urgency, boolean blocking,
                           int requiresCartographerLevel, Placement placement, int level) {

    private static final Expression NONE = new Expression.Number(0);

    public BuildingType {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(when, "when");
        Objects.requireNonNull(urgency, "urgency");
        Objects.requireNonNull(placement, "placement");
        byLandscape = Map.copyOf(byLandscape);
        fallback = List.copyOf(fallback);
        if (requiresCartographerLevel < 0 || requiresCartographerLevel > 5) {
            throw new IllegalArgumentException("requiresCartographerLevel must be 0..5: " + requiresCartographerLevel);
        }
        if (level < 1) {
            throw new IllegalArgumentException("level must be 1 or higher: " + level);
        }
    }

    /** Open to every village, whatever its level. */
    public BuildingType(ResourceId id, int priority, Condition when, Map<Landscape, List<ResourceId>> byLandscape,
                        List<ResourceId> fallback, boolean shelter, Expression urgency, boolean blocking,
                        int requiresCartographerLevel, Placement placement) {
        this(id, priority, when, byLandscape, fallback, shelter, urgency, blocking, requiresCartographerLevel, placement, 1);
    }

    /** The same building, for villages of {@code minimum} level or higher. */
    public BuildingType fromLevel(int minimum) {
        return new BuildingType(id, priority, when, byLandscape, fallback, shelter, urgency, blocking,
                requiresCartographerLevel, placement, minimum);
    }

    /** Placed near the plaza. */
    public BuildingType(ResourceId id, int priority, Condition when, Map<Landscape, List<ResourceId>> byLandscape,
                        List<ResourceId> fallback, boolean shelter, Expression urgency, boolean blocking,
                        int requiresCartographerLevel) {
        this(id, priority, when, byLandscape, fallback, shelter, urgency, blocking, requiresCartographerLevel,
                Placement.CENTER);
    }

    /** Needs no cartographer (R2.21): what every building was before the cartographer planned the works. */
    public BuildingType(ResourceId id, int priority, Condition when, Map<Landscape, List<ResourceId>> byLandscape,
                        List<ResourceId> fallback, boolean shelter, Expression urgency, boolean blocking) {
        this(id, priority, when, byLandscape, fallback, shelter, urgency, blocking, 0);
    }

    /** A fixed priority, not blocking. */
    public BuildingType(ResourceId id, int priority, Condition when, Map<Landscape, List<ResourceId>> byLandscape,
                        List<ResourceId> fallback, boolean shelter) {
        this(id, priority, when, byLandscape, fallback, shelter, NONE, false, 0);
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

    /** Its templates for the landscape: its own, else its kin's ({@link Landscape#kin()}), else the fallback. */
    public List<ResourceId> templatesFor(Landscape landscape) {
        var own = byLandscape.getOrDefault(landscape, List.of());
        if (!own.isEmpty()) {
            return own;
        }
        var kin = byLandscape.getOrDefault(landscape.kin(), List.of());
        return kin.isEmpty() ? fallback : kin;
    }
}
