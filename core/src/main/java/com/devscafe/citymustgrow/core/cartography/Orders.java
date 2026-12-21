package com.devscafe.citymustgrow.core.cartography;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * What a village's governor has ordered with the Cartographer's Hand: the zones its land is kept
 * for, the building pinned to come next, the order of its needs ({@code first}: the governor's, top
 * first; empty, the village weighs them itself), the buildings to take down (their lots' origins)
 * and the roads to lay. The village's growth obeys them; they are no command to build at once.
 */
public record Orders(List<Zone> zones, Optional<Pin> pin, List<ResourceId> first, List<Position> demolitions,
                     List<Road> roads) {

    /** Nobody has ordered anything: the village grows as it decides. */
    public static final Orders NONE = new Orders(List.of(), Optional.empty(), List.of(), List.of(), List.of());

    /** A village's land holds at most this many zones. */
    public static final int MOST_ZONES = 24;
    /** At most this many buildings wait to come down. */
    public static final int MOST_DEMOLITIONS = 4;
    /** At most this many roads wait to be laid. */
    public static final int MOST_ROADS = 8;
    /** The governor orders at most this many needs (the data packs ship a dozen). */
    public static final int MOST_NEEDS = 32;

    public Orders {
        zones = List.copyOf(zones);
        pin = pin == null ? Optional.empty() : pin;
        first = List.copyOf(first);
        demolitions = List.copyOf(demolitions);
        roads = List.copyOf(roads);
    }

    public boolean isEmpty() {
        return equals(NONE);
    }

    /** The zone over the column, if any. */
    public Optional<Zone> zoneAt(int x, int z) {
        return zones.stream().filter(zone -> zone.contains(x, z)).findFirst();
    }

    public Orders withZones(UnaryOperator<List<Zone>> change) {
        return new Orders(change.apply(new ArrayList<>(zones)), pin, first, demolitions, roads);
    }

    public Orders withPin(Optional<Pin> pinned) {
        return new Orders(zones, pinned, first, demolitions, roads);
    }

    public Orders withFirst(List<ResourceId> order) {
        return new Orders(zones, pin, order, demolitions, roads);
    }

    public Orders withDemolitions(UnaryOperator<List<Position>> change) {
        return new Orders(zones, pin, first, change.apply(new ArrayList<>(demolitions)), roads);
    }

    public Orders withRoads(UnaryOperator<List<Road>> change) {
        return new Orders(zones, pin, first, demolitions, change.apply(new ArrayList<>(roads)));
    }

    /** The pin is done with (the building started): the rest of the orders stand. */
    public Orders fulfilled(ResourceId building) {
        return pin.filter(pinned -> pinned.building().equals(building)).isPresent() ? withPin(Optional.empty()) : this;
    }

    /** The building on the lot at {@code origin} is coming down: its order is done with. */
    public Orders demolished(Position origin) {
        return withDemolitions(list -> {
            list.remove(origin);
            return list;
        });
    }

    /** The road at {@code index} has {@code more} columns gone over; a road gone over whole leaves the orders. */
    public Orders roadAdvanced(int index, int more) {
        return withRoads(list -> {
            var road = list.get(index).advanced(more);
            if (road.done()) {
                list.remove(index);
            } else {
                list.set(index, road);
            }
            return list;
        });
    }
}
