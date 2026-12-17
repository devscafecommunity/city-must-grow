package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * A craftsman's workshop: a house of the village's own (a {@link HouseGenerator} house, with its bed:
 * the craftsman lives where it works) with the trade's workstation inside, against a wall, and a
 * work yard before its door, fenced but for the way in, where what the trade works with stands about
 * (a fletcher's targets and bales, a mason's blocks, a smith's furnace, a builder's timber).
 *
 * <p>One generator for each {@link Trade}: its type is the trade's. The workstation is the trade's
 * job site, so a vanilla villager takes the trade there ({@link Anchor.Kind#WORKSTATION}); the
 * builder's table is the builder's. What stands in the yard is never a job site, so a workshop
 * gives one trade, as vanilla's do.
 *
 * <p>The yard is {@link #YARD} deep, the whole length of the house's front: the house is drawn on the
 * rest of the lot, and kept only if its door looks into the yard. The house's seed is the recipe's,
 * then the next ones drawn from it, until one does; which of the free cells the workstation and the
 * yard's things take follows from the house.
 */
public final class WorkshopGenerator implements StructureGenerator {

    public static final int VERSION = 2;
    /** The fence, a row for what the trade keeps out of doors, and a row under the eaves. */
    public static final int YARD = 3;
    /** The smallest house under a sloped roof, and its yard. */
    public static final int MIN_SIZE = HouseGenerator.MIN_SLOPED + YARD;
    public static final int MAX_SIZE = HouseGenerator.MAX_SIZE;
    /** How many houses are drawn before the lot is given up. */
    static final int HOUSES = 6;
    private static final long NEXT = 0x9E3779B97F4A7C15L;
    /** The fence and a lantern on its corners; the shed's roof. */
    private static final int YARD_HEIGHT = 4;
    /** The shed's roof, over two of headroom. */
    private static final int SHED_ROOF = 3;
    /** The fewest cells along the yard a shed is put up over. */
    private static final int SHED = 2;

    /**
     * The trades a village raises a workshop for: the type of its generator, its workstation, and
     * what stands in its yard (the first one stacked two high where it is a block that stacks).
     */
    public enum Trade {
        BUILDER("builders_workshop", Role.BUILDERS_TABLE, List.of(Role.LUMBER, Role.MASONRY, Role.CRAFTING_TABLE, Role.LUMBER)),
        FLETCHER("fletcher", Role.FLETCHING_TABLE, List.of(Role.HAY, Role.TARGET, Role.LUMBER, Role.TARGET)),
        BUTCHER("butcher", Role.SMOKER, List.of(Role.HAY, Role.LUMBER, Role.HAY)),
        SHEPHERD("shepherd", Role.LOOM, List.of(Role.HAY, Role.CANOPY, Role.STRIPE, Role.HAY)),
        FISHER("fisher", Role.BARREL, List.of(Role.LUMBER, Role.HAY, Role.LUMBER)),
        MASON("mason", Role.STONECUTTER, List.of(Role.MASONRY, Role.DRESSED, Role.MASONRY_SLAB, Role.MASONRY)),
        TOOLSMITH("toolsmith", Role.SMITHING_TABLE, List.of(Role.MASONRY, Role.FURNACE, Role.LUMBER)),
        WEAPONSMITH("weaponsmith", Role.GRINDSTONE, List.of(Role.MASONRY, Role.FURNACE, Role.TARGET)),
        ARMORER("armorer", Role.BLAST_FURNACE, List.of(Role.DRESSED, Role.FURNACE, Role.MASONRY)),
        LEATHERWORKER("leatherworker", Role.CAULDRON, List.of(Role.HAY, Role.CANOPY, Role.RAIL));

        private final String type;
        private final Role station;
        private final List<Role> yard;

        Trade(String type, Role station, List<Role> yard) {
            this.type = type;
            this.station = station;
            this.yard = yard;
        }

        public String type() {
            return type;
        }

        public Role station() {
            return station;
        }

        public List<Role> yard() {
            return yard;
        }
    }

    /** One generator for each trade. */
    public static List<StructureGenerator> all() {
        return java.util.Arrays.stream(Trade.values()).<StructureGenerator>map(WorkshopGenerator::new).toList();
    }

    private final Trade trade;

    public WorkshopGenerator(Trade trade) {
        this.trade = trade;
    }

    public Trade trade() {
        return trade;
    }

    @Override
    public String type() {
        return trade.type();
    }

    @Override
    public int version() {
        return VERSION;
    }

    @Override
    public int minSize() {
        return MIN_SIZE;
    }

    @Override
    public int maxSize() {
        return MAX_SIZE;
    }

    @Override
    public Outcome generate(StructureRecipe recipe) {
        if (!recipe.type().equals(type()) || recipe.version() != VERSION) {
            return new Outcome.Inviable(Phase.PROGRAM, "not a " + type() + " of version " + VERSION);
        }
        if (Palettes.find(recipe.palette()).isEmpty()) {
            return new Outcome.Inviable(Phase.PROGRAM, "no palette " + recipe.palette());
        }
        if (Math.min(recipe.width(), recipe.depth()) < HouseGenerator.MIN_SIZE
                || Math.max(recipe.width(), recipe.depth()) < MIN_SIZE || Math.max(recipe.width(), recipe.depth()) > MAX_SIZE) {
            return new Outcome.Inviable(Phase.MASSING, "a workshop is " + HouseGenerator.MIN_SIZE + " to " + MAX_SIZE
                    + " a side, and " + MIN_SIZE + " the longer");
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
        boolean acrossZ = yardSide.dx() == 0;
        int houseWidth = acrossZ ? recipe.width() : recipe.width() - YARD;
        int houseDepth = acrossZ ? recipe.depth() - YARD : recipe.depth();
        if (Math.min(houseWidth, houseDepth) < HouseGenerator.MIN_SIZE) {
            return new Outcome.Inviable(Phase.MASSING, "no room for a house beside the yard");
        }
        var asked = new StructureRecipe(HouseGenerator.TYPE, HouseGenerator.VERSION, houseWidth, houseDepth,
                recipe.floors(), Math.max(1, recipe.beds()), recipe.palette(), seed);
        if (!(Structures.generate(asked) instanceof Outcome.Built built)) {
            return new Outcome.Inviable(Phase.MASSING, "no house of " + houseWidth + "x" + houseDepth);
        }
        var house = built.plan();
        if (house.front() != yardSide) {
            return new Outcome.Inviable(Phase.FACADE, "the door looks " + house.front() + ", not into the yard");
        }
        int offsetX = yardSide == Facing.WEST ? YARD : 0;
        int offsetZ = yardSide == Facing.NORTH ? YARD : 0;
        var grid = new Grid(recipe.width(), Math.max(house.grid().height(), YARD_HEIGHT), recipe.depth());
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
        yard(grid, yardSide, door);

        var candidates = stationSpots(grid, door);
        for (var spot : candidates) {
            grid.set(spot.x(), spot.y(), spot.z(), trade.station(), spot.facing());
            var withStation = new ArrayList<>(anchors);
            withStation.add(spot);
            var plan = new StructurePlan(recipe, grid, house.front(), withStation);
            if (VoxelValidator.check(plan, List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER)).isEmpty()) {
                return new Outcome.Built(plan);
            }
            grid.set(spot.x(), spot.y(), spot.z(), Role.CLEAR);
        }
        return new Outcome.Inviable(Phase.INTERIOR, "no room for the " + trade.station().name().toLowerCase(java.util.Locale.ROOT));
    }

    /**
     * The yard, in the {@link #YARD} rows on {@code side}: paved, fenced on its three outer sides but
     * for the way to the door, a lantern on each outer corner, and the trade's things along it away
     * from the door.
     */
    private void yard(Grid grid, Facing side, Anchor door) {
        boolean acrossZ = side.dx() == 0;
        int length = acrossZ ? grid.width() : grid.depth();
        int doorAt = acrossZ ? door.x() : door.z();
        for (int row = 0; row < YARD; row++) {
            for (int along = 0; along < length; along++) {
                var cell = cell(grid, side, row, along);
                grid.set(cell[0], 0, cell[1], Role.PAVING);
                for (int y = 1; y < grid.height(); y++) {
                    grid.set(cell[0], y, cell[1], Role.CLEAR);
                }
                boolean edge = row == 0 || along == 0 || along == length - 1;
                if (edge && !(row == 0 && along == doorAt)) {
                    // The fence runs across the yard's open side; it looks along the way it runs.
                    grid.set(cell[0], 1, cell[1], Role.RAIL);
                    if (row == 0 && (along == 0 || along == length - 1)) {
                        grid.set(cell[0], 2, cell[1], Role.LANTERN);
                    }
                }
            }
        }
        // The shed: on the longer stretch of the yard beside the way in, a lean-to on two posts at its
        // fence end and its far end, its roof one step of the house's roofing over the yard's inner rows.
        int before = doorAt - 2;
        int after = length - 2 - (doorAt + 2) + 1;
        boolean low = before >= after;
        int from = low ? 1 : doorAt + 2;
        int to = low ? doorAt - 2 : length - 2;
        boolean shed = to - from + 1 >= SHED;
        var up = side.rotated(2);
        if (shed) {
            for (int along = from; along <= to; along++) {
                for (int row = 1; row < YARD; row++) {
                    var cell = cell(grid, side, row, along);
                    grid.set(cell[0], SHED_ROOF, cell[1], Role.AWNING, up);
                }
            }
            for (int along : new int[] {from, to}) {
                var cell = cell(grid, side, 1, along);
                for (int y = 1; y < SHED_ROOF; y++) {
                    grid.set(cell[0], y, cell[1], Role.POST);
                }
            }
        }
        // Inside the fence, away from the way in (and the cell either side of it): under the shed
        // first, then the farthest from the door.
        var free = new ArrayList<int[]>();
        for (int row = 1; row < YARD; row++) {
            for (int along = 1; along < length - 1; along++) {
                var cell = cell(grid, side, row, along);
                if (Math.abs(along - doorAt) > 1 && grid.role(cell[0], 1, cell[1]) == Role.CLEAR) {
                    free.add(new int[] {row, along});
                }
            }
        }
        int shedFrom = from;
        int shedTo = to;
        free.sort(Comparator.<int[]>comparingInt(spot -> shed && spot[1] >= shedFrom && spot[1] <= shedTo ? 0 : 1)
                .thenComparingInt(spot -> -Math.abs(spot[1] - doorAt))
                .thenComparingInt(spot -> -spot[0]).thenComparingInt(spot -> spot[1]));
        free.sort(Comparator.<int[]>comparingInt(spot -> -Math.abs(spot[1] - doorAt))
                .thenComparingInt(spot -> -spot[0]).thenComparingInt(spot -> spot[1]));
        var lies = acrossZ ? Facing.EAST : Facing.NORTH;
        for (int i = 0; i < trade.yard().size() && i < free.size(); i++) {
            var role = trade.yard().get(i);
            var cell = cell(grid, side, free.get(i)[0], free.get(i)[1]);
            grid.set(cell[0], 1, cell[1], role, role == Role.LUMBER ? lies : side);
            if (i == 0 && role.solid() && grid.role(cell[0], 2, cell[1]) == Role.CLEAR) {
                grid.set(cell[0], 2, cell[1], role, role == Role.LUMBER ? lies : side);
            }
        }
    }

    /** The cell of the yard's {@code row} (0 at the lot's edge) and {@code along} it, as x and z. */
    private static int[] cell(Grid grid, Facing side, int row, int along) {
        return switch (side) {
            case NORTH -> new int[] {along, row};
            case SOUTH -> new int[] {along, grid.depth() - 1 - row};
            case WEST -> new int[] {row, along};
            case EAST -> new int[] {grid.width() - 1 - row, along};
        };
    }

    /**
     * Where the workstation may stand: a free cell of the ground floor against a wall, not beside
     * the door, facing into the room; the farthest from the door first.
     */
    private static List<Anchor> stationSpots(Grid grid, Anchor door) {
        var spots = new ArrayList<Anchor>();
        for (int z = 1; z < grid.depth() - 1; z++) {
            for (int x = 1; x < grid.width() - 1; x++) {
                if (grid.role(x, 1, z) != Role.CLEAR || grid.role(x, 0, z) != Role.FLOOR
                        || Math.abs(x - door.x()) + Math.abs(z - door.z()) <= 2) {
                    continue;
                }
                Optional<Facing> away = Optional.empty();
                for (var side : Facing.values()) {
                    var behind = grid.role(x + side.dx(), 1, z + side.dz());
                    if (behind == Role.BASE || behind == Role.WALL || behind == Role.POST || behind == Role.CHIMNEY) {
                        away = Optional.of(side.rotated(2));
                        break;
                    }
                }
                int fx = x;
                int fz = z;
                away.ifPresent(facing -> spots.add(new Anchor(Anchor.Kind.WORKSTATION, fx, 1, fz, facing)));
            }
        }
        spots.sort(Comparator.<Anchor>comparingInt(spot -> -(Math.abs(spot.x() - door.x()) + Math.abs(spot.z() - door.z())))
                .thenComparingInt(Anchor::z).thenComparingInt(Anchor::x));
        return spots;
    }
}
