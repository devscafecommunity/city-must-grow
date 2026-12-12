package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.network.Road;
import com.devscafe.citymustgrow.core.network.RoadGround;
import com.devscafe.citymustgrow.core.network.RoadPoint;
import com.devscafe.citymustgrow.core.structure.Palette;
import com.devscafe.citymustgrow.core.structure.Palettes;
import com.devscafe.citymustgrow.core.structure.RoadColumn;
import com.devscafe.citymustgrow.core.structure.RoadDresser;
import com.devscafe.citymustgrow.core.structure.RoadGrade;
import com.devscafe.citymustgrow.core.structure.Role;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Stockpile;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * The road dresser joined to the village network and to the village's main street
 * (docs/decisions/road-dressing.md, section 6): the network's columns and its idea of the ground
 * become a {@link RoadColumn} centreline, the village's level gives the {@link RoadGrade} and its
 * landscape the palette, and what {@link RoadDresser} draws comes back as {@link Work}, block by
 * block in world coordinates, with what each block takes from a village's stock.
 *
 * <p>The structure package never sees the network nor the other way round; this class, in the
 * application layer, is where they meet. Pure and deterministic, like the dresser.
 */
public final class RoadDressings {

    /** The way's width, for a road between villages and for a main street alike: three, as both were laid before. */
    public static final int WIDTH = 3;

    /** What a road block of these roles is: the way and its edges, which a village remembers as its street. */
    private static final Set<Role> WAY = Set.of(Role.PAVING, Role.TRACK, Role.MASONRY, Role.MASONRY_SLAB, Role.DRESSED);
    /** The blocks a shovel makes of the ground: nothing to pay. */
    private static final Set<Role> FREE = Set.of(Role.TRACK);
    /** Suffixes of a shaped block, and the whole blocks it may be paid with. */
    private static final List<String> SHAPES = List.of("_slab", "_stairs", "_wall", "_fence");

    private RoadDressings() {
    }

    /** Which columns of the world the road may take: those of a lot, a wall or a plaza are not its own. */
    @FunctionalInterface
    public interface Allowed {

        Allowed EVERYWHERE = (x, z) -> true;

        boolean test(int x, int z);
    }

    /**
     * One block of the road's work. {@code state} is the block as the game reads it ({@code air} for
     * a cell kept free), {@code kind} how it is built: {@link Placement.Kind#SOLID} and
     * {@link Placement.Kind#DETAIL} are laid, {@link Placement.Kind#AIR} is cleared,
     * {@link Placement.Kind#FILL} is soil made up where the land falls short. {@code item} is what the
     * block takes from a stock; nothing for the path a shovel leaves, the air cleared or the soil.
     */
    public record Work(int x, int y, int z, Role role, String state, Placement.Kind kind, Optional<ResourceId> item) {

        /** Whether it is the way or its edge (not a lamp, not air, not soil): what a village keeps as its street. */
        public boolean way() {
            return WAY.contains(role);
        }
    }

    /**
     * A stretch of water the road crosses: its centreline's columns (each at the height of the
     * water's surface) and the height of the block the way is laid in on each bank ({@code fromY}
     * before the water, {@code toY} after it).
     */
    public record Water(List<RoadColumn> columns, int fromY, int toY) {

        public Water {
            columns = List.copyOf(columns);
        }

        public int length() {
            return columns.size();
        }
    }

    /**
     * A road dressed: the palette and the grade it is dressed in, its works sorted from the bottom up
     * (then north to south, west to east), and the stretches of water it crosses, left for a bridge.
     */
    public record Dressed(String palette, RoadGrade grade, List<Work> works, List<Water> water) {

        public Dressed {
            works = List.copyOf(works);
            water = List.copyOf(water);
        }

        /** The works of one role, in order. */
        public List<Work> works(Role role) {
            return works.stream().filter(work -> work.role() == role).toList();
        }
    }

    /** The grade a village of this level dresses its roads in: a track in wood, cobbles in stone, an avenue in brick. */
    public static RoadGrade grade(int level) {
        return RoadGrade.of(Palettes.Tier.of(level));
    }

    /** The palette a village of this landscape and level dresses its roads in: the one it builds its houses in. */
    public static String palette(Landscape landscape, int level) {
        return Palettes.forVillage(landscape, level);
    }

    /**
     * The network's ground as the dresser reads it: open and rough land are land, water is water;
     * land not surveyed is left alone, and so is lava, which the planner never crosses.
     */
    public static RoadColumn column(int x, int z, RoadGround.Cell cell) {
        return switch (cell.ground()) {
            case OPEN, ROUGH -> RoadColumn.land(x, z, cell.y());
            case WATER -> RoadColumn.water(x, z, cell.y());
            case LAVA, UNKNOWN -> new RoadColumn(x, z, cell.y(), RoadColumn.Ground.UNKNOWN);
        };
    }

    /** The centreline of a run of a road's columns, each read off {@code ground}. */
    public static List<RoadColumn> centreline(List<RoadPoint> run, RoadGround ground) {
        return run.stream().map(point -> column(point.x(), point.z(), ground.cell(point.x(), point.z()))).toList();
    }

    /** The main street's branch as a centreline: every column of it is land, at its walking surface. */
    public static List<RoadColumn> centreline(List<Position> branch) {
        return branch.stream().map(at -> RoadColumn.land(at.x(), at.z(), at.y())).toList();
    }

    /** The columns split where one is not next to the one before it (diagonals included): each run is a centreline. */
    public static List<List<RoadPoint>> runs(List<RoadPoint> columns) {
        var runs = new ArrayList<List<RoadPoint>>();
        var run = new ArrayList<RoadPoint>();
        for (var column : columns) {
            if (!run.isEmpty()) {
                var last = run.getLast();
                if (Math.max(Math.abs(last.x() - column.x()), Math.abs(last.z() - column.z())) != 1) {
                    runs.add(List.copyOf(run));
                    run.clear();
                }
            }
            run.add(column);
        }
        if (!run.isEmpty()) {
            runs.add(List.copyOf(run));
        }
        return List.copyOf(runs);
    }

    /** A road's seed, from its corners: the same road keeps its worn verges however often it is dressed. */
    public static long seed(Road road) {
        long seed = 0x9E3779B97F4A7C15L;
        for (var point : road.waypoints()) {
            seed = SimRandom.seeded(seed).fork((long) point.x() << 32 | (point.z() & 0xFFFFFFFFL)).nextLong();
        }
        return seed;
    }

    /** A village's seed for its main street. */
    public static long seed(VillageId village) {
        var id = village.value();
        return SimRandom.seeded(id.getMostSignificantBits() ^ id.getLeastSignificantBits()).fork(0x57_EE7L).nextLong();
    }

    /**
     * A road between two villages dressed over the columns it paves ({@link Road#pavable}: the
     * villages' own squares are left to them), split where those columns break off. {@code level}
     * and {@code landscape} are the poorer village's.
     */
    public static Dressed road(Road road, int clearance, int level, Landscape landscape, RoadGround ground, Allowed allowed) {
        var lines = runs(road.pavable(clearance)).stream().map(run -> centreline(run, ground)).toList();
        return dress(lines, level, landscape, seed(road), allowed);
    }

    /** The village's main street dressed along its branches ({@code Streets.Planned#branches}). */
    public static Dressed street(List<List<Position>> branches, int level, Landscape landscape, long seed, Allowed allowed) {
        return dress(branches.stream().filter(branch -> !branch.isEmpty()).map(RoadDressings::centreline).toList(),
                level, landscape, seed, allowed);
    }

    /**
     * Dresses each centreline of {@code lines} in the grade and palette of the level and landscape
     * and keeps the works on {@code allowed} columns. Where two lines cross, a column of one's way
     * takes the place of the other's edge whole (no curb across a street that joins); elsewhere
     * what is laid wins over soil, and soil over air, else the first line's block stays.
     */
    public static Dressed dress(List<List<RoadColumn>> lines, int level, Landscape landscape, long seed, Allowed allowed) {
        var grade = grade(level);
        var key = palette(landscape, level);
        var palette = Palettes.find(key).orElseThrow();
        var settings = RoadDresser.Settings.of(WIDTH, grade, seed);
        var columns = new TreeMap<Long, TreeMap<Integer, Work>>();
        var water = new ArrayList<Water>();
        for (var line : lines) {
            if (line.isEmpty()) {
                continue;
            }
            var dressing = RoadDresser.dress(line, settings);
            var mine = new TreeMap<Long, TreeMap<Integer, Work>>();
            // The placed blocks come in the order of the cells they are made of.
            var placedAll = dressing.placed(palette);
            for (int i = 0; i < placedAll.size(); i++) {
                var placed = placedAll.get(i);
                if (allowed.test(placed.x(), placed.z())) {
                    mine.computeIfAbsent(key(placed.x(), placed.z()), column -> new TreeMap<>()).put(placed.y(),
                            work(placed.x(), placed.y(), placed.z(), dressing.cells().get(i).role(), placed.state(), placed.kind(), palette));
                }
            }
            mine.forEach((column, works) -> {
                var old = columns.get(column);
                if (old == null || isWay(works) && !isWay(old)) {
                    columns.put(column, works);
                } else if (isWay(works) == isWay(old)) {
                    works.forEach((y, work) -> old.merge(y, work, (was, now) -> rank(now.kind()) > rank(was.kind()) ? now : was));
                }
            });
            for (var bridge : dressing.bridges()) {
                water.add(new Water(line.subList(bridge.start(), bridge.end() + 1), bridge.fromY(), bridge.toY()));
            }
        }
        var works = new ArrayList<Work>();
        columns.values().forEach(column -> works.addAll(column.values()));
        works.sort(Comparator.comparingInt(Work::y).thenComparingInt(Work::z).thenComparingInt(Work::x));
        return new Dressed(key, grade, works, water);
    }

    /** Whether a column is of the way itself, not of its edges. */
    private static boolean isWay(TreeMap<Integer, Work> column) {
        return column.values().stream().anyMatch(work -> work.role() == Role.PAVING || work.role() == Role.TRACK);
    }

    private static long key(int x, int z) {
        return (long) x << 32 | (z & 0xFFFFFFFFL);
    }

    private static Work work(int x, int y, int z, Role role, String state, Placement.Kind kind, Palette palette) {
        var item = kind.builds() && !FREE.contains(role) ? Optional.of(palette.block(role)) : Optional.<ResourceId>empty();
        return new Work(x, y, z, role, state, kind, item);
    }

    private static int rank(Placement.Kind kind) {
        return kind.builds() ? 2 : kind == Placement.Kind.FILL ? 1 : 0;
    }

    /**
     * What a block may be paid with, best first: the block itself, then for a slab, a stair, a wall
     * or a fence the whole block it is cut from (a stone brick slab from stone bricks, an oak fence
     * from oak planks).
     */
    public static List<ResourceId> standIns(ResourceId item) {
        var items = new ArrayList<ResourceId>();
        items.add(item);
        for (var shape : SHAPES) {
            if (item.path().endsWith(shape)) {
                var base = item.path().substring(0, item.path().length() - shape.length());
                for (var whole : List.of(base, base + "s", base + "_planks")) {
                    var stand = ResourceId.of(item.namespace(), whole);
                    if (!items.contains(stand)) {
                        items.add(stand);
                    }
                }
            }
        }
        return List.copyOf(items);
    }

    /** What a stock would give for one {@code item}: the first of its {@link #standIns} it holds. */
    public static Optional<ResourceId> payable(ResourceId item, Stockpile stock) {
        return standIns(item).stream().filter(stand -> stock.amount(stand) >= 1).findFirst();
    }

    /** Takes one {@code item} (or a stand-in) from the first of {@code stocks} that has it; false if none has. */
    public static boolean pay(ResourceId item, List<Stockpile> stocks) {
        for (var stock : stocks) {
            var paid = payable(item, stock);
            if (paid.isPresent()) {
                stock.withdrawUpTo(paid.get(), 1);
                return true;
            }
        }
        return false;
    }
}
