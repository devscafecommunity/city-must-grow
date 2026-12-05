package com.devscafe.citymustgrow.core.network;

import com.devscafe.citymustgrow.core.colony.ColonyBook;
import java.util.Collections;
import java.util.List;
import java.util.NavigableMap;
import java.util.NavigableSet;
import java.util.TreeMap;
import java.util.TreeSet;

/** Immutable copy of a {@link VillageNetwork}, for persistence and equality. */
public record NetworkSnapshot(long nextDay, NavigableMap<Link, Integer> affinity, List<Caravan> caravans,
                              NavigableMap<Link, Road> roads, NavigableMap<Link, Long> lastContact,
                              NavigableSet<Link> blindRoads, ColonyBook.State colonies,
                              WindfallLog.State windfalls) {

    public NetworkSnapshot {
        affinity = Collections.unmodifiableNavigableMap(new TreeMap<>(affinity));
        caravans = List.copyOf(caravans);
        roads = Collections.unmodifiableNavigableMap(new TreeMap<>(roads));
        lastContact = Collections.unmodifiableNavigableMap(new TreeMap<>(lastContact));
        blindRoads = Collections.unmodifiableNavigableSet(new TreeSet<>(blindRoads));
        colonies = colonies == null ? ColonyBook.State.EMPTY : colonies;
        windfalls = windfalls == null ? WindfallLog.State.EMPTY : windfalls;
    }

    public NetworkSnapshot(long nextDay, NavigableMap<Link, Integer> affinity, List<Caravan> caravans,
                           NavigableMap<Link, Road> roads, NavigableMap<Link, Long> lastContact,
                           NavigableSet<Link> blindRoads) {
        this(nextDay, affinity, caravans, roads, lastContact, blindRoads, ColonyBook.State.EMPTY);
    }

    /** No windfalls yet (saves from before them). */
    public NetworkSnapshot(long nextDay, NavigableMap<Link, Integer> affinity, List<Caravan> caravans,
                           NavigableMap<Link, Road> roads, NavigableMap<Link, Long> lastContact,
                           NavigableSet<Link> blindRoads, ColonyBook.State colonies) {
        this(nextDay, affinity, caravans, roads, lastContact, blindRoads, colonies, WindfallLog.State.EMPTY);
    }

    /** No contact days known, no blind roads (format 1 saves). */
    public NetworkSnapshot(long nextDay, NavigableMap<Link, Integer> affinity, List<Caravan> caravans,
                           NavigableMap<Link, Road> roads) {
        this(nextDay, affinity, caravans, roads, new TreeMap<>(), new TreeSet<>(), ColonyBook.State.EMPTY);
    }
}
