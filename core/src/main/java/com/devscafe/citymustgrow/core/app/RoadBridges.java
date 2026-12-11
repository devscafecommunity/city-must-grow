package com.devscafe.citymustgrow.core.app;

import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.network.RoadGround;
import com.devscafe.citymustgrow.core.structure.BridgeGenerator;
import com.devscafe.citymustgrow.core.structure.Grid;
import com.devscafe.citymustgrow.core.structure.Outcome;
import com.devscafe.citymustgrow.core.structure.Palette;
import com.devscafe.citymustgrow.core.structure.Palettes;
import com.devscafe.citymustgrow.core.structure.Role;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Where a dressed road meets water, a bridge of the {@link BridgeGenerator}
 * (docs/decisions/bridge-generator.md): the river measured straight across, along the axis the road
 * runs nearer to, its grade the village's (timber in wood, stone arches in stone, a grand bridge in
 * brick, a lower grade where the higher one cannot span the river), its span the river and an
 * abutment on each bank, turned along the road and set at the river's levels.
 *
 * <p>The generator's {@code y = 0} is the river bed's top, the water two blocks over it and the
 * banks' top one more: the bridge is set with its water level on the real water's surface. The feet
 * of its piers and posts, in that bottom layer, are foundations: where the real bed lies deeper they
 * are carried down to it ({@link Bed}). Its {@link Role#GROUND} under the approaches is soil made up
 * where the bank falls short, at any height. A river wider than the planner bridges
 * ({@code RoadPlanner.Settings#maxBridge}) gets no bridge, and neither does one whose banks are not
 * surveyed: those stay as the road left them.
 */
public final class RoadBridges {

    /** The deepest a foundation is carried below the generator's bed. */
    public static final int MAX_FOUNDATION = 24;
    /** The abutments tried on each bank: a timber bridge's is 4, a stone one's its deck's height less two. */
    private static final int MIN_ABUTMENT = 4;
    private static final int MAX_ABUTMENT = 12;
    /** How much wider than the water a bridge's river may be, where none of its grade spans the water exactly. */
    static final int SLACK = 2;

    private RoadBridges() {
    }

    /** Port: the height of the river bed's top block under a column (the first firm block under the water). */
    @FunctionalInterface
    public interface Bed {

        int top(int x, int z);
    }

    /**
     * A bridge set in the world: its recipe, whether it runs along z (its plan transposed) or along
     * x, the world cell its plan's (0, 0, 0) stands on, its footprint and its works, foundations
     * included.
     */
    public record Bridge(StructureRecipe recipe, boolean alongZ, int x, int y, int z, int sizeX, int sizeZ,
                         List<RoadDressings.Work> works) {

        public Bridge {
            works = List.copyOf(works);
        }

        /** The works of one role, in order. */
        public List<RoadDressings.Work> works(Role role) {
            return works.stream().filter(work -> work.role() == role).toList();
        }

        /** Whether the world column is under the bridge's plan. */
        public boolean covers(int columnX, int columnZ) {
            return columnX >= x && columnX < x + sizeX && columnZ >= z && columnZ < z + sizeZ;
        }
    }

    /** A road with its bridges: the dressing, its stretches of water left unbridged, and the bridges laid in it. */
    public record Bridged(RoadDressings.Dressed dressed, List<Bridge> bridges) {

        public Bridged {
            bridges = List.copyOf(bridges);
        }
    }

    /** The grade of bridge a village of this level builds: timber in wood, stone arches in stone, a grand bridge in brick. */
    public static int grade(int level) {
        return switch (Palettes.Tier.of(level)) {
            case WOOD -> BridgeGenerator.TIMBER;
            case STONE -> BridgeGenerator.STONE;
            case BRICK -> BridgeGenerator.GRAND;
        };
    }

    /** How broad a bridge of the grade is: a road's three blocks between rails or parapets, a grand one's refuges outside them. */
    static int breadth(int grade) {
        return grade == BridgeGenerator.GRAND ? BridgeGenerator.MAX_BREADTH : 5;
    }

    /**
     * The road with a bridge over each of its stretches of water that can have one: the road's own
     * works under a bridge's plan give way to it, and the stretches bridged are no longer reported.
     */
    public static Bridged bridged(RoadDressings.Dressed road, int level, Landscape landscape, long seed, int maxBridge,
                                  RoadGround ground, Bed bed) {
        return bridged(road, level, landscape, seed, maxBridge, ground, bed, RoadDressings.Allowed.EVERYWHERE);
    }

    /** As above; a bridge whose plan would take a column not {@code allowed} (a lot) is not built there. */
    public static Bridged bridged(RoadDressings.Dressed road, int level, Landscape landscape, long seed, int maxBridge,
                                  RoadGround ground, Bed bed, RoadDressings.Allowed allowed) {
        var bridges = new ArrayList<Bridge>();
        var left = new ArrayList<RoadDressings.Water>();
        for (var water : road.water()) {
            var bridge = over(water, level, landscape, seed, maxBridge, ground, bed)
                    .filter(found -> bridges.stream().noneMatch(other -> overlaps(found, other)))
                    .filter(found -> found.works().stream().allMatch(work -> allowed.test(work.x(), work.z())));
            bridge.ifPresentOrElse(bridges::add, () -> left.add(water));
        }
        if (bridges.isEmpty()) {
            return new Bridged(road, List.of());
        }
        var works = new TreeMap<Position, RoadDressings.Work>(Comparator.comparingInt(Position::y).thenComparingInt(Position::z)
                .thenComparingInt(Position::x));
        for (var bridge : bridges) {
            bridge.works().forEach(work -> works.putIfAbsent(new Position(work.x(), work.y(), work.z()), work));
        }
        road.works().stream().filter(work -> bridges.stream().noneMatch(bridge -> bridge.covers(work.x(), work.z())))
                .forEach(work -> works.putIfAbsent(new Position(work.x(), work.y(), work.z()), work));
        return new Bridged(new RoadDressings.Dressed(road.palette(), road.grade(), List.copyOf(works.values()), left), bridges);
    }

    private static boolean overlaps(Bridge one, Bridge other) {
        return one.x() < other.x() + other.sizeX() && other.x() < one.x() + one.sizeX()
                && one.z() < other.z() + other.sizeZ() && other.z() < one.z() + one.sizeZ();
    }

    /**
     * The bridge over one stretch of water, if it can have one: measured straight across from the
     * stretch's middle column, along the axis the stretch runs nearer to (the narrower way across
     * where it does not say), no wider than {@code maxBridge}, from a surveyed bank to a surveyed bank.
     */
    public static Optional<Bridge> over(RoadDressings.Water water, int level, Landscape landscape, long seed, int maxBridge,
                                        RoadGround ground, Bed bed) {
        if (water.columns().isEmpty()) {
            return Optional.empty();
        }
        var first = water.columns().getFirst();
        var last = water.columns().getLast();
        var middle = water.columns().get(water.columns().size() / 2);
        int runX = Math.abs(last.x() - first.x());
        int runZ = Math.abs(last.z() - first.z());
        var acrossX = across(middle.x(), middle.z(), true, maxBridge, ground);
        var acrossZ = across(middle.x(), middle.z(), false, maxBridge, ground);
        boolean alongZ = runX != runZ ? runZ > runX
                : acrossZ.map(Crossing::length).orElse(Integer.MAX_VALUE) < acrossX.map(Crossing::length).orElse(Integer.MAX_VALUE);
        var crossing = alongZ ? acrossZ : acrossX;
        if (crossing.isEmpty()) {
            return Optional.empty();
        }
        var palette = Palettes.forVillage(landscape, level);
        long own = SimRandom.seeded(seed).fork((long) middle.x() << 32 | (middle.z() & 0xFFFFFFFFL)).nextLong();
        for (int grade = grade(level); grade >= BridgeGenerator.TIMBER; grade--) {
            var built = design(crossing.get().length(), breadth(grade), grade, palette, own);
            if (built.isPresent()) {
                return Optional.of(place(built.get(), alongZ, crossing.get(), middle.y(), middle.x(), middle.z(), bed));
            }
        }
        return Optional.empty();
    }

    /** The water straight across a column: its first column along the axis and how many there are. */
    record Crossing(int from, int length) {
    }

    /** Across the water through (x, z) along x (or z): only if both banks are land surveyed and it is at most {@code most} wide. */
    static Optional<Crossing> across(int x, int z, boolean alongX, int most, RoadGround ground) {
        int at = alongX ? x : z;
        int low = at;
        while (at - low <= most && isWater(ground, alongX, low - 1, x, z)) {
            low--;
        }
        int high = at;
        while (high - at <= most && isWater(ground, alongX, high + 1, x, z)) {
            high++;
        }
        int length = high - low + 1;
        if (length > most || !isBank(ground, alongX, low - 1, x, z) || !isBank(ground, alongX, high + 1, x, z)) {
            return Optional.empty();
        }
        return Optional.of(new Crossing(low, length));
    }

    private static RoadGround.Cell cell(RoadGround ground, boolean alongX, int along, int x, int z) {
        return alongX ? ground.cell(along, z) : ground.cell(x, along);
    }

    private static boolean isWater(RoadGround ground, boolean alongX, int along, int x, int z) {
        return cell(ground, alongX, along, x, z).ground() == RoadGround.Ground.WATER;
    }

    private static boolean isBank(RoadGround ground, boolean alongX, int along, int x, int z) {
        var bank = cell(ground, alongX, along, x, z).ground();
        return bank == RoadGround.Ground.OPEN || bank == RoadGround.Ground.ROUGH;
    }

    /**
     * The shortest plan whose river, between its two abutments, spans {@code river}: exactly, or
     * up to {@link #SLACK} wider where no plan of the grade fits it exactly (the arches of a stone
     * bridge come in few sizes), the extra standing over the banks.
     */
    private static Optional<Designed> design(int river, int depth, int grade, String palette, long seed) {
        for (int slack = 0; slack <= SLACK; slack++) {
            for (int abutment = MIN_ABUTMENT; abutment <= MAX_ABUTMENT; abutment++) {
                int width = river + slack + 2 * abutment;
                if (width < BridgeGenerator.MIN_SIZE || width > BridgeGenerator.MAX_SIZE) {
                    continue;
                }
                var recipe = new StructureRecipe(BridgeGenerator.TYPE, BridgeGenerator.VERSION, width, depth, grade, 0, palette, seed);
                if (Structures.generate(recipe) instanceof Outcome.Built built && abutment(built.plan().grid()) == abutment) {
                    return Optional.of(new Designed(recipe, built.plan().grid(), abutment + slack / 2));
                }
            }
        }
        return Optional.empty();
    }

    /** A plan, and how many of its columns at its west end stand west of the water. */
    private record Designed(StructureRecipe recipe, Grid grid, int abutment) {
    }

    /** The columns of a plan's west end on the bank: the made-up ground under the approach, and the abutment's wall. */
    static int abutment(Grid grid) {
        int middle = grid.depth() / 2;
        int bank = 0;
        while (bank < grid.width() && grid.role(bank, 1, middle) == Role.GROUND) {
            bank++;
        }
        return bank + 1;
    }

    /**
     * The plan set in the world: its river columns over the crossing, its middle row on the road's
     * column, its water level on the water's surface {@code surface}; each cell a work, and under
     * every pier or post a foundation down to the bed.
     */
    private static Bridge place(Designed designed, boolean alongZ, Crossing crossing, int surface, int x, int z, Bed bed) {
        var grid = alongZ ? designed.grid().transposed() : designed.grid();
        int start = crossing.from() - designed.abutment();
        int side = (alongZ ? x : z) - designed.recipe().depth() / 2;
        int originX = alongZ ? side : start;
        int originZ = alongZ ? start : side;
        int originY = surface - BridgeGenerator.WATER;
        var palette = Palettes.find(designed.recipe().palette()).orElseThrow();
        var works = new ArrayList<RoadDressings.Work>();
        for (int gy = 0; gy < grid.height(); gy++) {
            for (int gz = 0; gz < grid.depth(); gz++) {
                for (int gx = 0; gx < grid.width(); gx++) {
                    var role = grid.role(gx, gy, gz);
                    if (role == Role.OUTSIDE) {
                        continue;
                    }
                    var work = work(originX + gx, originY + gy, originZ + gz, role, grid, gx, gy, gz, palette);
                    works.add(work);
                    if (gy == 0 && work.kind().builds()) {
                        int floor = Math.max(bed.top(work.x(), work.z()), originY - MAX_FOUNDATION);
                        for (int y = originY - 1; y > floor; y--) {
                            works.add(new RoadDressings.Work(work.x(), y, work.z(), role, work.state(), Placement.Kind.SOLID, work.item()));
                        }
                    }
                }
            }
        }
        works.sort(Comparator.comparingInt(RoadDressings.Work::y).thenComparingInt(RoadDressings.Work::z)
                .thenComparingInt(RoadDressings.Work::x));
        return new Bridge(designed.recipe(), alongZ, originX, originY, originZ, grid.width(), grid.depth(), works);
    }

    private static RoadDressings.Work work(int x, int y, int z, Role role, Grid grid, int gx, int gy, int gz, Palette palette) {
        if (role == Role.GROUND) {
            return new RoadDressings.Work(x, y, z, role, Palette.AIR, Placement.Kind.FILL, Optional.empty());
        }
        var kind = !role.built() ? Placement.Kind.AIR : role.detail() ? Placement.Kind.DETAIL : Placement.Kind.SOLID;
        var item = role.built() ? Optional.of(palette.block(role)) : Optional.<com.devscafe.citymustgrow.api.ResourceId>empty();
        return new RoadDressings.Work(x, y, z, role, palette.state(role, grid.facing(gx, gy, gz)), kind, item);
    }
}
