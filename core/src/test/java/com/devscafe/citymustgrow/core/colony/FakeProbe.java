package com.devscafe.citymustgrow.core.colony;

import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

/** A probe over made-up land: flat plains with everything near, unless a test says otherwise. */
final class FakeProbe implements SiteProbe {

    BiFunction<Integer, Integer, Column> land = (x, z) -> new Column(64, Landscape.PLAINS, false, false, false);
    Nearby nearby = Nearby.EVERYTHING;
    boolean structure;
    final List<Position> vanilla = new ArrayList<>();
    int columnReads;

    @Override
    public Column column(int x, int z) {
        columnReads++;
        return land.apply(x, z);
    }

    @Override
    public Nearby nearby(int x, int z, int radius) {
        return nearby;
    }

    @Override
    public boolean structureNear(int x, int z) {
        return structure;
    }

    @Override
    public List<Position> vanillaVillagesWithin(Position center, int radius) {
        return vanilla.stream().filter(spot -> spot.horizontalDistanceSquared(center) <= (long) radius * radius).toList();
    }
}
