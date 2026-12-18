package com.devscafe.citymustgrow.client.map;

import com.devscafe.citymustgrow.protocol.KingdomMap;
import java.util.List;
import java.util.Optional;

/**
 * What the client knows of the kingdom's map: the last word from the server ({@link KingdomMap}),
 * where the player is marching to and the route there over the roads ({@link RoutePlanner}).
 */
public final class KingdomMapState {

    /** The route is planned again this often (ticks), and whenever the roads or the place change. */
    static final int REPLAN_TICKS = 100;

    /** Where the player marches to: a point, and what it is called (a village's name, or empty). */
    public record Destination(int x, int z, String name) {
    }

    private volatile KingdomMap map = KingdomMap.EMPTY;
    private Optional<Destination> destination = Optional.empty();
    private Optional<RoutePlanner.Route> route = Optional.empty();
    private boolean replan;
    private int sinceReplan;

    public KingdomMap map() {
        return map;
    }

    public void received(KingdomMap received) {
        boolean roadsChanged = !received.roads().equals(map.roads());
        map = received;
        replan |= roadsChanged;
    }

    public void clear() {
        map = KingdomMap.EMPTY;
        destination = Optional.empty();
        route = Optional.empty();
    }

    public Optional<Destination> destination() {
        return destination;
    }

    public void marchTo(Destination place) {
        destination = Optional.of(place);
        replan = true;
    }

    public void stop() {
        destination = Optional.empty();
        route = Optional.empty();
    }

    public Optional<RoutePlanner.Route> route() {
        return route;
    }

    /** Tick: the route from where the player is now, planned again when it should be. */
    public void tick(double x, double z) {
        if (destination.isEmpty()) {
            route = Optional.empty();
            return;
        }
        if (++sinceReplan >= REPLAN_TICKS || replan || route.isEmpty()) {
            sinceReplan = 0;
            replan = false;
            var place = destination.get();
            route = Optional.of(RoutePlanner.plan(new RoutePlanner.Point((int) Math.floor(x), (int) Math.floor(z)),
                    new RoutePlanner.Point(place.x(), place.z()), roads()));
        }
        route.map(planned -> RoutePlanner.next(planned, x, z)).filter(RoutePlanner.Step::arrived)
                .ifPresent(arrived -> stop());
    }

    /** The next step from ({@code x}, {@code z}), if marching. */
    public Optional<RoutePlanner.Step> step(double x, double z) {
        return route.map(planned -> RoutePlanner.next(planned, x, z));
    }

    private List<List<RoutePlanner.Point>> roads() {
        return map.roads().stream()
                .map(line -> line.points().stream().map(point -> new RoutePlanner.Point(point.x(), point.z())).toList())
                .toList();
    }
}
