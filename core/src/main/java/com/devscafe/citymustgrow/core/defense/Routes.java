package com.devscafe.citymustgrow.core.defense;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Where calm guards walk. The perimeter follows the village's outer buildings (the convex hull of
 * its beds, workplaces and lots, pushed out a few blocks so the round passes outside the walls),
 * points every few blocks; the inner ring circles the heart of the village, along the ways out of
 * it. Pure geometry on x and z: the adapter then sets each point on dry ground (or drops it).
 */
public final class Routes {

    private Routes() {
    }

    /**
     * The perimeter around {@code points}, {@code margin} blocks out from the hull, a point every
     * {@code spacing} blocks along it, at {@code center}'s height; empty if the points do not
     * enclose any area (fewer than three, or all in a line).
     */
    public static List<Position> perimeter(Position center, List<Position> points, int margin, int spacing) {
        var hull = hull(points);
        if (hull.size() < 3) {
            return List.of();
        }
        var pushed = hull.stream().map(corner -> pushOut(corner, center, margin)).toList();
        var route = new ArrayList<Position>();
        for (int i = 0; i < pushed.size(); i++) {
            var from = pushed.get(i);
            var to = pushed.get((i + 1) % pushed.size());
            double length = Math.sqrt(from.horizontalDistanceSquared(to));
            int steps = Math.max(1, (int) Math.round(length / spacing));
            for (int step = 0; step < steps; step++) {
                double t = (double) step / steps;
                route.add(new Position((int) Math.round(from.x() + t * (to.x() - from.x())), center.y(),
                        (int) Math.round(from.z() + t * (to.z() - from.z()))));
            }
        }
        return List.copyOf(route);
    }

    /** {@code count} points on a ring {@code radius} blocks around {@code center}, in turn. */
    public static List<Position> ring(Position center, int radius, int count) {
        var route = new ArrayList<Position>();
        for (int i = 0; i < count; i++) {
            double angle = 2 * Math.PI * i / count;
            route.add(new Position(center.x() + (int) Math.round(radius * Math.cos(angle)), center.y(),
                    center.z() + (int) Math.round(radius * Math.sin(angle))));
        }
        return List.copyOf(route);
    }

    /**
     * The next point of the route for someone standing at {@code here}: the one after the point
     * nearest to them, going {@code direction} (+1 or -1). Nothing to remember between steps: as
     * the walker passes a point, the next one becomes its target.
     */
    public static Position next(List<Position> route, Position here, int direction) {
        int nearest = 0;
        for (int i = 1; i < route.size(); i++) {
            if (route.get(i).horizontalDistanceSquared(here) < route.get(nearest).horizontalDistanceSquared(here)) {
                nearest = i;
            }
        }
        return route.get(Math.floorMod(nearest + direction, route.size()));
    }

    private static Position pushOut(Position corner, Position center, int margin) {
        double dx = corner.x() - center.x();
        double dz = corner.z() - center.z();
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length == 0) {
            return corner;
        }
        return new Position((int) Math.round(corner.x() + margin * dx / length), corner.y(),
                (int) Math.round(corner.z() + margin * dz / length));
    }

    /** Andrew's monotone chain, counter-clockwise in (x, z), collinear points dropped. */
    static List<Position> hull(List<Position> points) {
        var sorted = points.stream().distinct()
                .sorted(Comparator.comparingInt(Position::x).thenComparingInt(Position::z)).toList();
        if (sorted.size() < 3) {
            return List.of();
        }
        var lower = chain(sorted);
        var upper = chain(sorted.reversed());
        var hull = new ArrayList<Position>(lower.subList(0, lower.size() - 1));
        hull.addAll(upper.subList(0, upper.size() - 1));
        return hull.size() < 3 ? List.of() : List.copyOf(hull);
    }

    private static List<Position> chain(List<Position> sorted) {
        var chain = new ArrayList<Position>();
        for (var point : sorted) {
            while (chain.size() >= 2 && cross(chain.get(chain.size() - 2), chain.getLast(), point) <= 0) {
                chain.removeLast();
            }
            chain.add(point);
        }
        return chain;
    }

    private static long cross(Position o, Position a, Position b) {
        return (long) (a.x() - o.x()) * (b.z() - o.z()) - (long) (a.z() - o.z()) * (b.x() - o.x());
    }
}
