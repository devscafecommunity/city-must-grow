package com.devscafe.citymustgrow.core.structure;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** The wall's structures for the tests, and ways to look into them. */
final class Ramparts {

    /** Every palette's key: each wood and the desert's, in each tier. */
    static final List<String> PALETTES;

    static {
        var keys = new ArrayList<String>();
        for (var tier : Palettes.Tier.values()) {
            for (var base : Palettes.WOODS) {
                keys.add(Palettes.key(base, tier));
            }
            keys.add(Palettes.key(Palettes.SANDSTONE, tier));
        }
        PALETTES = List.copyOf(keys);
    }

    static final List<AgentProfile> EVERYONE = List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER);

    private Ramparts() {
    }

    static StructureRecipe tower(int width, int depth, int floors, String palette, long seed) {
        return new StructureRecipe(WallTowerGenerator.TYPE, WallTowerGenerator.VERSION, width, depth, floors, 0, palette,
                seed);
    }

    static StructureRecipe gatehouse(int width, int depth, int floors, String palette, long seed) {
        return new StructureRecipe(GatehouseGenerator.TYPE, GatehouseGenerator.VERSION, width, depth, floors, 0, palette,
                seed);
    }

    static StructurePlan plan(StructureRecipe recipe) {
        var outcome = Structures.generate(recipe);
        if (outcome instanceof Outcome.Built built) {
            return built.plan();
        }
        throw new AssertionError("nothing built for " + recipe.id() + ": " + outcome);
    }

    /** The column of the grid's middle along x: where the towers' wall line runs for an odd shaft. */
    static Towers.Shaft towerShaft(StructureRecipe recipe) {
        int sideX = Towers.shaftSide(recipe.width() - 2);
        int sideZ = Towers.shaftSide(recipe.depth() - 2);
        int ox = (recipe.width() - sideX - 2) / 2;
        int oz = (recipe.depth() - sideZ - 2) / 2;
        return new Towers.Shaft(ox + 1, oz + 1, ox + sideX, oz + sideZ);
    }

    /** The two towers of a gatehouse, north then south. */
    static List<Towers.Shaft> gatehouseShafts(StructureRecipe recipe) {
        int gate = GatehouseGenerator.GATE_WIDTH;
        int side = Math.min(Towers.shaftSide(recipe.width() - 2), Towers.shaftSide((recipe.depth() - gate - 2) / 2));
        int ox = (recipe.width() - side - 2) / 2;
        int oz = (recipe.depth() - (2 * side + gate + 2)) / 2;
        var north = new Towers.Shaft(ox + 1, oz + 1, ox + side, oz + side);
        var south = new Towers.Shaft(ox + 1, north.z1() + gate + 1, ox + side, north.z1() + gate + side);
        return List.of(north, south);
    }

    static boolean open(Grid grid, int x, int y, int z) {
        return grid.role(x, y, z).matter() == Role.Matter.OPEN;
    }

    /**
     * Whether a villager walks from {@code from} (standing there) to {@code to}: a step up, or down
     * as far as it may drop, at a time, opening doors but never a gate (villagers cannot), beyond the
     * grid on the level land around it. Its own walker, not the generator's.
     */
    static boolean villagerWalks(Grid grid, int[] from, int[] to) {
        int w = grid.width() + 2;
        int d = grid.depth() + 2;
        int h = grid.height() + 1;
        var seen = new boolean[w * d * h];
        var queue = new ArrayDeque<int[]>();
        queue.add(from);
        seen[((from[1] * d) + from[2] + 1) * w + from[0] + 1] = true;
        while (!queue.isEmpty()) {
            var cell = queue.poll();
            if (cell[0] == to[0] && cell[1] == to[1] && cell[2] == to[2]) {
                return true;
            }
            for (var side : Facing.values()) {
                int x = cell[0] + side.dx();
                int z = cell[2] + side.dz();
                if (x < -1 || x > grid.width() || z < -1 || z > grid.depth()) {
                    continue;
                }
                for (int y = cell[1] - AgentProfile.VILLAGER.maxDrop(); y <= cell[1] + 1; y++) {
                    if (y < 1 || y >= h || seen[((y * d) + z + 1) * w + x + 1] || !stands(grid, x, y, z)) {
                        continue;
                    }
                    boolean clear = true;
                    for (int over = cell[1] + 2; over < y + 2; over++) {
                        clear &= passable(grid, cell[0], over, cell[2]);
                    }
                    for (int over = y + 2; over < cell[1] + 2; over++) {
                        clear &= passable(grid, x, over, z);
                    }
                    if (clear) {
                        seen[((y * d) + z + 1) * w + x + 1] = true;
                        queue.add(new int[] {x, y, z});
                    }
                }
            }
        }
        return false;
    }

    private static boolean stands(Grid grid, int x, int y, int z) {
        boolean ground = grid.holds(x, y - 1, z) ? grid.role(x, y - 1, z).solid() || (y - 1 == 0
                && grid.role(x, 0, z) == Role.OUTSIDE) : y - 1 == 0;
        return ground && passable(grid, x, y, z) && passable(grid, x, y + 1, z);
    }

    private static boolean passable(Grid grid, int x, int y, int z) {
        if (!grid.holds(x, y, z)) {
            return y >= 1;
        }
        var role = grid.role(x, y, z);
        return role.matter() == Role.Matter.OPEN || (role.matter() == Role.Matter.DOOR && role != Role.GATE);
    }
}
