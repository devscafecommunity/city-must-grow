package com.devscafe.citymustgrow.core.network;

import com.devscafe.citymustgrow.core.network.RoadGround.Cell;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Plans a road between two village centers with A* on a coarse grid ({@link Settings#step()}
 * blocks), checking every column in between: water only as a bridge of at most
 * {@link Settings#maxBridge()} columns in a row (dearer than open land, so detours win when there
 * are any), never lava, no step higher than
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
     * @param maxBridge most water columns in a row a road bridges (a river, never a lake)
     */
    public record Settings(int step, int maxClimb, int climbCost, int maxNodes, int maxBridge) {

        public static Settings defaults() {
            return new Settings(4, 1, 5, 20_000, 8);
        }

        /** No bridges. */
        public Settings(int step, int maxClimb, int climbCost, int maxNodes) {
            this(step, maxClimb, climbCost, maxNodes, 0);
        }
    }

    private static final int STRAIGHT = 10;
    private static final int DIAGONAL = 14;
    private static final int[][] MOVES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    /** {@code wet}: water columns in a row the road has just crossed to get here (bridge so far). */
    private record Node(int x, int z, long cost, long estimate, int wet) {
    }

    /** One move: its cost and the bridge length at its end; {@code null} when impassable. */
    private record Step(long cost, int wet) {
    }

    private static final Comparator<Node> ORDER = Comparator.comparingLong(Node::estimate)
            .thenComparingInt(Node::x)
            .thenComparingInt(Node::z);

    private final Settings settings;

    public RoadPlanner(Settings settings) {
        this.settings = settings;
    }

    public Optional<Road> plan(Position from, Position to, RoadGround ground) {
        var memo = new LinkedHashMap<RoadPoint, Cell>();
        RoadGround cached = (x, z) -> memo.computeIfAbsent(new RoadPoint(x, z), point -> ground.cell(x, z));
        var goal = new RoadPoint(to.x(), to.z());
        var open = new PriorityQueue<>(ORDER);
        var best = new LinkedHashMap<RoadPoint, Long>();
        var parent = new LinkedHashMap<RoadPoint, RoadPoint>();
        Set<RoadPoint> closed = new LinkedHashSet<>();
        var start = new RoadPoint(from.x(), from.z());
        open.add(new Node(start.x(), start.z(), 0, heuristic(start, goal), 0));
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
                var step = move(here, next, move[0] != 0 && move[1] != 0, node.wet(), cached);
                if (step == null) {
                    continue;
                }
                long cost = node.cost() + step.cost();
                if (!closed.contains(next) && cost < best.getOrDefault(next, Long.MAX_VALUE)) {
                    best.put(next, cost);
                    parent.put(next, here);
                    open.add(new Node(next.x(), next.z(), cost, cost + heuristic(next, goal), step.wet()));
                }
            }
        }
        return Optional.empty();
    }

    /**
     * Walking the columns from {@code from} to {@code to}, already {@code wet} columns into a
     * bridge: water extends the bridge (never past {@link Settings#maxBridge()}), land ends it;
     * a bank is never too steep to land a bridge on. {@code null} if the way is impassable.
     */
    private Step move(RoadPoint from, RoadPoint to, boolean diagonal, int wet, RoadGround ground) {
        var line = Road.line(from, to);
        long cost = 0;
        int bridge = wet;
        int unit = diagonal ? DIAGONAL : STRAIGHT;
        for (int i = 1; i < line.size(); i++) {
            var previous = ground.cell(line.get(i - 1).x(), line.get(i - 1).z());
            var cell = ground.cell(line.get(i).x(), line.get(i).z());
            if (cell.ground() == RoadGround.Ground.WATER) {
                if (++bridge > settings.maxBridge()) {
                    return null;
                }
                cost += (long) unit * cell.ground().cost();
                continue;
            }
            boolean fromBridge = bridge > 0;
            bridge = 0;
            int climb = !fromBridge && previous.ground().known() && cell.ground().known()
                    ? Math.abs(cell.y() - previous.y()) : 0;
            if (!cell.ground().passable() || climb > settings.maxClimb()) {
                return null;
            }
            cost += (long) unit * cell.ground().cost() + (long) climb * settings.climbCost();
        }
        return new Step(cost, bridge);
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
