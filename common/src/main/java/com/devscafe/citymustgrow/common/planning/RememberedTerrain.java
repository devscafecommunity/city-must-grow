package com.devscafe.citymustgrow.common.planning;

import com.devscafe.citymustgrow.core.planning.Terrain;
import java.util.HashMap;
import java.util.Map;

/**
 * A terrain that reads each column once and remembers it: a village deciding what to build looks
 * for room for several buildings over the same ground, and reading the world is what a decision
 * costs. Good for one decision only (the world changes).
 */
public final class RememberedTerrain implements Terrain {

    private final Terrain terrain;
    private final Map<Long, Column> seen = new HashMap<>();

    public RememberedTerrain(Terrain terrain) {
        this.terrain = terrain;
    }

    @Override
    public Column column(int x, int z) {
        return seen.computeIfAbsent(((long) x << 32) | (z & 0xFFFFFFFFL), key -> terrain.column(x, z));
    }
}
