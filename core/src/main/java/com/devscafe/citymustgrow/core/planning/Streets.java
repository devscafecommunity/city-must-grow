package com.devscafe.citymustgrow.core.planning;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Stockpile;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The village's main street: the way from its square to each of its gates. It follows the ways
 * the village already has where it can (walking off them costs {@link #OFF_WAY_COST} steps a
 * column), goes round every lot, climbs at most a block a step and never crosses water but by a
 * bridge already there; it is {@link #WIDTH} wide where the ground beside it allows. What it is
 * made of follows the village's level ({@link #pavingFor}): beaten earth like any footpath, then
 * gravel, then cobbles. Pure: the world is read through {@link Footpaths.Ground}.
 */
public final class Streets {

    /** What the main street is paved with. */
    public enum Paving {
        /** A town's: gravel over the beaten earth. */
        GRAVEL,
        /** A city's: cobbles. */
        COBBLED
    }

    public static final int WIDTH = 3;
    /** A column off every way counts as this many steps: the street keeps to the ways there are. */
    static final int OFF_WAY_COST = 4;
    /** Stepping up or down a block costs this many steps more. */
    static final int CLIMB_COST = 1;
    /** The street looks this far past its gates and its square for a way round. */
    static final int REACH = 8;
    /** A building is in the street's way when the way round it is this many halves as long as the way through... */
    static final int DETOUR_TIMES_HALF = 3;
    /** ...and this many columns longer. */
    static final int DETOUR_COLUMNS = 12;
    /** The longest main street, in columns, all its branches together. */
    public static final int MAX_LENGTH = 1_200;

    private static final List<ResourceId> GRAVELS = List.of(ResourceId.parse("gravel"), ResourceId.parse("cobblestone"));
    private static final List<ResourceId> COBBLES = List.of(ResourceId.parse("cobblestone"), ResourceId.parse("stone"));
    private static final int[][] STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private Streets() {
    }

    /** What a village of this level paves its main street with: nothing before it is a town, cobbles for a city. */
    public static Optional<Paving> pavingFor(int level) {
        if (level < VillageLevel.TOWN) {
            return Optional.empty();
        }
        return Optional.of(level >= VillageLevel.CITY ? Paving.COBBLED : Paving.GRAVEL);
    }

    /**
     * One gate for each gap in the wall: the columns of {@code open} (every open column of the
     * ring) that touch, side by side or by a corner, are one gateway, and its gate is the column
     * in its middle.
     */
    public static List<Position> gates(Collection<Position> open) {
        var left = new TreeSet<Position>();
        open.forEach(column -> left.add(new Position(column.x(), 0, column.z())));
        var gates = new ArrayList<Position>();
        while (!left.isEmpty()) {
            var gateway = new ArrayList<Position>();
            var queue = new ArrayDeque<Position>();
            queue.add(left.pollFirst());
            while (!queue.isEmpty()) {
                var at = queue.poll();
                gateway.add(at);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        var next = new Position(at.x() + dx, 0, at.z() + dz);
                        if (left.remove(next)) {
                            queue.add(next);
                        }
                    }
                }
            }
            double midX = gateway.stream().mapToInt(Position::x).average().orElse(0);
            double midZ = gateway.stream().mapToInt(Position::z).average().orElse(0);
            gateway.stream()
                    .min(Comparator.comparingDouble((Position at) -> Math.pow(at.x() - midX, 2) + Math.pow(at.z() - midZ, 2))
                            .thenComparing(Comparator.naturalOrder()))
                    .ifPresent(gates::add);
        }
        return List.copyOf(gates);
    }

    /**
     * The main street as planned: {@code columns}, every column of it (see {@link #plan}), and
     * {@code branches}, its centrelines, one for each gate reached, nearest gate first. A branch
     * runs from its gate back towards the square, each column next to the one before, at the
     * height of its walking surface; a branch that meets one planned before it stops at the column
     * where they join, so no stretch of centreline is given twice.
     */
    public record Planned(List<Position> columns, List<List<Position>> branches) {

        public static final Planned NONE = new Planned(List.of(), List.of());

        public Planned {
            columns = List.copyOf(columns);
            branches = branches.stream().map(List::copyOf).toList();
        }
    }

    /**
     * The columns of the main street, each at the height of its walking surface: from the edge of
     * the plaza round {@code center} out to every gate it can reach, the nearest gate's branch
     * first, then widened. The plaza itself is no street, and the street never runs over a column
     * of {@code closed} (where the village's wall stands or will). Empty with no gate in reach.
     */
    public static List<Position> plan(Position center, int plazaRadius, List<Position> gates, List<Lot> lots,
                                      Collection<Position> closed, Footpaths.Ground ground) {
        return planned(center, plazaRadius, gates, lots, closed, ground).columns();
    }

    /** The main street of {@link #plan}, with its centrelines; {@link Planned#NONE} with no gate in reach. */
    public static Planned planned(Position center, int plazaRadius, List<Position> gates, List<Lot> lots,
                                  Collection<Position> closed, Footpaths.Ground ground) {
        var found = search(center, plazaRadius, gates, lots, List.of(), closed, ground);
        if (found.isEmpty()) {
            return Planned.NONE;
        }
        int minX = found.get().minX();
        int minZ = found.get().minZ();
        int width = found.get().width();
        int maxX = minX + width - 1;
        int maxZ = minZ + found.get().depth() - 1;
        var inLot = found.get().inLot();
        var heights = found.get().heights();
        var best = found.get().best();
        var cameFrom = found.get().cameFrom();
        long plaza = (long) plazaRadius * plazaRadius;
        var street = new LinkedHashSet<Position>();
        var centrelines = new ArrayList<List<Position>>();
        var laid = new TreeSet<Integer>();
        gates.stream()
                .map(gate -> (gate.x() - minX) + (gate.z() - minZ) * width)
                .filter(cell -> best[cell] != Integer.MAX_VALUE)
                .sorted(Comparator.comparingInt((Integer cell) -> best[cell]).thenComparing(Comparator.naturalOrder()))
                .forEach(gate -> {
                    var branch = new ArrayList<Integer>();
                    for (int cell = gate; cell != -1 && best[cell] > 0; cell = cameFrom[cell]) {
                        branch.add(cell);
                    }
                    // Its centreline, up to where it joins one planned before it (a gate on another's way gives none).
                    if (!branch.isEmpty() && !laid.contains(branch.getFirst())) {
                        var centreline = new ArrayList<Position>();
                        for (int cell : branch) {
                            centreline.add(new Position(cell % width + minX, heights[cell], cell / width + minZ));
                            if (!laid.add(cell)) {
                                break;
                            }
                        }
                        centrelines.add(centreline);
                    }
                    for (int i = 0; i < branch.size(); i++) {
                        int cell = branch.get(i);
                        int x = cell % width + minX;
                        int z = cell / width + minZ;
                        street.add(new Position(x, heights[cell], z));
                        // Its sides, across the way it comes from and across the way it goes on.
                        for (int other : new int[] {i > 0 ? branch.get(i - 1) : cell, i + 1 < branch.size() ? branch.get(i + 1) : cell}) {
                            int alongX = other % width - cell % width;
                            int alongZ = other / width - cell / width;
                            if (alongX != 0 || alongZ != 0) {
                                for (var side : sides(x, z, alongX, alongZ, heights[cell], center, plaza, ground)) {
                                    boolean within = side.x() >= minX && side.x() <= maxX && side.z() >= minZ && side.z() <= maxZ;
                                    if (within && !inLot[(side.x() - minX) + (side.z() - minZ) * width]) {
                                        street.add(side);
                                    }
                                }
                            }
                        }
                    }
                });
        return street.size() > MAX_LENGTH ? Planned.NONE : new Planned(List.copyOf(street), centrelines);
    }

    /**
     * The building in the main street's way, if taking it down would open the street: the one of
     * {@code removable} (lots of {@code lots}) the way to some gate would cross were they no
     * obstacle, when round it the gate is out of reach, or the street is at least
     * {@link #DETOUR_TIMES_HALF} halves as long and {@link #DETOUR_COLUMNS} columns longer. Only
     * a street that one building alone stands in the way of is opened; the gate nearest the square
     * that asks for it is seen to first.
     */
    public static Optional<Lot> inTheWay(Position center, int plazaRadius, List<Position> gates, List<Lot> lots,
                                         List<Lot> removable, Collection<Position> closed, Footpaths.Ground ground) {
        var open = removable.stream().filter(lots::contains).toList();
        if (open.isEmpty()) {
            return Optional.empty();
        }
        var around = search(center, plazaRadius, gates, lots, List.of(), closed, ground);
        var through = search(center, plazaRadius, gates, lots, open, closed, ground);
        if (around.isEmpty() || through.isEmpty()) {
            return Optional.empty();
        }
        int minX = through.get().minX();
        int minZ = through.get().minZ();
        int width = through.get().width();
        var straight = through.get();
        var cells = gates.stream()
                .map(gate -> (gate.x() - minX) + (gate.z() - minZ) * width)
                .filter(cell -> straight.best()[cell] != Integer.MAX_VALUE)
                .sorted(Comparator.comparingInt((Integer cell) -> straight.best()[cell]).thenComparing(Comparator.naturalOrder()))
                .toList();
        for (int gate : cells) {
            var direct = straight.branch(gate);
            var crossed = new TreeSet<Lot>(Comparator.comparing(Lot::origin).thenComparingInt(Lot::width).thenComparingInt(Lot::depth));
            for (int cell : direct) {
                int x = cell % width + minX;
                int z = cell / width + minZ;
                open.stream().filter(lot -> x >= lot.origin().x() && x <= lot.maxX() && z >= lot.origin().z() && z <= lot.maxZ())
                        .forEach(crossed::add);
            }
            if (crossed.size() != 1) {
                continue;
            }
            boolean reached = around.get().best()[gate] != Integer.MAX_VALUE;
            int detour = reached ? around.get().branch(gate).size() : Integer.MAX_VALUE;
            if (!reached || (2L * detour >= (long) DETOUR_TIMES_HALF * direct.size() && detour - direct.size() >= DETOUR_COLUMNS)) {
                return Optional.of(crossed.first());
            }
        }
        return Optional.empty();
    }

    /** The cheapest way from the square to every column in reach of the gates. */
    private record Search(int minX, int minZ, int width, int depth, boolean[] inLot, int[] heights, int[] best, int[] cameFrom) {

        /** The columns of the way to {@code gate}, from the gate back to the edge of the square. */
        List<Integer> branch(int gate) {
            var branch = new ArrayList<Integer>();
            for (int cell = gate; cell != -1 && best[cell] > 0; cell = cameFrom[cell]) {
                branch.add(cell);
            }
            return branch;
        }
    }

    /**
     * Walks out from the square over everything the street may run on: never a lot of {@code lots}
     * nor a column of {@code closed}, except the lots of {@code through}, crossed as open ground at
     * the height they were levelled to. Empty with no gate, or over too wide a land.
     */
    private static Optional<Search> search(Position center, int plazaRadius, List<Position> gates, List<Lot> lots,
                                           List<Lot> through, Collection<Position> closed, Footpaths.Ground ground) {
        if (gates.isEmpty()) {
            return Optional.empty();
        }
        int minX = Math.min(center.x(), gates.stream().mapToInt(Position::x).min().orElseThrow()) - REACH;
        int maxX = Math.max(center.x(), gates.stream().mapToInt(Position::x).max().orElseThrow()) + REACH;
        int minZ = Math.min(center.z(), gates.stream().mapToInt(Position::z).min().orElseThrow()) - REACH;
        int maxZ = Math.max(center.z(), gates.stream().mapToInt(Position::z).max().orElseThrow()) + REACH;
        int width = maxX - minX + 1;
        int depth = maxZ - minZ + 1;
        if ((long) width * depth > 400L * 400L) {
            return Optional.empty();
        }
        var inLot = new boolean[width * depth];
        for (var lot : lots) {
            if (through.contains(lot)) {
                continue;
            }
            for (int x = Math.max(minX, lot.origin().x()); x <= Math.min(maxX, lot.maxX()); x++) {
                for (int z = Math.max(minZ, lot.origin().z()); z <= Math.min(maxZ, lot.maxZ()); z++) {
                    inLot[(x - minX) + (z - minZ) * width] = true;
                }
            }
        }
        for (var column : closed) {
            if (column.x() >= minX && column.x() <= maxX && column.z() >= minZ && column.z() <= maxZ) {
                inLot[(column.x() - minX) + (column.z() - minZ) * width] = true;
            }
        }
        // Heights: read once a column; Integer.MIN_VALUE where nobody walks.
        var heights = new int[width * depth];
        var read = new boolean[width * depth];
        for (var lot : through) {
            for (int x = Math.max(minX, lot.origin().x()); x <= Math.min(maxX, lot.maxX()); x++) {
                for (int z = Math.max(minZ, lot.origin().z()); z <= Math.min(maxZ, lot.maxZ()); z++) {
                    heights[(x - minX) + (z - minZ) * width] = lot.origin().y();
                    read[(x - minX) + (z - minZ) * width] = true;
                }
            }
        }
        var best = new int[width * depth];
        var cameFrom = new int[width * depth];
        java.util.Arrays.fill(best, Integer.MAX_VALUE);
        java.util.Arrays.fill(cameFrom, -1);
        record Open(int cell, int cost) {
        }
        var open = new PriorityQueue<Open>(Comparator.comparingInt(Open::cost).thenComparingInt(Open::cell));
        long plaza = (long) plazaRadius * plazaRadius;
        for (int x = Math.max(minX, center.x() - plazaRadius); x <= Math.min(maxX, center.x() + plazaRadius); x++) {
            for (int z = Math.max(minZ, center.z() - plazaRadius); z <= Math.min(maxZ, center.z() + plazaRadius); z++) {
                long dx = x - center.x();
                long dz = z - center.z();
                int cell = (x - minX) + (z - minZ) * width;
                if (dx * dx + dz * dz <= plaza && !inLot[cell] && height(cell, x, z, heights, read, ground) != Integer.MIN_VALUE) {
                    best[cell] = 0;
                    open.add(new Open(cell, 0));
                }
            }
        }
        while (!open.isEmpty()) {
            var current = open.poll();
            int cell = current.cell();
            if (current.cost() > best[cell]) {
                continue;
            }
            int x = cell % width + minX;
            int z = cell / width + minZ;
            for (var step : STEPS) {
                int nx = x + step[0];
                int nz = z + step[1];
                if (nx < minX || nx > maxX || nz < minZ || nz > maxZ) {
                    continue;
                }
                int next = (nx - minX) + (nz - minZ) * width;
                if (inLot[next]) {
                    continue;
                }
                int there = height(next, nx, nz, heights, read, ground);
                if (there == Integer.MIN_VALUE || Math.abs(there - heights[cell]) > 1) {
                    continue;
                }
                int total = current.cost() + (ground.isPath(nx, nz) ? 1 : OFF_WAY_COST) + (there != heights[cell] ? CLIMB_COST : 0);
                if (total < best[next]) {
                    best[next] = total;
                    cameFrom[next] = cell;
                    open.add(new Open(next, total));
                }
            }
        }
        return Optional.of(new Search(minX, minZ, width, depth, inLot, heights, best, cameFrom));
    }

    /**
     * The columns beside {@code (x, z)}, across the direction the street runs: those already a way,
     * or both sides where neither is (a new stretch is laid three wide); only level with the street.
     */
    private static List<Position> sides(int x, int z, int alongX, int alongZ, int y, Position center, long plaza,
                                        Footpaths.Ground ground) {
        var level = new ArrayList<Position>();
        var ways = new ArrayList<Position>();
        for (int side = -1; side <= 1; side += 2) {
            int sx = x + side * alongZ;
            int sz = z + side * alongX;
            long dx = sx - center.x();
            long dz = sz - center.z();
            var height = ground.height(sx, sz);
            if (height.isEmpty() || height.getAsInt() != y || dx * dx + dz * dz <= plaza) {
                continue;
            }
            var at = new Position(sx, y, sz);
            level.add(at);
            if (ground.isPath(sx, sz)) {
                ways.add(at);
            }
        }
        return ways.isEmpty() ? level : ways;
    }

    private static int height(int cell, int x, int z, int[] heights, boolean[] read, Footpaths.Ground ground) {
        if (!read[cell]) {
            read[cell] = true;
            heights[cell] = ground.height(x, z).orElse(Integer.MIN_VALUE);
        }
        return heights[cell];
    }

    /** The bill for one block of street, if the stock can pay it. */
    public static Optional<Map<ResourceId, Long>> cost(Paving paving, Stockpile stock) {
        var kinds = paving == Paving.GRAVEL ? GRAVELS : COBBLES;
        return kinds.stream().filter(item -> stock.amount(item) >= 1).findFirst().map(item -> {
            Map<ResourceId, Long> bill = new TreeMap<>();
            bill.put(item, 1L);
            return bill;
        });
    }

    /** Takes one block's bill from the stock; false (nothing taken) if it cannot pay. */
    public static boolean pay(Paving paving, Stockpile stock) {
        var bill = cost(paving, stock);
        bill.ifPresent(items -> items.forEach(stock::withdrawUpTo));
        return bill.isPresent();
    }
}
