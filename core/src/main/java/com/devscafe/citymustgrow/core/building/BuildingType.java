package com.devscafe.citymustgrow.core.building;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Placement;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A kind of building a village may raise (a house, a farm): which structure templates it can use in
 * each landscape, with {@code fallback} for landscapes without their own style. A {@code shelter}
 * (a house, a storehouse) is somewhere villagers can hide once it is built.
 *
 * <p>When a village wants one is not said here: a building is the answer to a need
 * ({@link com.devscafe.citymustgrow.core.rules.Need}), and the need says how hard it presses. A
 * {@code blocking} building (the town hall) holds everything less pressing back while the village
 * cannot afford it: it saves for it instead of spending its stock on something else. A building
 * that {@code requiresCartographerLevel} (R2.21: walls, towers, parallel works) waits for a village
 * cartographer of that level; 0, the default, needs none. Its {@code placement} is where the
 * cartographer prefers to put it ({@link Placement}).
 *
 * <p>The buildings form a line a village walks along as it grows: each has the {@code level} a
 * village must have reached to raise it ({@link com.devscafe.citymustgrow.core.village.VillageLevel});
 * 1, the default, is open to every village.
 *
 * <p>A building may be improved where it stands: {@code upgradesTo} is the kind it turns into (a
 * house into an improved house). The kind it turns into is never raised on new land: a village
 * that wants one improves the oldest building that upgrades to it, on the same lot or on the lot
 * widened into the free ground beside it.
 */
public record BuildingType(ResourceId id, Map<Landscape, List<ResourceId>> byLandscape, List<ResourceId> fallback,
                           boolean shelter, boolean blocking, int requiresCartographerLevel, Placement placement,
                           int level, Optional<ResourceId> upgradesTo) {

    public BuildingType {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(placement, "placement");
        Objects.requireNonNull(upgradesTo, "upgradesTo");
        if (upgradesTo.filter(id::equals).isPresent()) {
            throw new IllegalArgumentException(id + " cannot upgrade to itself");
        }
        byLandscape = Map.copyOf(byLandscape);
        fallback = List.copyOf(fallback);
        if (requiresCartographerLevel < 0 || requiresCartographerLevel > 5) {
            throw new IllegalArgumentException("requiresCartographerLevel must be 0..5: " + requiresCartographerLevel);
        }
        if (level < 1) {
            throw new IllegalArgumentException("level must be 1 or higher: " + level);
        }
    }

    /** A building that is never improved. */
    public BuildingType(ResourceId id, Map<Landscape, List<ResourceId>> byLandscape, List<ResourceId> fallback,
                        boolean shelter, boolean blocking, int requiresCartographerLevel, Placement placement, int level) {
        this(id, byLandscape, fallback, shelter, blocking, requiresCartographerLevel, placement, level, Optional.empty());
    }

    /** No shelter, not blocking, needing no cartographer, placed near the plaza, open to every village. */
    public BuildingType(ResourceId id, Map<Landscape, List<ResourceId>> byLandscape, List<ResourceId> fallback) {
        this(id, byLandscape, fallback, false, false, 0, Placement.CENTER, 1);
    }

    /** The same building, improved into {@code better} where it stands. */
    public BuildingType upgradingTo(ResourceId better) {
        return new BuildingType(id, byLandscape, fallback, shelter, blocking, requiresCartographerLevel, placement, level,
                Optional.of(better));
    }

    /** The same building, somewhere villagers can hide. */
    public BuildingType sheltering() {
        return new BuildingType(id, byLandscape, fallback, true, blocking, requiresCartographerLevel, placement, level, upgradesTo);
    }

    /** The same building, holding everything less pressing back while the village saves for it. */
    public BuildingType holdingBack() {
        return new BuildingType(id, byLandscape, fallback, shelter, true, requiresCartographerLevel, placement, level, upgradesTo);
    }

    /** The same building, waiting for a cartographer of this level. */
    public BuildingType plannedBy(int cartographerLevel) {
        return new BuildingType(id, byLandscape, fallback, shelter, blocking, cartographerLevel, placement, level, upgradesTo);
    }

    /** The same building, put where {@code preferred} says. */
    public BuildingType placed(Placement preferred) {
        return new BuildingType(id, byLandscape, fallback, shelter, blocking, requiresCartographerLevel, preferred, level, upgradesTo);
    }

    /** The same building, for villages of {@code minimum} level or higher. */
    public BuildingType fromLevel(int minimum) {
        return new BuildingType(id, byLandscape, fallback, shelter, blocking, requiresCartographerLevel, placement, minimum, upgradesTo);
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
