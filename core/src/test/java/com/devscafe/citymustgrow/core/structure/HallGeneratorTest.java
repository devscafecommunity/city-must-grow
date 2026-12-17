package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class HallGeneratorTest {

    private static final List<AgentProfile> EVERYONE = List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER);
    private static final List<String> PALETTES = List.of("oak", "spruce_stone", "dark_oak_brick", "birch", "acacia_stone",
            "cherry_brick", "sandstone", "sandstone_brick");

    static StructureRecipe recipe(int width, int depth, int grade, int beds, String palette, long seed) {
        return new StructureRecipe(HallGenerator.TYPE, HallGenerator.VERSION, width, depth, grade, beds, palette, seed);
    }

    static StructurePlan plan(StructureRecipe recipe) {
        var outcome = Structures.generate(recipe);
        if (outcome instanceof Outcome.Built built) {
            return built.plan();
        }
        throw new AssertionError("no seat for " + recipe + ": " + outcome);
    }

    static StructurePlan plan(int width, int depth, int grade, long seed) {
        return plan(recipe(width, depth, grade, 1, Palettes.DEFAULT, seed));
    }

    private static boolean has(Grid grid, Role role) {
        return !Houses.cells(grid, role).isEmpty();
    }

    @Test
    void every_grade_size_seed_and_palette_gives_a_sound_seat_of_that_size() {
        int checked = 0;
        for (int grade = 1; grade <= HallGenerator.MAX_GRADE; grade++) {
            int from = HallGenerator.minSide(grade);
            for (int width : new int[] {from, from + 1, from + 4, 30, HallGenerator.MAX_SIZE}) {
                for (int depth : new int[] {from, from + 3, 27, HallGenerator.MAX_SIZE - 1}) {
                    for (long seed = 0; seed < 2; seed++) {
                        var palette = PALETTES.get((int) ((width + depth + seed + grade) % PALETTES.size()));
                        int beds = (int) ((width + seed) % 3);
                        var recipe = recipe(width, depth, grade, beds, palette, seed * 7_919 + width * 31L + depth);
                        var plan = plan(recipe);
                        var grid = plan.grid();
                        var what = recipe + "\n" + grid.render();

                        assertThat(VoxelValidator.check(plan, EVERYONE)).as(what).isEmpty();
                        assertThat(grid.width()).as(what).isEqualTo(width);
                        assertThat(grid.depth()).as(what).isEqualTo(depth);
                        assertThat(Houses.cells(grid, Role.DOOR_LOWER)).as(what).hasSize(1);
                        assertThat(Houses.cells(grid, Role.BED_FOOT)).as(what).hasSize(beds);
                        assertThat(plan.anchors(Anchor.Kind.BED)).as(what).hasSize(beds);
                        assertThat(plan.anchors(Anchor.Kind.LIGHT)).as(what).isNotEmpty()
                                .hasSameSizeAs(Houses.cells(grid, Role.LIGHT));
                        checked++;
                    }
                }
            }
        }
        assertThat(checked).isEqualTo(3 * 5 * 4 * 2);
    }

    @Test
    void the_same_recipe_gives_the_same_seat() {
        for (int grade = 1; grade <= 3; grade++) {
            var recipe = recipe(27, 25, grade, 2, "spruce_stone", 42L);

            var once = Structures.emit(recipe).orElseThrow();
            var again = Structures.emit(recipe).orElseThrow();

            assertThat(again.blueprint()).isEqualTo(once.blueprint());
            assertThat(again.states()).isEqualTo(once.states());
            assertThat(new HallGenerator().generate(recipe)).isEqualTo(new HallGenerator().generate(recipe));
        }
    }

    @Test
    void seeds_give_many_different_seats() {
        for (int grade = 1; grade <= 3; grade++) {
            var grids = new HashSet<Grid>();
            for (long seed = 0; seed < 12; seed++) {
                grids.add(plan(25, 25, grade, seed).grid());
            }
            assertThat(grids).as("grade " + grade).hasSizeGreaterThan(4);
        }
    }

    @Test
    void the_door_is_in_the_middle_of_a_long_side_and_opens_onto_the_land() {
        for (int grade = 1; grade <= 3; grade++) {
            for (int[] size : new int[][] {{31, 25}, {25, 31}, {27, 27}, {28, 24}}) {
                for (long seed = 0; seed < 8; seed++) {
                    var plan = plan(size[0], size[1], grade, seed);
                    var grid = plan.grid();
                    var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
                    var front = plan.front();
                    var what = grade + " " + size[0] + "x" + size[1] + " seed " + seed;

                    assertThat(door.facing()).as(what).isEqualTo(front);
                    assertThat(grid.role(door.x(), 1, door.z())).as(what).isEqualTo(Role.DOOR_LOWER);
                    assertThat(grid.facing(door.x(), 1, door.z())).as(what).isEqualTo(front.rotated(2));
                    boolean alongX = front.dx() == 0;
                    int across = alongX ? size[0] : size[1];
                    if (size[0] != size[1]) {
                        // The front is a long side.
                        assertThat(across).as(what).isEqualTo(Math.max(size[0], size[1]));
                    }
                    // On the axis: the middle cell, the western (northern) of the two on an even side.
                    int along = alongX ? door.x() : door.z();
                    assertThat(along).as(what).isIn((across - 1) / 2, across / 2);
                    int outX = door.x() + front.dx();
                    int outZ = door.z() + front.dz();
                    assertThat(grid.role(outX, 0, outZ)).as(what).isIn(Role.GROUND, Role.PAVING);
                    assertThat(List.of(grid.role(outX, 1, outZ), grid.role(outX, 2, outZ))).as(what)
                            .allMatch(role -> role.matter() == Role.Matter.OPEN);
                }
            }
        }
    }

    @Test
    void a_seat_grown_a_grade_keeps_its_front_and_its_axis() {
        for (long seed = 0; seed < 20; seed++) {
            for (int[] size : new int[][] {{25, 25}, {33, 27}, {24, 30}}) {
                Facing front = null;
                Integer axis = null;
                for (int grade = 1; grade <= 3; grade++) {
                    var plan = plan(size[0], size[1], grade, seed);
                    var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
                    int along = plan.front().dx() == 0 ? door.x() : door.z();
                    if (front == null) {
                        front = plan.front();
                        axis = along;
                    }
                    var what = size[0] + "x" + size[1] + " seed " + seed + " grade " + grade;
                    assertThat(plan.front()).as(what).isEqualTo(front);
                    assertThat(along).as(what).isEqualTo(axis);
                }
            }
        }
    }

    @Test
    void every_wall_of_a_hall_and_a_manor_is_sheltered_by_an_overhanging_roof() {
        for (int grade = 1; grade <= 2; grade++) {
            for (long seed = 0; seed < 10; seed++) {
                for (int[] size : new int[][] {{15, 15}, {21, 17}, {29, 23}, {41, 41}}) {
                    var grid = plan(recipe(size[0], size[1], grade, 0, "spruce", seed)).grid();
                    var what = grade + " " + size[0] + "x" + size[1] + " seed " + seed + "\n" + grid.render();
                    for (var foot : Houses.cells(grid, Role.PLINTH)) {
                        if (grid.role(foot.x(), 1, foot.z()) == Role.CHIMNEY) {
                            continue;
                        }
                        for (var side : Facing.values()) {
                            int x = foot.x() + side.dx();
                            int z = foot.z() + side.dz();
                            if (grid.holds(x, 0, z) && grid.role(x, 0, z) != Role.GROUND && grid.role(x, 0, z) != Role.PAVING) {
                                continue;
                            }
                            boolean sheltered = false;
                            for (int y = 1; y < grid.height(); y++) {
                                sheltered |= grid.role(x, y, z).solid();
                            }
                            assertThat(sheltered).as("the foot of the wall at " + foot + " out to the " + side + " in " + what)
                                    .isTrue();
                        }
                    }
                }
            }
        }
    }

    @Test
    void a_hall_is_timber_under_a_cross_gabled_roof_with_a_chimney() {
        for (long seed = 0; seed < 12; seed++) {
            var plan = plan(recipe(21, 17, 1, 1, "oak", seed));
            var grid = plan.grid();
            var facings = new HashSet<Facing>();
            for (var step : Houses.cells(grid, Role.ROOF)) {
                facings.add(grid.facing(step.x(), step.y(), step.z()));
            }

            // Slopes facing all four ways: the hall's and the wing's that crosses it.
            assertThat(facings).hasSize(4);
            assertThat(has(grid, Role.CHIMNEY)).isTrue();
            assertThat(has(grid, Role.WALL)).isTrue();
            assertThat(has(grid, Role.GABLE)).isTrue();
            assertThat(has(grid, Role.WINDOW)).isTrue();
            assertThat(has(grid, Role.MASONRY)).isFalse();
            assertThat(has(grid, Role.GATE)).isFalse();
            // A balcony or a hood over the door.
            assertThat(has(grid, Role.LEDGE) || has(grid, Role.AWNING)).isTrue();
        }
    }

    @Test
    void a_wide_hall_often_has_dormers_on_its_roof() {
        int dormered = 0;
        for (long seed = 0; seed < 20; seed++) {
            var plan = plan(recipe(31, 21, 1, 0, "spruce", seed));
            var grid = plan.grid();
            // A dormer's window looks out to the front over the eaves below it (the attic's look out of the gable ends).
            var front = plan.front();
            boolean found = Houses.cells(grid, Role.WINDOW).stream().anyMatch(cell -> grid.facing(cell.x(), cell.y(),
                    cell.z()) == front && grid.role(cell.x() + front.dx(), cell.y() - 1, cell.z() + front.dz()) == Role.ROOF);
            dormered += found ? 1 : 0;
        }
        assertThat(dormered).isGreaterThan(5);
    }

    @Test
    void a_manor_stands_on_stone_with_a_jetty_and_a_tower_under_a_spire() {
        for (long seed = 0; seed < 12; seed++) {
            for (int[] size : new int[][] {{15, 15}, {19, 17}, {27, 23}}) {
                var grid = plan(recipe(size[0], size[1], 2, 1, "oak", seed)).grid();
                var what = size[0] + "x" + size[1] + " seed " + seed;

                assertThat(has(grid, Role.MASONRY)).as(what).isTrue();
                assertThat(has(grid, Role.BEAM)).as(what).isTrue();
                // Brackets under the jetties, a steep spire on the tower and a finial on it.
                assertThat(has(grid, Role.CORBEL)).as(what).isTrue();
                assertThat(has(grid, Role.SHINGLE)).as(what).isTrue();
                assertThat(has(grid, Role.PARAPET)).as(what).isTrue();
                // The tower stands well over the hall.
                int towerTop = Houses.cells(grid, Role.PARAPET).stream().mapToInt(Houses.Cell::y).max().orElseThrow();
                int ridge = Houses.cells(grid, Role.RIDGE).stream()
                        .filter(cell -> grid.role(cell.x(), cell.y() + 1, cell.z()) != Role.PARAPET)
                        .mapToInt(Houses.Cell::y).max().orElseThrow();
                assertThat(towerTop).as(what).isGreaterThan(ridge + 5);
            }
        }
    }

    @Test
    void a_manor_with_room_before_it_walls_its_forecourt_and_gates_it_on_the_axis() {
        int walled = 0;
        for (long seed = 0; seed < 10; seed++) {
            var plan = plan(recipe(25, 35, 2, 1, "oak", seed));
            var grid = plan.grid();
            if (has(grid, Role.GATE)) {
                walled++;
                var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
                boolean alongX = plan.front().dx() == 0;
                for (var gate : Houses.cells(grid, Role.GATE)) {
                    int off = alongX ? gate.x() - door.x() : gate.z() - door.z();
                    assertThat(Math.abs(off)).isLessThanOrEqualTo(2);
                    assertThat(grid.role(gate.x(), 2, gate.z()).matter()).isEqualTo(Role.Matter.OPEN);
                }
            }
        }
        assertThat(walled).isEqualTo(10);
    }

    @Test
    void a_castle_has_a_curtain_with_merlons_towers_on_corbels_and_a_gate_on_the_axis() {
        for (long seed = 0; seed < 8; seed++) {
            for (int[] size : new int[][] {{23, 23}, {29, 25}, {35, 35}}) {
                var plan = plan(recipe(size[0], size[1], 3, 2, "spruce_stone", seed));
                var grid = plan.grid();
                var what = size[0] + "x" + size[1] + " seed " + seed;
                var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
                var gates = Houses.cells(grid, Role.GATE);

                assertThat(gates).as(what).hasSizeBetween(2, 3);
                boolean alongX = plan.front().dx() == 0;
                for (var gate : gates) {
                    // In the outer face of the gatehouse, on the door's axis, at the edge of the lot.
                    assertThat(Math.abs(alongX ? gate.x() - door.x() : gate.z() - door.z())).as(what).isLessThanOrEqualTo(1);
                    int toEdge = switch (plan.front()) {
                        case NORTH -> gate.z();
                        case SOUTH -> size[1] - 1 - gate.z();
                        case WEST -> gate.x();
                        case EAST -> size[0] - 1 - gate.x();
                    };
                    assertThat(toEdge).as(what).isEqualTo(1);
                }
                assertThat(has(grid, Role.CORBEL)).as(what).isTrue();
                assertThat(has(grid, Role.MASONRY_STAIR)).as(what).isTrue();
                assertThat(has(grid, Role.PAVING)).as(what).isTrue();
                // Four spires on the corner towers and four on the keep's turrets, each with a finial.
                long finials = Houses.cells(grid, Role.PARAPET).stream()
                        .filter(cell -> grid.role(cell.x(), cell.y() - 1, cell.z()) == Role.RIDGE).count();
                assertThat(finials).as(what).isEqualTo(8);
                // Merlons stand along the curtain's walk, every other cell.
                int walk = HallGenerator.CURTAIN + 2;
                long merlons = Houses.cells(grid, Role.MASONRY).stream().filter(cell -> cell.y() == walk).count();
                assertThat(merlons).as(what).isGreaterThan(size[0] / 2);
            }
        }
    }

    @Test
    void a_hall_rings_its_bell_from_a_belfry_on_its_ridge() {
        for (long seed = 0; seed < 8; seed++) {
            var grid = plan(recipe(19, 15, 1, 0, "spruce", seed)).grid();
            var bells = Houses.cells(grid, Role.BELL);

            assertThat(bells).hasSize(1);
            var bell = bells.getFirst();
            assertThat(grid.role(bell.x(), bell.y() - 1, bell.z())).isEqualTo(Role.RIDGE);
            assertThat(grid.role(bell.x(), bell.y() + 5, bell.z())).isEqualTo(Role.PARAPET);
            // Its roof overhangs its posts by one all round.
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) == 2) {
                        assertThat(grid.role(bell.x() + dx, bell.y() + 2, bell.z() + dz)).isEqualTo(Role.ROOF);
                    }
                }
            }
        }
        assertThat(has(plan(recipe(19, 15, 1, 0, "sandstone", 1L)).grid(), Role.BELL)).isFalse();
    }

    @Test
    void a_large_castle_raises_timber_ranges_against_its_side_curtains() {
        // Of a castle, only the ranges are walled in timber as a hall is.
        assertThat(has(plan(recipe(41, 41, 3, 0, "oak", 1L)).grid(), Role.WALL)).isTrue();
        assertThat(has(plan(recipe(23, 23, 3, 0, "oak", 1L)).grid(), Role.WALL)).isFalse();
    }

    @Test
    void a_castle_in_the_desert_is_flat_roofed_behind_parapets() {
        var grid = plan(recipe(27, 27, 3, 1, "sandstone", 3L)).grid();

        assertThat(has(grid, Role.ROOF)).isFalse();
        assertThat(has(grid, Role.SHINGLE)).isFalse();
        assertThat(has(grid, Role.GATE)).isTrue();
        assertThat(has(grid, Role.MASONRY_SLAB)).isTrue();
    }

    @Test
    void beds_go_along_the_walls_of_the_hall_or_the_keep_and_too_many_are_given_up() {
        for (int grade = 1; grade <= 3; grade++) {
            var plan = plan(recipe(31, 31, grade, HallGenerator.MAX_BEDS, "oak", 5L));
            assertThat(plan.anchors(Anchor.Kind.BED)).hasSize(HallGenerator.MAX_BEDS);
            for (var bed : plan.anchors(Anchor.Kind.BED)) {
                int headX = bed.x() + bed.facing().dx();
                int headZ = bed.z() + bed.facing().dz();
                // Its head against a wall.
                assertThat(plan.grid().role(headX + bed.facing().dx(), 1, headZ + bed.facing().dz()).solid()).isTrue();
            }
        }
        assertThat(Structures.generate(recipe(11, 11, 1, HallGenerator.MAX_BEDS, "oak", 1L)))
                .isEqualTo(new Outcome.Inviable(Phase.INTERIOR, "no place for " + HallGenerator.MAX_BEDS + " beds"));
    }

    @Test
    void no_room_is_left_dark() {
        for (int grade = 1; grade <= 3; grade++) {
            var plan = plan(recipe(35, 29, grade, 0, "oak", 9L));
            var grid = plan.grid();
            var lights = Houses.cells(grid, Role.LIGHT);
            for (var floor : Houses.cells(grid, Role.FLOOR)) {
                if (grid.role(floor.x(), 1, floor.z()) != Role.CLEAR) {
                    continue;
                }
                int nearest = lights.stream()
                        .mapToInt(light -> Math.abs(light.x() - floor.x()) + Math.abs(light.z() - floor.z())).min()
                        .orElse(Integer.MAX_VALUE);
                assertThat(nearest).as("grade " + grade + " at " + floor).isLessThanOrEqualTo(HallGenerator.LIT + 1);
            }
        }
    }

    @Test
    void what_is_not_a_seat_of_this_version_or_does_not_fit_its_grade_is_given_up() {
        var generator = new HallGenerator();

        assertThat(generator.type()).isEqualTo("hall");
        assertThat(generator.version()).isEqualTo(HallGenerator.VERSION);
        assertThat(generator.minSize()).isEqualTo(HallGenerator.MIN_SIZE);
        assertThat(generator.maxSize()).isEqualTo(HallGenerator.MAX_SIZE);
        assertThat(Structures.generator("hall")).containsInstanceOf(HallGenerator.class);
        assertThat(generator.generate(new StructureRecipe("house", HallGenerator.VERSION, 15, 15, "oak", 1L)))
                .isInstanceOf(Outcome.Inviable.class);
        assertThat(generator.generate(new StructureRecipe("hall", HallGenerator.VERSION + 1, 15, 15, "oak", 1L)))
                .isInstanceOf(Outcome.Inviable.class);
        assertThat(generator.generate(recipe(15, 15, 1, 0, "marble", 1L))).isEqualTo(
                new Outcome.Inviable(Phase.PROGRAM, "no palette marble"));
        for (var asked : List.of(recipe(25, 25, 4, 0, "oak", 1L), recipe(25, 25, 1, HallGenerator.MAX_BEDS + 1, "oak", 1L))) {
            assertThat(generator.generate(asked)).isInstanceOfSatisfying(Outcome.Inviable.class,
                    inviable -> assertThat(inviable.phase()).isEqualTo(Phase.PROGRAM));
        }
        for (var asked : List.of(recipe(10, 20, 1, 0, "oak", 1L), recipe(20, 42, 1, 0, "oak", 1L),
                recipe(14, 30, 2, 0, "oak", 1L), recipe(30, 22, 3, 0, "oak", 1L))) {
            assertThat(generator.generate(asked)).as(asked.toString()).isInstanceOfSatisfying(Outcome.Inviable.class,
                    inviable -> assertThat(inviable.phase()).isEqualTo(Phase.MASSING));
        }
        for (int grade = 1; grade <= 3; grade++) {
            int side = HallGenerator.minSide(grade);
            assertThat(generator.generate(recipe(side, side, grade, 0, "oak", 1L))).isInstanceOf(Outcome.Built.class);
        }
    }

    @Test
    void a_recipe_reads_back_from_its_id_and_emits_priced_blocks_only() {
        var recipe = recipe(29, 25, 3, 2, "dark_oak_brick", 77L);

        assertThat(StructureRecipe.read(recipe.id())).contains(recipe);
        var emitted = Structures.emit(recipe.id()).orElseThrow();
        Set<String> blocks = new HashSet<>();
        emitted.blueprint().bill().keySet().forEach(id -> blocks.add(id.path()));
        assertThat(blocks).contains("stone_bricks", "dark_oak_stairs", "dark_oak_planks", "dark_oak_fence_gate",
                "lantern");
    }
}
