package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import java.util.List;

/**
 * The village's market: a paved square open at its front and its back, with a row of stalls down
 * each side facing in. A stall is three wide: four posts, a counter between the front two, the
 * goods (a barrel or a bale) between the back two, room behind the counter for whoever keeps it,
 * and over it all a striped awning that reaches one further out, over the customer. A lamp post
 * stands in the middle of the back; the middle of the square is kept clear for the trading desk.
 *
 * <p>How many stalls a row has follows from the depth; what each one's counter and goods are is
 * drawn from the seed ({@link Phase#TRIM}).
 */
public final class MarketGenerator implements StructureGenerator {

    public static final String TYPE = "market";
    public static final int VERSION = 1;
    /** Two rows of stalls, four deep each with the awning, and a lane between them. */
    public static final int MIN_SIZE = 9;
    public static final int MAX_SIZE = 15;
    /** A stall's width, along its row. */
    static final int STALL = 3;
    /** How far a stall's awning reaches in from the side, the customer's row included. */
    static final int REACH = 4;
    /** The level of the awning. */
    static final int AWNING = 3;

    @Override
    public String type() {
        return TYPE;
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

    /** The grid seen from one row of stalls: {@code across} in from its side, {@code along} the row. */
    private record Row(Grid grid, boolean east) {

        void set(int across, int y, int along, Role role) {
            grid.set(east ? grid.width() - 1 - across : across, y, along, role);
        }
    }

    @Override
    public Outcome generate(StructureRecipe recipe) {
        if (!recipe.type().equals(TYPE) || recipe.version() != VERSION) {
            return new Outcome.Inviable(Phase.PROGRAM, "not a market of version " + VERSION);
        }
        if (Palettes.find(recipe.palette()).isEmpty()) {
            return new Outcome.Inviable(Phase.PROGRAM, "no palette " + recipe.palette());
        }
        if (Math.min(recipe.width(), recipe.depth()) < MIN_SIZE || Math.max(recipe.width(), recipe.depth()) > MAX_SIZE) {
            return new Outcome.Inviable(Phase.MASSING, "a market is " + MIN_SIZE + " to " + MAX_SIZE + " a side");
        }
        var grid = new Grid(recipe.width(), AWNING + 1, recipe.depth());
        for (int z = 0; z < grid.depth(); z++) {
            for (int x = 0; x < grid.width(); x++) {
                grid.set(x, 0, z, Role.PAVING);
                for (int y = 1; y < grid.height(); y++) {
                    grid.set(x, y, z, Role.CLEAR);
                }
            }
        }
        var trim = Phase.TRIM.random(recipe.seed());
        int stalls = (grid.depth() + 1) / (STALL + 1);
        int first = (grid.depth() - (stalls * (STALL + 1) - 1)) / 2;
        for (var row : List.of(new Row(grid, false), new Row(grid, true))) {
            for (int stall = 0; stall < stalls; stall++) {
                stall(row, first + stall * (STALL + 1), trim);
            }
        }
        // The lamp post at the back.
        int middle = (grid.width() - 1) / 2;
        grid.set(middle, 1, grid.depth() - 1, Role.POST);
        grid.set(middle, 2, grid.depth() - 1, Role.POST);
        grid.set(middle, AWNING, grid.depth() - 1, Role.LANTERN);
        var plan = new StructurePlan(recipe, grid, Facing.NORTH, List.of());
        var flaws = VoxelValidator.check(plan, List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER));
        return flaws.isEmpty() ? new Outcome.Built(plan) : new Outcome.Inviable(Phase.VOXEL, flaws.getFirst().toString());
    }

    /** One stall, from {@code along} on: posts, counter, goods, and the awning over them and the customer. */
    private static void stall(Row row, int along, SimRandom trim) {
        for (int y = 1; y < AWNING; y++) {
            for (int across : new int[] {0, 2}) {
                row.set(across, y, along, Role.POST);
                row.set(across, y, along + STALL - 1, Role.POST);
            }
        }
        row.set(0, 1, along + 1, trim.nextInt(3) == 0 ? Role.HAY : Role.BARREL);
        row.set(2, 1, along + 1, trim.nextInt(2) == 0 ? Role.LEDGE : Role.BARREL);
        for (int across = 0; across < REACH; across++) {
            for (int step = 0; step < STALL; step++) {
                row.set(across, AWNING, along + step, step % 2 == 0 ? Role.CANOPY : Role.STRIPE);
            }
        }
    }
}
