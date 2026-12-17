package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * No generated roof ends flush with a wall: every generator's plan goes through the
 * {@link VoxelValidator}, which gives up a sloped roof without an eave past each side wall and a
 * verge past each gable end ({@link Flaw.Kind#FLUSH_ROOF}).
 */
class RoofOverhangTest {

    /** A shed of walls {@code wall} high under a lean-to roof, the roof reaching {@code over} past each wall. */
    private static StructurePlan shed(int over) {
        int box = 3;
        int size = box + 2 * over;
        var grid = new Grid(size, 4, size);
        for (int z = 0; z < size; z++) {
            for (int x = 0; x < size; x++) {
                boolean in = x >= over && x < over + box && z >= over && z < over + box;
                boolean wall = in && (x == over || x == over + box - 1 || z == over || z == over + box - 1);
                grid.set(x, 0, z, in ? (wall ? Role.PLINTH : Role.FLOOR) : Role.GROUND);
                if (wall) {
                    grid.set(x, 1, z, Role.WALL);
                    grid.set(x, 2, z, Role.WALL);
                } else if (in) {
                    grid.set(x, 1, z, Role.CLEAR);
                    grid.set(x, 2, z, Role.CLEAR);
                }
                grid.set(x, 3, z, Role.ROOF, Facing.NORTH);
            }
        }
        return new StructurePlan(new StructureRecipe("house", HouseGenerator.VERSION, size, size, "oak", 1L), grid,
                Facing.NORTH, List.of());
    }

    private static List<Flaw> flush(StructurePlan plan) {
        return VoxelValidator.check(plan, List.of()).stream().filter(flaw -> flaw.kind() == Flaw.Kind.FLUSH_ROOF).toList();
    }

    @Test
    void a_roof_ending_flush_with_its_walls_is_a_flaw_and_one_that_overhangs_them_is_not() {
        assertThat(flush(shed(0))).isNotEmpty();
        assertThat(flush(shed(1))).isEmpty();
    }

    @Test
    void every_shipped_size_of_every_roofed_generator_overhangs_its_walls() {
        record Asked(String type, int floors, int beds, int minWidth, int maxWidth, int minDepth, int maxDepth) {
        }
        var shipped = List.of(new Asked("house", 1, 1, 7, 9, 7, 9), new Asked("house", 1, 2, 7, 11, 7, 11),
                new Asked("house", 2, 4, 7, 11, 10, 12), new Asked("watchtower", 1, 0, 7, 8, 7, 8),
                new Asked("storehouse", 1, 0, 9, 11, 11, 13), new Asked("garrison", 1, 4, 12, 13, 13, 15),
                new Asked("church", 1, 0, 21, 21, 29, 29), new Asked("church", 2, 0, 21, 21, 29, 29),
                new Asked("church", 3, 0, 21, 21, 29, 29), new Asked("hall", 1, 0, 13, 15, 11, 13),
                new Asked("hall", 2, 0, 19, 21, 15, 17), new Asked("hall", 3, 0, 25, 27, 23, 24),
                new Asked("well", 1, 0, 5, 7, 5, 7), new Asked("fletcher", 1, 1, 9, 11, 12, 14),
                new Asked("forge", 3, 1, 9, 11, 12, 14), new Asked("farmstead", 2, 1, 9, 11, 13, 15),
                new Asked("fisher", 3, 1, 9, 11, 11, 13));
        for (var asked : shipped) {
            int built = 0;
            for (var palette : List.of("oak", "spruce_stone", "birch_brick", "sandstone")) {
                for (long seed = 0; seed < 3; seed++) {
                    var recipe = Structures.design(new Brief(asked.type(), asked.floors(), asked.beds(), asked.minWidth(),
                            asked.maxWidth(), asked.minDepth(), asked.maxDepth(), palette, Long.MAX_VALUE, seed));
                    if (recipe.isEmpty()) {
                        continue;
                    }
                    built++;
                    var plan = ((Outcome.Built) Structures.generate(recipe.get())).plan();
                    assertThat(flush(plan)).as(recipe.get().id().toString()).isEmpty();
                }
            }
            // A village asking for one of these gets one, whatever its landscape.
            assertThat(built).as(asked.toString()).isGreaterThanOrEqualTo(10);
        }
    }
}
