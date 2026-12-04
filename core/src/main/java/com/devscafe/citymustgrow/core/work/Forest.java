package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Optional;
import java.util.stream.Stream;

/** Port: the trees around a village. Adapters must only ever return natural trees. */
public interface Forest {

    /** Natural trees whose base is within {@code radius} blocks of {@code around}, nearest first (lazy). */
    Stream<Tree> treesNear(Position around, int radius);

    /** Breaks the log at {@code log}; returns the item gained, or empty if it is no longer a log. */
    Optional<ResourceId> fell(Position log);

    /** Plants a sapling where the tree stood, if the ground allows it. */
    void replant(Tree tree);
}
