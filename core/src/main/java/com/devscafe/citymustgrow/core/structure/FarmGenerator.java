package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.List;

/**
 * A village's field: farmland sown with wheat inside a curb of logs, watered by channels that run
 * the length of the field but for its two end furrows, as many as it takes for every furrow to lie
 * within {@link #REACH} of one; a fence on the curb, open in the middle of its front and its back,
 * with a lantern on each front corner and a composter on a back one. The end furrows cross the
 * channels, so whoever is in the field walks out by a gap (v2; v1 ran its channels into the curb and
 * shut in the strips with no gap).
 *
 * <p>The channels run along the longer side, so a long field takes few. It has no door, no bed and
 * no roof: the recipe's floors and beds are not asked of it. Which back corner takes the composter
 * is drawn from the seed ({@link Phase#TRIM}); the rest follows from the size.
 */
public final class FarmGenerator implements StructureGenerator {

    public static final String TYPE = "farm";
    public static final int VERSION = 2;
    /** A curb, five furrows (a channel among them) and a curb. */
    public static final int MIN_SIZE = 7;
    public static final int MAX_SIZE = 15;
    /** How far from water farmland stays wet. */
    public static final int REACH = 4;
    /** The curb, the fence on it and the lanterns on the fence. */
    private static final int HEIGHT = 3;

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

    /** Whether the field's channels run along x (it is wider than deep) rather than along z. */
    private record Field(int width, int depth) {

        boolean alongX() {
            return width > depth;
        }

        /** How many furrows lie across the channels, inside the curb. */
        int across() {
            return (alongX() ? depth : width) - 2;
        }

        int channels() {
            return Math.ceilDiv(across(), 2 * REACH + 1);
        }

        /**
         * Whether the cell inside the curb is in a channel. A channel stops a furrow short of either
         * end of the field: the furrows at the ends cross over it, so every strip of the field joins
         * the gaps in the fence (no villager wades a channel: a strip between two of them, or one with
         * no gap, shut in whoever stood in it).
         */
        boolean channel(int x, int z) {
            int along = alongX() ? x : z;
            int length = alongX() ? width : depth;
            if (along <= 1 || along >= length - 2) {
                return false;
            }
            int at = (alongX() ? z : x) - 1;
            for (int i = 0; i < channels(); i++) {
                if (at == (2 * i + 1) * across() / (2 * channels())) {
                    return true;
                }
            }
            return false;
        }

        boolean curb(int x, int z) {
            return x == 0 || z == 0 || x == width - 1 || z == depth - 1;
        }

        boolean corner(int x, int z) {
            return (x == 0 || x == width - 1) && (z == 0 || z == depth - 1);
        }

        /** The gap in the fence on either end: the middle, where the end furrow crosses every channel. */
        int gap() {
            return (width - 1) / 2;
        }
    }

    @Override
    public Outcome generate(StructureRecipe recipe) {
        if (!recipe.type().equals(TYPE) || recipe.version() != VERSION) {
            return new Outcome.Inviable(Phase.PROGRAM, "not a farm of version " + VERSION);
        }
        if (Palettes.find(recipe.palette()).isEmpty()) {
            return new Outcome.Inviable(Phase.PROGRAM, "no palette " + recipe.palette());
        }
        if (Math.min(recipe.width(), recipe.depth()) < MIN_SIZE || Math.max(recipe.width(), recipe.depth()) > MAX_SIZE) {
            return new Outcome.Inviable(Phase.MASSING, "a farm is " + MIN_SIZE + " to " + MAX_SIZE + " a side");
        }
        var field = new Field(recipe.width(), recipe.depth());
        var grid = new Grid(field.width(), HEIGHT, field.depth());
        boolean composterEast = Phase.TRIM.random(recipe.seed()).nextInt(2) == 0;
        for (int z = 0; z < field.depth(); z++) {
            for (int x = 0; x < field.width(); x++) {
                for (int y = 1; y < HEIGHT; y++) {
                    grid.set(x, y, z, Role.CLEAR);
                }
                if (field.curb(x, z)) {
                    curb(grid, field, x, z, composterEast);
                } else if (field.channel(x, z)) {
                    grid.set(x, 0, z, Role.WATER);
                } else {
                    grid.set(x, 0, z, Role.FARMLAND);
                    grid.set(x, 1, z, Role.CROP);
                }
            }
        }
        var plan = new StructurePlan(recipe, grid, Facing.NORTH, List.of());
        var flaws = VoxelValidator.check(plan, List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER));
        return flaws.isEmpty() ? new Outcome.Built(plan) : new Outcome.Inviable(Phase.VOXEL, flaws.getFirst().toString());
    }

    /** The curb of logs, the fence on it with its two gaps, the lanterns at the front, the composter at the back. */
    private static void curb(Grid grid, Field field, int x, int z, boolean composterEast) {
        grid.set(x, 0, z, Role.BEAM);
        boolean end = z == 0 || z == field.depth() - 1;
        if (end && !field.corner(x, z) && x == field.gap()) {
            return;
        }
        boolean back = z == field.depth() - 1;
        if (back && field.corner(x, z) && (x == field.width() - 1) == composterEast) {
            grid.set(x, 1, z, Role.COMPOSTER);
            return;
        }
        grid.set(x, 1, z, Role.RAIL);
        if (z == 0 && field.corner(x, z)) {
            grid.set(x, 2, z, Role.LANTERN);
        }
    }
}
