package com.devscafe.citymustgrow.core.network;

import java.util.Collections;
import java.util.List;
import java.util.NavigableMap;
import java.util.TreeMap;

/** Immutable copy of a {@link VillageNetwork}, for persistence and equality. */
public record NetworkSnapshot(long nextDay, NavigableMap<Link, Integer> affinity, List<Caravan> caravans,
                              NavigableMap<Link, Road> roads) {

    public NetworkSnapshot {
        affinity = Collections.unmodifiableNavigableMap(new TreeMap<>(affinity));
        caravans = List.copyOf(caravans);
        roads = Collections.unmodifiableNavigableMap(new TreeMap<>(roads));
    }
}
