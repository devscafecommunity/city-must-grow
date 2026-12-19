package com.devscafe.citymustgrow.client.map;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.TreeMap;

/**
 * The way to somewhere on the kingdom's map, as Mount &amp; Blade draws a party's march: across the
 * land to the nearest road, along the roads (they are quicker, {@link #OFF_ROAD} times so), and off
 * them again to the place. Pure: the roads are the lines the server sent, the route is a line of
 * turning points, and {@link #next} says where the next of them is from where one stands.
 */
public final class RoutePlanner {

    /** Walking across the land costs this much more than along a road. */
    public static final double OFF_ROAD = 2.0;
    /** The start and the place join the roads at this many of their nearest road points. */
    static final int JOINS = 4;
    /** A turning point this close is reached: the next one is the step. */
    public static final double REACHED = 6;

    private RoutePlanner() {
    }

    /** A point of the map, in world columns. */
    public record Point(int x, int z) {

        double distance(Point other) {
            return Math.hypot(x - other.x, z - other.z);
        }

        long key() {
            return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
        }
    }

    /**
     * A route: its turning points from the start to the place, and how much of it is road.
     *
     * @param points   turning points, the start first and the place last
     * @param length   blocks in all
     * @param onRoad   blocks of it along roads
     */
    public record Route(List<Point> points, double length, double onRoad) {

        public Route {
            points = List.copyOf(points);
        }

        public Point destination() {
            return points.getLast();
        }
    }

    /**
     * The next step of a route from {@code here}: the turning point to walk to, how far it is, how
     * far the place still is, and whether it is reached.
     */
    public record Step(Point toward, double distance, double remaining, boolean arrived) {

        /** The compass point of the step from {@code here}: 0 N, 1 NE, ... 7 NW (north is -z). */
        public int bearing(double hereX, double hereZ) {
            double angle = Math.toDegrees(Math.atan2(toward.x() - hereX, -(toward.z() - hereZ)));
            return Math.floorMod(Math.round(angle / 45), 8);
        }
    }

    /** The quickest way from {@code start} to {@code place} over {@code roads} (each a line of points). */
    public static Route plan(Point start, Point place, List<List<Point>> roads) {
        var nodes = new ArrayList<Point>();
        var index = new TreeMap<Long, Integer>();
        var edges = new ArrayList<List<double[]>>();
        int from = node(start, nodes, index, edges);
        int to = node(place, nodes, index, edges);
        var roadNodes = new ArrayList<Integer>();
        for (var road : roads) {
            for (int i = 0; i < road.size(); i++) {
                int at = node(road.get(i), nodes, index, edges);
                roadNodes.add(at);
                if (i > 0) {
                    int before = node(road.get(i - 1), nodes, index, edges);
                    link(edges, before, at, nodes.get(before).distance(nodes.get(at)), true);
                }
            }
        }
        // Across the land: straight to the place, or to the nearest road points (both ends).
        link(edges, from, to, start.distance(place) * OFF_ROAD, false);
        for (int end : new int[] {from, to}) {
            var here = nodes.get(end);
            roadNodes.stream().distinct()
                    .sorted(Comparator.comparingDouble((Integer road) -> nodes.get(road).distance(here)).thenComparing(road -> road))
                    .limit(JOINS)
                    .forEach(road -> link(edges, end, road, nodes.get(road).distance(here) * OFF_ROAD, false));
        }
        return shortest(nodes, edges, from, to);
    }

    /** Where to go next on {@code route} for someone at ({@code x}, {@code z}). */
    public static Step next(Route route, double x, double z) {
        var points = route.points();
        var here = new Point((int) Math.floor(x), (int) Math.floor(z));
        if (points.size() < 2 || here.distance(route.destination()) <= REACHED) {
            return new Step(route.destination(), here.distance(route.destination()), here.distance(route.destination()), true);
        }
        // The leg one is on: the one whose line passes nearest.
        int leg = 0;
        double best = Double.MAX_VALUE;
        for (int i = 0; i + 1 < points.size(); i++) {
            double off = toSegment(x, z, points.get(i), points.get(i + 1));
            if (off < best - 1e-9) {
                best = off;
                leg = i;
            }
        }
        int target = leg + 1;
        while (target < points.size() - 1 && here.distance(points.get(target)) <= REACHED) {
            target++;
        }
        var toward = points.get(target);
        double remaining = here.distance(toward);
        for (int i = target; i + 1 < points.size(); i++) {
            remaining += points.get(i).distance(points.get(i + 1));
        }
        return new Step(toward, here.distance(toward), remaining, false);
    }

    private static double toSegment(double x, double z, Point a, Point b) {
        double dx = b.x() - a.x();
        double dz = b.z() - a.z();
        double length = dx * dx + dz * dz;
        double t = length == 0 ? 0 : Math.clamp(((x - a.x()) * dx + (z - a.z()) * dz) / length, 0, 1);
        return Math.hypot(x - (a.x() + t * dx), z - (a.z() + t * dz));
    }

    private static int node(Point point, List<Point> nodes, TreeMap<Long, Integer> index, List<List<double[]>> edges) {
        return index.computeIfAbsent(point.key(), key -> {
            nodes.add(point);
            edges.add(new ArrayList<>());
            return nodes.size() - 1;
        });
    }

    /** Edges as {to, cost, road (1) or land (0)}. */
    private static void link(List<List<double[]>> edges, int a, int b, double cost, boolean road) {
        if (a == b) {
            return;
        }
        edges.get(a).add(new double[] {b, cost, road ? 1 : 0});
        edges.get(b).add(new double[] {a, cost, road ? 1 : 0});
    }

    private static Route shortest(List<Point> nodes, List<List<double[]>> edges, int from, int to) {
        double[] cost = new double[nodes.size()];
        int[] previous = new int[nodes.size()];
        boolean[] viaRoad = new boolean[nodes.size()];
        java.util.Arrays.fill(cost, Double.MAX_VALUE);
        java.util.Arrays.fill(previous, -1);
        cost[from] = 0;
        var queue = new PriorityQueue<double[]>(Comparator.comparingDouble((double[] entry) -> entry[1]).thenComparingDouble(entry -> entry[0]));
        queue.add(new double[] {from, 0});
        while (!queue.isEmpty()) {
            var entry = queue.poll();
            int at = (int) entry[0];
            if (entry[1] > cost[at]) {
                continue;
            }
            if (at == to) {
                break;
            }
            for (var edge : edges.get(at)) {
                int next = (int) edge[0];
                double through = cost[at] + edge[1];
                if (through < cost[next] - 1e-9) {
                    cost[next] = through;
                    previous[next] = at;
                    viaRoad[next] = edge[2] == 1;
                    queue.add(new double[] {next, through});
                }
            }
        }
        var points = new ArrayList<Point>();
        double length = 0;
        double onRoad = 0;
        for (int at = to; at != -1; at = previous[at]) {
            points.add(nodes.get(at));
            if (previous[at] != -1) {
                double leg = nodes.get(at).distance(nodes.get(previous[at]));
                length += leg;
                if (viaRoad[at]) {
                    onRoad += leg;
                }
            }
        }
        Collections.reverse(points);
        return new Route(points, length, onRoad);
    }
}
