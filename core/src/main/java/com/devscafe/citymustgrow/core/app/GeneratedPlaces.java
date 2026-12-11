package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.building.Look;
import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.structure.Anchor;
import com.devscafe.citymustgrow.core.structure.Indoors;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Where the places a generated building marks (its door, its stores, its lookout: the plan's
 * {@link Anchor}s) stand in the world once it is built on its lot, turned as it was built
 * (docs/decisions/integracao-dos-geradores.md, section 3). The game need not look for them in the
 * blocks, where a storehouse stacked to its walls or a tower roofed over its lookout would mislead
 * it. A building raised from a template marks none.
 */
public final class GeneratedPlaces {

    /** A marked place in the world: what it is, where, and which way it looks. */
    public record Place(Anchor.Kind kind, Position at, Facing facing) {

        public Place {
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(at, "at");
            Objects.requireNonNull(facing, "facing");
        }
    }

    private GeneratedPlaces() {
    }

    /** Every place marked by the building {@code blueprint} raised on {@code lot}, turned {@code rotation} quarter turns. */
    public static List<Place> of(Lot lot, ResourceId blueprint, int rotation) {
        var recipe = StructureRecipe.read(Look.template(blueprint));
        var drawn = recipe.flatMap(Structures::emit);
        if (recipe.isEmpty() || drawn.isEmpty()) {
            return List.of();
        }
        var shape = drawn.get().blueprint();
        return Structures.anchors(recipe.get()).stream()
                .map(anchor -> new Place(anchor.kind(),
                        Orientation.place(lot, shape, rotation,
                                new Placement(anchor.x(), anchor.y(), anchor.z(), Placement.NO_STATE, Placement.Kind.AIR)),
                        anchor.facing().rotated(rotation)))
                .toList();
    }

    /**
     * Where the inside of the building {@code blueprint} raised on {@code lot} stands in the world
     * ({@link Indoors}): what belongs inside goes there, never out on its lot. Empty for a building
     * raised from a template, which says nothing of its inside.
     */
    public static Set<Position> indoors(Lot lot, ResourceId blueprint, int rotation) {
        var recipe = StructureRecipe.read(Look.template(blueprint));
        var drawn = recipe.flatMap(Structures::emit);
        if (recipe.isEmpty() || drawn.isEmpty()) {
            return Set.of();
        }
        var shape = drawn.get().blueprint();
        return Structures.indoors(recipe.get()).stream()
                .map(cell -> Orientation.place(lot, shape, rotation,
                        new Placement(cell.x(), cell.y(), cell.z(), Placement.NO_STATE, Placement.Kind.AIR)))
                .collect(Collectors.collectingAndThen(Collectors.toCollection(LinkedHashSet::new), Collections::unmodifiableSet));
    }

    /** The places of one kind marked by the building. */
    public static List<Place> of(Lot lot, ResourceId blueprint, int rotation, Anchor.Kind kind) {
        return of(lot, blueprint, rotation).stream().filter(place -> place.kind() == kind).toList();
    }
}
