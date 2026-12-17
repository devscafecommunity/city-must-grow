package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.List;

/**
 * The village's well, in the middle of a little paved square: a shaft of water (one block across,
 * or three where the square is wide enough) inside a curb of masonry, four posts on the curb's
 * corners carrying a hipped roof of the village's wood that overhangs them by one and ends in a
 * ridge block (in a palette that builds flat, a cap of stone slabs instead), and a lantern at each
 * corner of the ground under the roof.
 *
 * <p>Everything follows from the size: it has no door, no bed and nothing drawn from the seed.
 */
public final class WellGenerator implements StructureGenerator {

    public static final String TYPE = "well";
    public static final int VERSION = 1;
    /** The curb round a shaft of one, and the overhang of the roof. */
    public static final int MIN_SIZE = 5;
    public static final int MAX_SIZE = 11;
    /** From this side on the shaft is three across. */
    static final int WIDE_FROM = 7;
    /** The level the roof's eaves are at: the curb, then two of posts. */
    static final int EAVES = 4;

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

    @Override
    public Outcome generate(StructureRecipe recipe) {
        if (!recipe.type().equals(TYPE) || recipe.version() != VERSION) {
            return new Outcome.Inviable(Phase.PROGRAM, "not a well of version " + VERSION);
        }
        var palette = Palettes.find(recipe.palette());
        if (palette.isEmpty()) {
            return new Outcome.Inviable(Phase.PROGRAM, "no palette " + recipe.palette());
        }
        int narrow = Math.min(recipe.width(), recipe.depth());
        if (narrow < MIN_SIZE || Math.max(recipe.width(), recipe.depth()) > MAX_SIZE) {
            return new Outcome.Inviable(Phase.MASSING, "a well is " + MIN_SIZE + " to " + MAX_SIZE + " a side");
        }
        int shaft = narrow >= WIDE_FROM ? 3 : 1;
        int curb = shaft + 2;
        int roof = curb + 2;
        int top = (roof - 1) / 2;
        boolean flat = palette.get().flatRoofed();
        var grid = new Grid(recipe.width(), flat ? EAVES + 1 : EAVES + top + 1, recipe.depth());
        // The roof's square, from its corner (rx, rz); the curb sits one in from it.
        int rx = (recipe.width() - roof) / 2;
        int rz = (recipe.depth() - roof) / 2;

        for (int z = 0; z < grid.depth(); z++) {
            for (int x = 0; x < grid.width(); x++) {
                grid.set(x, 0, z, Role.PAVING);
                for (int y = 1; y < grid.height(); y++) {
                    grid.set(x, y, z, Role.CLEAR);
                }
            }
        }
        for (int v = 0; v < roof; v++) {
            for (int u = 0; u < roof; u++) {
                int x = rx + u;
                int z = rz + v;
                int in = Math.min(Math.min(u, v), Math.min(roof - 1 - u, roof - 1 - v));
                if (in >= 2) {
                    grid.set(x, 0, z, Role.WATER);
                } else if (in == 1) {
                    grid.set(x, 0, z, Role.PLINTH);
                    grid.set(x, 1, z, Role.MASONRY);
                    boolean corner = (u == 1 || u == roof - 2) && (v == 1 || v == roof - 2);
                    for (int y = 2; corner && y < EAVES; y++) {
                        grid.set(x, y, z, Role.POST);
                    }
                } else if ((u == 0 || u == roof - 1) && (v == 0 || v == roof - 1)) {
                    grid.set(x, 1, z, Role.LANTERN);
                }
                if (flat) {
                    grid.set(x, EAVES, z, Role.MASONRY_SLAB);
                    continue;
                }
                // A hipped roof: each ring a step higher, on whole blocks of the roof's wood under it.
                for (int y = EAVES; y < EAVES + in; y++) {
                    grid.set(x, y, z, Role.SHINGLE);
                }
                if (in == top) {
                    grid.set(x, EAVES + in, z, Role.RIDGE);
                } else {
                    var up = in == u ? Facing.EAST : in == roof - 1 - u ? Facing.WEST : in == v ? Facing.SOUTH : Facing.NORTH;
                    grid.set(x, EAVES + in, z, Role.ROOF, up);
                }
            }
        }
        var plan = new StructurePlan(recipe, grid, Facing.NORTH, List.of());
        var flaws = VoxelValidator.check(plan, List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER));
        return flaws.isEmpty() ? new Outcome.Built(plan) : new Outcome.Inviable(Phase.VOXEL, flaws.getFirst().toString());
    }
}
