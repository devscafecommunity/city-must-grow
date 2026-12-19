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

    /**
     * Where the player marches to: a point, what it is called (a village's name, or empty), and the
     * mission it follows ({@link MapMarkers#questKey}; empty for none): marching to a mission heads
     * for its most pressing place as it moves, and ends with it.
     */
    public record Destination(int x, int z, String name, String follows) {

        public Destination {
            java.util.Objects.requireNonNull(name, "name");
            java.util.Objects.requireNonNull(follows, "follows");
        }

        public Destination(int x, int z, String name) {
            this(x, z, name, "");
        }
    }

    private volatile KingdomMap map = KingdomMap.EMPTY;
    private Optional<Destination> destination = Optional.empty();
    private Optional<RoutePlanner.Route> route = Optional.empty();
    private boolean replan;
    private int sinceReplan;
    /** The mission the player follows on the minimap (its key), if any. */
    private Optional<String> tracked = Optional.empty();

    public KingdomMap map() {
        return map;
    }

    public void received(KingdomMap received) {
        boolean roadsChanged = !received.roads().equals(map.roads());
        map = received;
        replan |= roadsChanged;
        destination.filter(place -> !place.follows().isEmpty()).ifPresent(this::follow);
        tracked.filter(key -> quest(key).isEmpty()).ifPresent(gone -> tracked = Optional.empty());
    }

    /** A march to a mission heads where it sends the player now; once it is gone, the march ends. */
    private void follow(Destination place) {
        var pin = quest(place.follows());
        if (pin.isEmpty()) {
            stop();
            return;
        }
        var goal = pin.get().goal();
        if (goal.x() != place.x() || goal.z() != place.z()) {
            marchTo(new Destination(goal.x(), goal.z(), place.name(), place.follows()));
        }
    }

    /** The mission of {@code key} on the map, if it is there. */
    public Optional<KingdomMap.QuestPin> quest(String key) {
        return map.quests().stream().filter(pin -> MapMarkers.questKey(pin).equals(key)).findFirst();
    }

    /** The mission followed on the minimap, while it is on the map. */
    public Optional<KingdomMap.QuestPin> tracked() {
        return tracked.flatMap(this::quest);
    }

    /** Follows the mission of {@code key} on the minimap, or none. */
    public void track(Optional<String> key) {
        tracked = key;
    }

    public void clear() {
        map = KingdomMap.EMPTY;
        destination = Optional.empty();
        route = Optional.empty();
        tracked = Optional.empty();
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
