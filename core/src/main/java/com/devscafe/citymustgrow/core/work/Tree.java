package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;
import java.util.Objects;

/** A natural tree: where it stands, its log blocks and its wood (e.g. {@code minecraft:oak_log}). */
public record Tree(Position base, List<Position> logs, ResourceId wood) {

    public Tree {
        Objects.requireNonNull(base, "base");
        logs = List.copyOf(logs);
        Objects.requireNonNull(wood, "wood");
    }
}
