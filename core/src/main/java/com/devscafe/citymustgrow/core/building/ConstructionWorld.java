package com.devscafe.citymustgrow.core.building;

import com.devscafe.citymustgrow.core.village.Position;

/** Port: where builders place blocks. */
public interface ConstructionWorld {

    enum Result {
        /** A block was changed: this took the builder's turn. */
        PLACED,
        /** Already as wanted (e.g. clearing air): no turn spent. */
        UNCHANGED,
        /** Something built by someone else is in the way: left alone, no turn spent. */
        SKIPPED,
        /** Not loaded: try again later. */
        UNLOADED
    }

    /** Applies one placement at {@code at}, turned by {@code rotation} quarter turns. */
    Result place(Position at, Blueprint blueprint, Placement placement, int rotation);
}
