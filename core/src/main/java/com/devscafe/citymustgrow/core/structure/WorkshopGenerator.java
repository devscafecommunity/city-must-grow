package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * A craftsman's workshop of a {@link Workshop} family: a house of the {@link HouseGenerator} (with
 * its bed: the craftsman lives where it works) whose door looks into a work yard, drawn by the
 * family's {@link WorkshopDesign}. The workshop's workstations ({@link Workshop#stations}, one more at
 * each grade) go where the design puts them in the yard and the rest inside the house against a
 * wall ({@link Anchor.Kind#WORKSTATION}, each a job site); the design marks where its craftsman works
 * besides ({@link Anchor.Kind#WORK_SPOT}).
 *
 * <p>The recipe's {@code floors} is the workshop's grade (its house is always of one floor). The
 * yard is as deep as the design wants it at that grade, the whole length of the house's front; the
 * house is drawn on the rest of the lot and kept only if its door looks into the yard: the recipe's
 * seed, then the next ones drawn from it, on each side of the lot in turn. A grade's workshop on a
 * lot is the grade before's, grown: the same seed, so the same house, and a yard with more in it.
 */
public final class WorkshopGenerator implements StructureGenerator {

    public static final int VERSION = 4;
    /** The least a yard is: the fence, a row of the trade's things, a row under the eaves. */
    public static final int YARD = 3;
    /** The deepest a design may ask its yard. */
    public static final int MAX_YARD = 7;
    public static final int MAX_SIZE = HouseGenerator.MAX_SIZE + MAX_YARD;
    /** How many houses are drawn before the lot is given up. */
    static final int HOUSES = 6;
    private static final long NEXT = 0x9E3779B97F4A7C15L;

    private final Workshop kind;

    public WorkshopGenerator(Workshop kind) {
        this.kind = kind;
    }

    /** One generator for each family of workshop. */
    public static List<StructureGenerator> all() {
        return java.util.Arrays.stream(Workshop.values()).<StructureGenerator>map(WorkshopGenerator::new).toList();
    }

    public Workshop kind() {
        return kind;
    }

    @Override
    public String type() {
        return kind.type();
    }

    @Override
    public int version() {
        return VERSION;
    }

    @Override
    public int minSize() {
        return HouseGenerator.MIN_SIZE;
    }

    @Override
    public int minSize(String palette) {
        return Palettes.find(palette).filter(Palette::flatRoofed).isPresent() ? HouseGenerator.MIN_SIZE : HouseGenerator.MIN_SLOPED;
    }

    @Override
    public int maxSize() {
        return MAX_SIZE;
    }

    /** How deep the yard of this grade is. */
    public int yard(int grade) {
        return Math.clamp(kind.design().rows(grade), YARD, MAX_YARD);
    }

    @Override
    public Outcome generate(StructureRecipe recipe) {
        if (!recipe.type().equals(type()) || recipe.version() != VERSION) {
            return new Outcome.Inviable(Phase.PROGRAM, "not a " + type() + " of version " + VERSION);
        }
        if (Palettes.find(recipe.palette()).isEmpty()) {
            return new Outcome.Inviable(Phase.PROGRAM, "no palette " + recipe.palette());
        }
        if (recipe.floors() > kind.grades()) {
            return new Outcome.Inviable(Phase.PROGRAM, "a " + type() + " has " + kind.grades() + " grades");
        }
        if (Math.max(recipe.width(), recipe.depth()) > MAX_SIZE) {
            return new Outcome.Inviable(Phase.MASSING, "a workshop is " + MAX_SIZE + " a side at most");
        }
        String last = "no house's door looks into the yard";
        long seed = recipe.seed();
        for (int house = 0; house < HOUSES; house++, seed += NEXT) {
            for (var yardSide : List.of(Facing.NORTH, Facing.SOUTH, Facing.WEST, Facing.EAST)) {
                var built = withYard(recipe, yardSide, seed);
                if (built instanceof Outcome.Built) {
                    return built;
                }
                last = ((Outcome.Inviable) built).reason();
            }
        }
        return new Outcome.Inviable(Phase.FACADE, last);
    }

    /** The house on the lot but for a yard on {@code yardSide}, if its door looks that way. */
    private Outcome withYard(StructureRecipe recipe, Facing yardSide, long seed) {
        int grade = recipe.floors();
        int rows = yard(grade);
        boolean acrossZ = yardSide.dx() == 0;
        int houseWidth = acrossZ ? recipe.width() : recipe.width() - rows;
        int houseDepth = acrossZ ? recipe.depth() - rows : recipe.depth();
        if (Math.min(houseWidth, houseDepth) < HouseGenerator.MIN_SIZE
                || Math.max(houseWidth, houseDepth) > HouseGenerator.MAX_SIZE) {
            return new Outcome.Inviable(Phase.MASSING, "no room for a house beside a yard of " + rows);
        }
        var asked = new StructureRecipe(HouseGenerator.TYPE, HouseGenerator.VERSION, houseWidth, houseDepth, 1,
                Math.max(1, recipe.beds()), recipe.palette(), seed);
        // The shell: its rooms are furnished last, round the stations the yard has no room for.
        if (!(new HouseGenerator().shell(asked) instanceof Outcome.Built built)) {
            return new Outcome.Inviable(Phase.MASSING, "no house of " + houseWidth + "x" + houseDepth);
        }
        if (built.plan().front() != yardSide) {
            return new Outcome.Inviable(Phase.FACADE, "the door looks " + built.plan().front() + ", not into the yard");
        }
        var house = built.plan();
        int offsetX = yardSide == Facing.WEST ? rows : 0;
        int offsetZ = yardSide == Facing.NORTH ? rows : 0;
        var grid = new Grid(recipe.width(), Math.max(house.grid().height(), WorkYard.HEIGHT + 1), recipe.depth());
        for (int y = 0; y < house.grid().height(); y++) {
            for (int z = 0; z < house.grid().depth(); z++) {
                for (int x = 0; x < house.grid().width(); x++) {
                    grid.set(x + offsetX, y, z + offsetZ, house.grid().role(x, y, z), house.grid().facing(x, y, z));
                }
            }
        }
        var anchors = new ArrayList<Anchor>();
        house.anchors().forEach(anchor -> anchors.add(new Anchor(anchor.kind(), anchor.x() + offsetX, anchor.y(),
                anchor.z() + offsetZ, anchor.facing())));
        var door = anchors.stream().filter(anchor -> anchor.kind() == Anchor.Kind.ENTRANCE).findFirst().orElseThrow();
        var yard = new WorkYard(grid, yardSide, rows, acrossZ ? door.x() : door.z(), grade,
                Phase.TRIM.random(recipe.seed()).nextLong());
        lay(yard);
        var stations = kind.stations(grade);
        kind.design().draw(yard, stations);
        anchors.addAll(yard.anchors());
        // What the yard has no room for goes inside, one at a time, each where it leaves the house sound.
        var left = new ArrayList<>(stations);
        yard.placed().forEach(left::remove);
        for (var station : left) {
            var inside = placeInside(recipe, grid, house.front(), anchors, door, station);
            if (inside.isEmpty()) {
                return new Outcome.Inviable(Phase.INTERIOR, "no room for the " + station.name().toLowerCase(java.util.Locale.ROOT));
            }
            anchors.add(inside.get());
        }
        var plan = Furnishing.furnish(new StructurePlan(recipe, cropped(grid), house.front(), anchors), Furnishing.Use.HOUSE,
                Phase.FURNISHING.random(recipe.seed()));
        var flaws = VoxelValidator.check(plan, List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER));
        return flaws.isEmpty() ? new Outcome.Built(plan) : new Outcome.Inviable(Phase.VOXEL, flaws.getFirst().toString());
    }

    /** The yard before a design draws: paved, fenced on its outer sides but for the way in, a lantern on each outer corner. */
    private static void lay(WorkYard yard) {
        for (int row = 0; row < yard.rows(); row++) {
            for (int along = 0; along < yard.length(); along++) {
                yard.set(row, along, 0, Role.PAVING);
                for (int y = 1; y <= WorkYard.HEIGHT; y++) {
                    yard.set(row, along, y, Role.CLEAR);
                }
                boolean edge = row == 0 || along == 0 || along == yard.length() - 1;
                if (edge && !(row == 0 && along == yard.door())) {
                    yard.set(row, along, 1, Role.RAIL);
                    if (row == 0 && (along == 0 || along == yard.length() - 1)) {
                        yard.set(row, along, 2, Role.LANTERN);
                    }
                }
            }
        }
    }

    /** A workstation against a wall of the house's ground floor, the farthest from the door that leaves the house sound. */
    private static Optional<Anchor> placeInside(StructureRecipe recipe, Grid grid, Facing front, List<Anchor> anchors,
                                                Anchor door, Role station) {
        for (var spot : stationSpots(grid, door)) {
            grid.set(spot.x(), spot.y(), spot.z(), station, spot.facing());
            var with = new ArrayList<>(anchors);
            with.add(spot);
            if (VoxelValidator.check(new StructurePlan(recipe, grid, front, with), List.of(AgentProfile.VILLAGER,
                    AgentProfile.PLAYER)).isEmpty()) {
                return Optional.of(spot);
            }
            grid.set(spot.x(), spot.y(), spot.z(), Role.CLEAR);
        }
        return Optional.empty();
    }

    /**
     * Where a workstation may stand inside: a free cell of the ground floor against a wall, not
     * beside the door, facing into the room; the farthest from the door first.
     */
    private static List<Anchor> stationSpots(Grid grid, Anchor door) {
        var spots = new ArrayList<Anchor>();
        for (int z = 1; z < grid.depth() - 1; z++) {
            for (int x = 1; x < grid.width() - 1; x++) {
                if (grid.role(x, 1, z) != Role.CLEAR || grid.role(x, 0, z) != Role.FLOOR
                        || Math.abs(x - door.x()) + Math.abs(z - door.z()) <= 2) {
                    continue;
                }
                for (var side : Facing.values()) {
                    var behind = grid.role(x + side.dx(), 1, z + side.dz());
                    if (behind == Role.BASE || behind == Role.WALL || behind == Role.POST || behind == Role.CHIMNEY) {
                        spots.add(new Anchor(Anchor.Kind.WORKSTATION, x, 1, z, side.rotated(2)));
                        break;
                    }
                }
            }
        }
        spots.sort(Comparator.<Anchor>comparingInt(spot -> -(Math.abs(spot.x() - door.x()) + Math.abs(spot.z() - door.z())))
                .thenComparingInt(Anchor::z).thenComparingInt(Anchor::x));
        return spots;
    }

    /** The grid cut down to the levels that hold anything, and one of air over them. */
    private static Grid cropped(Grid grid) {
        int highest = 0;
        for (int y = 0; y < grid.height(); y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    var role = grid.role(x, y, z);
                    if (role != Role.OUTSIDE && role != Role.CLEAR) {
                        highest = y;
                    }
                }
            }
        }
        var cut = new Grid(grid.width(), Math.min(grid.height(), highest + 2), grid.depth());
        for (int y = 0; y < cut.height(); y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    cut.set(x, y, z, grid.role(x, y, z), grid.facing(x, y, z));
                }
            }
        }
        return cut;
    }
}
