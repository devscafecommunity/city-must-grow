package com.devscafe.citymustgrow.core.port;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Map;
import java.util.Optional;

/** Port: the warehouse chests of villages in the world. */
public interface StorehouseWorld {

    /** What is known about a chest right now. */
    sealed interface Observation permits Unloaded, Missing, InUse, Present {
    }

    /** Its chunk is not loaded: nothing can be said, nothing must change. */
    record Unloaded() implements Observation {
    }

    /** No chest stands there anymore. */
    record Missing() implements Observation {
    }

    /** A player has it open: wait, so items never move under their cursor. */
    record InUse() implements Observation {
    }

    /**
     * The chest holds these plain goods and has {@code slots} slots for the village (slots with
     * items carrying custom data, such as named or damaged tools, belong to whoever put them there).
     */
    record Present(Map<ResourceId, Long> goods, int slots) implements Observation {

        public Present {
            goods = Map.copyOf(goods);
        }
    }

    /** A free spot for a chest near the village center, if the area is loaded and has room. */
    Optional<Position> findChestSpot(Position center);

    /** Places an empty chest; false if it could not be placed (e.g. mob griefing is off). */
    boolean placeChest(Position at);

    Observation observe(Position chest);

    /** Replaces the village's goods in the chest with {@code display}, leaving other items alone. */
    void show(Position chest, Map<ResourceId, Long> display);

    /** Whether the item is a log (chests are built from logs). */
    boolean isLog(ResourceId item);

    /** Max stack size of the item, or 0 if it is not an item at all. */
    int stackSize(ResourceId item);
}
