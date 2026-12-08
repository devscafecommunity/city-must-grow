package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Stockpile;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/**
 * Debug fast growth: whatever a village needs shows up in its stock (and so in its chest) the
 * moment it needs it. Each good it uses is kept at least at a floor, and what it wants for its next
 * building at least at that building's bill, so it never waits for materials.
 */
public final class FastGrowth {

    /** Every good the village uses is kept at least at this amount. */
    public static final long FLOOR = 64;
    /** A good that does not stack is kept at this amount: enough to equip a few guards. */
    public static final long SINGLE_FLOOR = 4;
    /**
     * What the village's own works are paid with, besides its buildings: logs and planks (bridges,
     * palisades, lamps), cobblestone and stone bricks (walls), torches and coal (lamps), bread (food).
     */
    public static final List<ResourceId> WORKS_KIT = List.of(ResourceId.parse("oak_log"),
            ResourceId.parse("oak_planks"), ResourceId.parse("cobblestone"), ResourceId.parse("stone_bricks"),
            ResourceId.parse("torch"), ResourceId.parse("coal"), ResourceId.parse("bread"));

    private FastGrowth() {
    }

    /**
     * How much of each good the stock keeps: {@link #FLOOR} of every good of {@code kit}, and at
     * least {@code exact} of each good named there (a building's bill), whichever is more.
     */
    public static NavigableMap<ResourceId, Long> floors(Collection<ResourceId> kit, Map<ResourceId, Long> exact) {
        return floors(kit, List.of(), exact);
    }

    /**
     * As {@link #floors(Collection, Map)}, but the goods of {@code single} (what does not stack: a
     * bow, a sword) are kept at {@link #SINGLE_FLOOR} only (playtest: sixty-four bows filled the chest).
     */
    public static NavigableMap<ResourceId, Long> floors(Collection<ResourceId> kit, Collection<ResourceId> single,
                                                        Map<ResourceId, Long> exact) {
        var floors = new TreeMap<ResourceId, Long>();
        kit.forEach(item -> floors.merge(item, single.contains(item) ? SINGLE_FLOOR : FLOOR, Math::max));
        exact.forEach((item, amount) -> floors.merge(item, Math.max(0, amount), Math::max));
        return Collections.unmodifiableNavigableMap(floors);
    }

    /** Brings each good of the stock up to its floor; returns what was added, by good. */
    public static NavigableMap<ResourceId, Long> topUp(Stockpile stock, Map<ResourceId, Long> floors) {
        var added = new TreeMap<ResourceId, Long>();
        floors.forEach((item, floor) -> {
            long missing = floor - stock.amount(item);
            if (missing > 0) {
                stock.deposit(item, missing);
                added.put(item, missing);
            }
        });
        return Collections.unmodifiableNavigableMap(added);
    }
}
