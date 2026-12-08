package com.devscafe.citymustgrow.core.structure;

import java.util.ArrayList;
import java.util.List;

/** Houses for the tests, and ways to look into them. */
final class Houses {

    record Cell(int x, int y, int z) {
    }

    private Houses() {
    }

    static StructureRecipe recipe(int width, int depth, long seed) {
        return new StructureRecipe(HouseGenerator.TYPE, HouseGenerator.VERSION, width, depth, Palettes.DEFAULT, seed);
    }

    static StructurePlan plan(int width, int depth, long seed) {
        var outcome = Structures.generate(recipe(width, depth, seed));
        if (outcome instanceof Outcome.Built built) {
            return built.plan();
        }
        throw new AssertionError("no house " + width + "x" + depth + " for seed " + seed + ": " + outcome);
    }

    static List<Cell> cells(Grid grid, Role role) {
        var found = new ArrayList<Cell>();
        for (int y = 0; y < grid.height(); y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    if (grid.role(x, y, z) == role) {
                        found.add(new Cell(x, y, z));
                    }
                }
            }
        }
        return found;
    }
}
