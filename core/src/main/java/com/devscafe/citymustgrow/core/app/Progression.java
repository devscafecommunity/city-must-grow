package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.rules.LevelLadder;
import com.devscafe.citymustgrow.core.rules.Need;
import java.util.List;
import java.util.Optional;

/**
 * Everything a village grows by: the needs it may feel, the buildings that answer them and the
 * levels it climbs. One piece, because each reads the others: a need's answer is a building, a
 * building opens at a level, and a level asks for buildings.
 */
public record Progression(List<Need> needs, List<BuildingType> buildings, LevelLadder levels) {

    public static final Progression NONE = new Progression(List.of(), List.of(), LevelLadder.none());

    public Progression {
        needs = List.copyOf(needs);
        buildings = List.copyOf(buildings);
    }

    /** Needs and buildings with no levels: every building of level 1 is open, nothing asks for more. */
    public Progression(List<Need> needs, List<BuildingType> buildings) {
        this(needs, buildings, LevelLadder.none());
    }

    public Optional<BuildingType> building(ResourceId id) {
        return buildings.stream().filter(type -> type.id().equals(id)).findFirst();
    }

    /**
     * The kinds of building that turn into {@code better} when improved
     * ({@link BuildingType#upgradesTo}); empty for a building raised on new land.
     */
    public List<ResourceId> improvedFrom(ResourceId better) {
        return buildings.stream()
                .filter(type -> type.upgradesTo().filter(better::equals).isPresent())
                .map(BuildingType::id)
                .toList();
    }

    /**
     * Every kind of building that grows, improvement after improvement, into {@code better}: those
     * it is improved from, the ones those are improved from, and so on; nearest first.
     */
    public List<ResourceId> grownFrom(ResourceId better) {
        var found = new java.util.ArrayList<ResourceId>();
        var next = new java.util.ArrayDeque<>(improvedFrom(better));
        while (!next.isEmpty()) {
            var kind = next.poll();
            if (!kind.equals(better) && !found.contains(kind)) {
                found.add(kind);
                next.addAll(improvedFrom(kind));
            }
        }
        return List.copyOf(found);
    }

    /** Whether {@code building} is a step of an improvement: it turns into another kind, or another turns into it. */
    public boolean improves(ResourceId building) {
        return !improvedFrom(building).isEmpty()
                || building(building).flatMap(BuildingType::upgradesTo).isPresent();
    }
}
