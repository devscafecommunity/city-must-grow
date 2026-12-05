package com.devscafe.citymustgrow.core.colony;

import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.village.Position;

/** Port (R2.31, R2.32): the real land of a colony site, once its chunks are loaded. */
public interface SiteGround {

    /** Whether the land around {@code center} is loaded, so it can be judged and built. */
    boolean loaded(Position center);

    /** The land, column by column (player builds, claims and vanilla structures are blocked). */
    Terrain terrain();

    /** Sets the colony's bell down at {@code center} (on the ground there); returns where it stands. */
    Position anchor(Position center);
}
