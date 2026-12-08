package com.devscafe.citymustgrow.core.port;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Optional;

/** Port: the village chests in the world. */
public interface StorehouseWorld {

    /** What is known about a village chest right now. */
    enum Observation {
        /** Its chunk is not loaded: nothing can be said, nothing must change. */
        UNLOADED,
        /** No village chest stands there anymore. */
        MISSING,
        PRESENT
    }

    /** A free spot for a chest near the village center, if the area is loaded and has room. */
    Optional<Position> findChestSpot(Position center);

    /** Places a village chest; false if it could not be placed (e.g. mob griefing is off). */
    boolean placeChest(Position at);

    Observation observe(Position chest);

    /** Whether the item is a log (chests are built from logs). */
    boolean isLog(ResourceId item);
}
