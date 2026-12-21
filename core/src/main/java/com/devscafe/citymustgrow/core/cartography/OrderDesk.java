package com.devscafe.citymustgrow.core.cartography;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Whether an order of the governor stands, and the orders it leaves (server-side: every order a
 * client sends is ruled here before it is kept). A refused order leaves the orders as they were and
 * says why.
 */
public final class OrderDesk {

    /** A pin's spot draws the lot this far round it. */
    public static final int PIN_REACH = 10;

    /** What the desk must know of the village to rule. */
    public interface Plan {

        /** Whether the column is the village's land. */
        boolean onLand(int x, int z);

        /** The buildings the village's growth allows now (open answers of its needs): what may be pinned. */
        List<ResourceId> pinnable();

        /** The village's needs, in the order it weighs them now (the governor's order applied). */
        List<ResourceId> needs();

        /** The building standing on the lot whose origin is {@code origin} (no plot, nothing under way). */
        Optional<Lot> standing(Position origin);

        /** What the building on {@code lot} is improved into, if it is improved at all. */
        Optional<ResourceId> improvesInto(Lot lot);

        /** Whether the building on {@code lot} may be ordered down (never the town hall). */
        boolean demolishable(Lot lot);
    }

    /** Why an order was refused; {@link #DONE} if it stands. */
    public enum Verdict {
        DONE,
        OFF_LAND,
        BAD_SIZE,
        OVERLAPS,
        TOO_MANY,
        NOT_ALLOWED,
        NO_SUCH_ZONE,
        NO_SUCH_LOT,
        NO_SUCH_NEED,
        NO_SUCH_ROAD
    }

    /** The orders after a command, and whether it stood. */
    public record Ruling(Orders orders, Verdict verdict) {

        public boolean done() {
            return verdict == Verdict.DONE;
        }
    }

    private OrderDesk() {
    }

    public static Ruling rule(Orders orders, Command command, Plan plan) {
        return switch (command) {
            case Command.MarkZone mark -> mark(orders, mark.zone(), plan);
            case Command.ClearZone clear -> orders.zoneAt(clear.x(), clear.z())
                    .map(zone -> done(orders.withZones(list -> without(list, zone))))
                    .orElseGet(() -> refused(orders, Verdict.NO_SUCH_ZONE));
            case Command.PinBuilding pin -> pin(orders, pin, plan);
            case Command.Unpin unpin -> done(orders.withPin(Optional.empty()));
            case Command.Prioritise prioritise -> prioritise(orders, prioritise, plan);
            case Command.ResetPriorities reset -> done(orders.withFirst(List.of()));
            case Command.Demolish demolish -> demolish(orders, demolish.origin(), plan);
            case Command.Upgrade upgrade -> upgrade(orders, upgrade.origin(), plan);
            case Command.DrawRoad road -> road(orders, road, plan);
            case Command.CancelRoad cancel -> cancel.index() >= 0 && cancel.index() < orders.roads().size()
                    ? done(orders.withRoads(list -> {
                        list.remove(cancel.index());
                        return list;
                    }))
                    : refused(orders, Verdict.NO_SUCH_ROAD);
        };
    }

    private static Ruling mark(Orders orders, Zone zone, Plan plan) {
        if (zone.width() < Zone.MIN_SIDE || zone.depth() < Zone.MIN_SIDE || zone.width() > Zone.MAX_SIDE
                || zone.depth() > Zone.MAX_SIDE) {
            return refused(orders, Verdict.BAD_SIZE);
        }
        if (!plan.onLand((zone.minX() + zone.maxX()) / 2, (zone.minZ() + zone.maxZ()) / 2)) {
            return refused(orders, Verdict.OFF_LAND);
        }
        if (orders.zones().stream().anyMatch(zone::overlaps)) {
            return refused(orders, Verdict.OVERLAPS);
        }
        if (orders.zones().size() >= Orders.MOST_ZONES) {
            return refused(orders, Verdict.TOO_MANY);
        }
        return done(orders.withZones(list -> {
            list.add(zone);
            return list;
        }));
    }

    private static Ruling pin(Orders orders, Command.PinBuilding pin, Plan plan) {
        if (!plan.pinnable().contains(pin.building())) {
            return refused(orders, Verdict.NOT_ALLOWED);
        }
        if (pin.spot().filter(spot -> !plan.onLand(spot.x(), spot.z())).isPresent()) {
            return refused(orders, Verdict.OFF_LAND);
        }
        return done(orders.withPin(Optional.of(new Pin(pin.building(), pin.spot(), Optional.empty()))));
    }

    private static Ruling prioritise(Orders orders, Command.Prioritise prioritise, Plan plan) {
        var order = new ArrayList<>(plan.needs().stream().limit(Orders.MOST_NEEDS).toList());
        int at = order.indexOf(prioritise.need());
        if (at < 0) {
            return refused(orders, Verdict.NO_SUCH_NEED);
        }
        int to = Math.clamp((long) at + prioritise.by(), 0, order.size() - 1);
        order.add(to, order.remove(at));
        return done(orders.withFirst(order));
    }

    private static Ruling demolish(Orders orders, Position origin, Plan plan) {
        if (orders.demolitions().contains(origin)) {
            return done(orders.demolished(origin));
        }
        var lot = plan.standing(origin);
        if (lot.isEmpty()) {
            return refused(orders, Verdict.NO_SUCH_LOT);
        }
        if (!plan.demolishable(lot.get())) {
            return refused(orders, Verdict.NOT_ALLOWED);
        }
        if (orders.demolitions().size() >= Orders.MOST_DEMOLITIONS) {
            return refused(orders, Verdict.TOO_MANY);
        }
        return done(orders.withDemolitions(list -> {
            list.add(origin);
            return list;
        }));
    }

    private static Ruling upgrade(Orders orders, Position origin, Plan plan) {
        var lot = plan.standing(origin);
        if (lot.isEmpty()) {
            return refused(orders, Verdict.NO_SUCH_LOT);
        }
        var better = plan.improvesInto(lot.get()).filter(plan.pinnable()::contains);
        return better.map(type -> done(orders.withPin(Optional.of(new Pin(type, Optional.empty(), Optional.of(origin))))))
                .orElseGet(() -> refused(orders, Verdict.NOT_ALLOWED));
    }

    private static Ruling road(Orders orders, Command.DrawRoad road, Plan plan) {
        var drawn = Road.between(road.from(), road.to());
        if (drawn.length() < Road.MIN_LENGTH || drawn.length() > Road.MAX_LENGTH) {
            return refused(orders, Verdict.BAD_SIZE);
        }
        if (!plan.onLand(road.from().x(), road.from().z()) || !plan.onLand(road.to().x(), road.to().z())) {
            return refused(orders, Verdict.OFF_LAND);
        }
        if (orders.roads().size() >= Orders.MOST_ROADS) {
            return refused(orders, Verdict.TOO_MANY);
        }
        return done(orders.withRoads(list -> {
            list.add(drawn);
            return list;
        }));
    }

    private static List<Zone> without(List<Zone> zones, Zone zone) {
        zones.remove(zone);
        return zones;
    }

    private static Ruling done(Orders orders) {
        return new Ruling(orders, Verdict.DONE);
    }

    private static Ruling refused(Orders orders, Verdict verdict) {
        return new Ruling(orders, verdict);
    }
}
