package com.devscafe.citymustgrow.core.network;

import com.devscafe.citymustgrow.core.network.RoadGround.Cell;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Plans a road between two village centers with A* on a coarse grid ({@link Settings#step()}
 * blocks), checking every column in between: no water, no step higher than
 * {@link Settings#maxClimb()} between neighbouring columns, buildings and trees only when there is
 * no way round. Unloaded land is assumed open. Pure and deterministic (ties broken by position);
 * the search gives up after {@link Settings#maxNodes()} expansions so one plan has a bounded cost.
 */
public final class RoadPlanner {

    /**
     * @param step      grid spacing in blocks
     * @param maxClimb  highest step a road takes between neighbouring columns
     * @param climbCost extra cost per block climbed, so flat detours win over hills
     * @param maxNodes  expansions before giving up
     */
    public record Settings(int step, int maxClimb, int climbCost, int maxNodes) {

        public static Settings defaults() {
            return new Settings(4, 1, 5, 20_000);
        }
    }

    private static final int STRAIGHT = 10;
    private static final int DIAGONAL = 14;
    private static final int[][] MOVES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    private record Node(int x, int z, long cost, long estimate) {
    }

    private static final Comparator<Node> ORDER = Comparator.comparingLong(Node::estimate)
            .thenComparingInt(Node::x)
            .thenComparingInt(Node::z);

    private final Settings settings;

    public RoadPlanner(Settings settings) {
        this.settings = settings;
    }

    public Optional<Road> plan(Position from, Position to, RoadGround ground) {
        var memo = new HashMap<RoadPoint, Cell>();
        RoadGround cached = (x, z) -> memo.computeIfAbsent(new RoadPoint(x, z), point -> ground.cell(x, z));
        var goal = new RoadPoint(to.x(), to.z());
        var open = new PriorityQueue<>(ORDER);
        var best = new HashMap<RoadPoint, Long>();
        var parent = new HashMap<RoadPoint, RoadPoint>();
        Set<RoadPoint> closed = new HashSet<>();
        var start = new RoadPoint(from.x(), from.z());
        open.add(new Node(start.x(), start.z(), 0, heuristic(start, goal)));
        best.put(start, 0L);
        while (!open.isEmpty() && closed.size() < settings.maxNodes()) {
            var node = open.poll();
            var here = new RoadPoint(node.x(), node.z());
            if (!closed.add(here)) {
                continue;
            }
            if (Math.max(Math.abs(here.x() - goal.x()), Math.abs(here.z() - goal.z())) <= settings.step()) {
                return Optional.of(road(here, goal, parent));
            }
            for (var move : MOVES) {
                var next = new RoadPoint(here.x() + move[0] * settings.step(), here.z() + move[1] * settings.step());
                long stepCost = moveCost(here, next, move[0] != 0 && move[1] != 0, cached);
                long cost = node.cost() + stepCost;
                if (stepCost >= 0 && !closed.contains(next) && cost < best.getOrDefault(next, Long.MAX_VALUE)) {
                    best.put(next, cost);
                    parent.put(next, here);
                    open.add(new Node(next.x(), next.z(), cost, cost + heuristic(next, goal)));
                }
            }
        }
        return Optional.empty();
    }

    /** Cost of walking the columns from {@code from} to {@code to}, or -1 if the way is impassable. */
    private long moveCost(RoadPoint from, RoadPoint to, boolean diagonal, RoadGround ground) {
        var line = Road.line(from, to);
        long cost = 0;
        for (int i = 1; i < line.size(); i++) {
            var previous = ground.cell(line.get(i - 1).x(), line.get(i - 1).z());
            var cell = ground.cell(line.get(i).x(), line.get(i).z());
            int climb = previous.ground().known() && cell.ground().known() ? Math.abs(cell.y() - previous.y()) : 0;
            if (!cell.ground().passable() || climb > settings.maxClimb()) {
                return -1;
            }
            cost += (long) (diagonal ? DIAGONAL : STRAIGHT) * cell.ground().cost() + (long) climb * settings.climbCost();
        }
        return cost;
    }

    /** Octile distance in blocks: never more than the real cost, so A* finds the cheapest road. */
    private static long heuristic(RoadPoint from, RoadPoint to) {
        long dx = Math.abs((long) from.x() - to.x());
        long dz = Math.abs((long) from.z() - to.z());
        return STRAIGHT * Math.max(dx, dz) + (DIAGONAL - STRAIGHT) * Math.min(dx, dz);
    }

    /** The grid path, its straight runs merged into single segments, ending exactly at the goal. */
    private static Road road(RoadPoint last, RoadPoint goal, Map<RoadPoint, RoadPoint> parent) {
        var path = new ArrayList<RoadPoint>();
        path.add(goal);
        for (var point = last; point != null; point = parent.get(point)) {
            if (!point.equals(goal)) {
                path.add(point);
            }
        }
        Collections.reverse(path);
        var corners = new ArrayList<RoadPoint>();
        for (int i = 0; i < path.size(); i++) {
            boolean straight = i > 0 && i < path.size() - 1 && sameDirection(path.get(i - 1), path.get(i), path.get(i + 1));
            if (!straight) {
                corners.add(path.get(i));
            }
        }
        return new Road(corners.size() < 2 ? List.of(path.get(0), goal) : corners);
    }

    private static boolean sameDirection(RoadPoint a, RoadPoint b, RoadPoint c) {
        long cross = (long) (b.x() - a.x()) * (c.z() - b.z()) - (long) (b.z() - a.z()) * (c.x() - b.x());
        long dot = (long) (b.x() - a.x()) * (c.x() - b.x()) + (long) (b.z() - a.z()) * (c.z() - b.z());
        return cross == 0 && dot > 0;
    }
}
