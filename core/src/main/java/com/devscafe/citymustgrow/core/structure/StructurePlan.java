package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.List;
import java.util.Objects;

/**
 * A structure decided and checked, still as symbols: its cells, the side its door is on and the
 * places that matter in it. {@link Emission} turns it into a blueprint.
 */
public record StructurePlan(StructureRecipe recipe, Grid grid, Facing front, List<Anchor> anchors) {

    public StructurePlan {
        Objects.requireNonNull(recipe, "recipe");
        Objects.requireNonNull(grid, "grid");
        Objects.requireNonNull(front, "front");
        anchors = List.copyOf(anchors);
    }

    public List<Anchor> anchors(Anchor.Kind kind) {
        return anchors.stream().filter(anchor -> anchor.kind() == kind).toList();
    }

    /** The same plan over other cells (a check of the checks breaks one on purpose). */
    public StructurePlan with(Grid cells) {
        return new StructurePlan(recipe, cells, front, anchors);
    }
}
