package com.devscafe.citymustgrow.core.building;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * A building as data: its size, its placements and the item each palette state is made of
 * ({@code items}; states without an item, such as air, cost nothing). {@code front} is where its
 * door faces before any rotation.
 */
public record Blueprint(ResourceId id, int width, int height, int depth, List<Placement> placements,
                        Map<Integer, ResourceId> items, Facing front) {

    public Blueprint {
        Objects.requireNonNull(id, "id");
        if (width <= 0 || height <= 0 || depth <= 0) {
            throw new IllegalArgumentException("blueprint size must be positive: " + width + "x" + height + "x" + depth);
        }
        placements = List.copyOf(placements);
        items = Map.copyOf(items);
        Objects.requireNonNull(front, "front");
    }

    /** How many of each item the placements that build (body and details) need. */
    public Map<ResourceId, Long> bill() {
        var bill = new TreeMap<ResourceId, Long>();
        placements.stream()
                .filter(placement -> placement.kind().builds() && items.containsKey(placement.state()))
                .forEach(placement -> bill.merge(items.get(placement.state()), 1L, Long::sum));
        return bill;
    }

    public boolean isSquare() {
        return width == depth;
    }
}
