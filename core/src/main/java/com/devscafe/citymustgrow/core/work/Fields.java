package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Map;
import java.util.stream.Stream;

/** Port: the crop fields around a village. */
public interface Fields {

    /** Fully grown crops within {@code radius} blocks of {@code around}, nearest first (lazy). */
    Stream<Position> ripeCropsNear(Position around, int radius);

    /**
     * Harvests the crop at {@code crop} and replants it in place. Returns the produce kept (the
     * seed used to replant is not part of it), or nothing if there is no ripe crop there anymore.
     */
    Map<ResourceId, Integer> harvest(Position crop);

    /**
     * Hydrated farmland of the village with nothing growing on it, nearest first (lazy, R1.11):
     * dry farmland is left alone, as a crop there would wither back to dirt.
     */
    default Stream<Position> bareFarmlandNear(Position around, int radius) {
        return Stream.empty();
    }

    /** Sows {@code seed} on the bare farmland at {@code farmland}; whether it was sown. */
    default boolean sow(Position farmland, ResourceId seed) {
        return false;
    }
}
