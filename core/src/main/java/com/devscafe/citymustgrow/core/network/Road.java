package com.devscafe.citymustgrow.core.network;

import java.util.ArrayList;
import java.util.List;

/**
 * A planned road between two village centers, as the corners of a polyline. The full list of
 * columns is derived on demand, so a 500-block road is stored as a handful of points.
 */
public record Road(List<RoadPoint> waypoints) {

    public Road {
        waypoints = List.copyOf(waypoints);
        if (waypoints.size() < 2) {
            throw new IllegalArgumentException("a road needs two ends");
        }
    }

    public RoadPoint start() {
        return waypoints.get(0);
    }

    public RoadPoint end() {
        return waypoints.get(waypoints.size() - 1);
    }

    /** Every column of the road in order, each next to the previous one (diagonals included). */
    public List<RoadPoint> columns() {
        var columns = new ArrayList<RoadPoint>();
        columns.add(start());
        for (int i = 1; i < waypoints.size(); i++) {
            var line = line(waypoints.get(i - 1), waypoints.get(i));
            columns.addAll(line.subList(1, line.size()));
        }
        return columns;
    }

    /** The columns to pave: those farther than {@code clearance} from both ends (the villages' own streets). */
    public List<RoadPoint> pavable(int clearance) {
        long squared = (long) clearance * clearance;
        return columns().stream()
                .filter(point -> point.distanceSquared(start()) > squared && point.distanceSquared(end()) > squared)
                .toList();
    }

    /** Bresenham's line, both ends included. */
    static List<RoadPoint> line(RoadPoint from, RoadPoint to) {
        var points = new ArrayList<RoadPoint>();
        int dx = Math.abs(to.x() - from.x());
        int dz = -Math.abs(to.z() - from.z());
        int sx = Integer.signum(to.x() - from.x());
        int sz = Integer.signum(to.z() - from.z());
        int error = dx + dz;
        int x = from.x();
        int z = from.z();
        points.add(from);
        while (x != to.x() || z != to.z()) {
            int doubled = 2 * error;
            if (doubled >= dz) {
                error += dz;
                x += sx;
            }
            if (doubled <= dx) {
                error += dx;
                z += sz;
            }
            points.add(new RoadPoint(x, z));
        }
        return points;
    }
}
