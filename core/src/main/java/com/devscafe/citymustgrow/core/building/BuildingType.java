package com.devscafe.citymustgrow.core.building;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.rules.Condition;
import com.devscafe.citymustgrow.core.village.Landscape;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A kind of building a village may decide to raise (a house, a farm): when it is needed (a rule
 * condition over village metrics), how urgent it is, and which structure templates it can use in
 * each landscape, with {@code fallback} for landscapes without their own style.
 */
public record BuildingType(ResourceId id, int priority, Condition when, Map<Landscape, List<ResourceId>> byLandscape,
                           List<ResourceId> fallback) {

    public BuildingType {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(when, "when");
        byLandscape = Map.copyOf(byLandscape);
        fallback = List.copyOf(fallback);
    }

    public List<ResourceId> templatesFor(Landscape landscape) {
        var own = byLandscape.getOrDefault(landscape, List.of());
        return own.isEmpty() ? fallback : own;
    }
}
