package com.devscafe.citymustgrow.core.work;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Port: rock around a village that may be quarried. Adapters must only return natural rock in an
 * exposed face that a worker can stand next to (never the floor it walks on) and that does not
 * hold up anything built.
 */
public interface Rock {

    /** Minable rock within {@code radius} blocks of {@code around}, nearest first (lazy). */
    Stream<Position> minableRockNear(Position around, int radius);

    /** Breaks the block; returns what it dropped, or nothing if it is no longer minable rock. */
    Map<ResourceId, Integer> mine(Position block);
}
