package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.Facing;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ChurchGeneratorTest {

    private static final List<AgentProfile> EVERYONE = List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER);
    private static final List<String> PALETTES = List.of("oak", "spruce_stone", "birch_brick", "sandstone", "dark_oak",
            "acacia_stone", "sandstone_brick", "cherry_brick", "jungle", "mangrove_stone");

    static StructureRecipe recipe(int width, int depth, int grade, String palette, long seed) {
        return new StructureRecipe(ChurchGenerator.TYPE, ChurchGenerator.VERSION, width, depth, grade, 0, palette, seed);
    }

    static StructurePlan plan(int width, int depth, int grade, String palette, long seed) {
        var outcome = Structures.generate(recipe(width, depth, grade, palette, seed));
        if (outcome instanceof Outcome.Built built) {
            return built.plan();
        }
        throw new AssertionError("no church " + width + "x" + depth + " grade " + grade + " seed " + seed + ": " + outcome);
    }

    /** The footprints tried at each grade: every span, short, middling and long naves. */
    /** Whether one walks through the cell: empty, or a rug underfoot. */
    private static boolean walked(Role role) {
        return role == Role.CLEAR || Furnishing.RUGS.contains(role);
    }

    private static List<int[]> footprints() {
        var found = new ArrayList<int[]>();
        for (int span = 7; span <= 11; span++) {
            for (int length : new int[] {11, 14, 17, 21}) {
                found.add(new int[] {span, length, 1});
            }
        }
        for (int span = 15; span <= 21; span++) {
            for (int length : new int[] {ChurchGenerator.Grade.PARISH.minLength(span - 1 + span % 2), 26, 33}) {
                found.add(new int[] {span, length, 2});
            }
        }
        for (int span = 21; span <= 27; span++) {
            for (int length : new int[] {ChurchGenerator.Grade.CATHEDRAL.minLength(span - 1 + span % 2), 41}) {
                found.add(new int[] {span, length, 3});
            }
        }
        return found;
    }

    @Test
    void every_grade_size_and_seed_gives_a_sound_church_of_that_size() {
        int tried = 0;
        for (var footprint : footprints()) {
            for (long seed = 0; seed < 3; seed++) {
                var palette = PALETTES.get(tried++ % PALETTES.size());
                for (boolean flipped : new boolean[] {false, true}) {
                    int width = flipped ? footprint[1] : footprint[0];
                    int depth = flipped ? footprint[0] : footprint[1];
                    var plan = plan(width, depth, footprint[2], palette, seed * 7_919 + width * 31L + depth);
                    var grid = plan.grid();
                    var what = width + "x" + depth + " grade " + footprint[2] + " " + palette + " seed " + seed;

                    assertThat(VoxelValidator.check(plan, EVERYONE)).as(what).isEmpty();
                    assertThat(grid.width()).as(what).isEqualTo(width);
                    assertThat(grid.depth()).as(what).isEqualTo(depth);
                    assertThat(plan.anchors(Anchor.Kind.ENTRANCE)).as(what).hasSize(1);
                    assertThat(Houses.cells(grid, Role.BELL)).as(what).hasSize(footprint[2] == 3 ? 2 : 1);
                    assertThat(Houses.cells(grid, Role.BED_FOOT)).as(what).isEmpty();
                    assertThat(Houses.cells(grid, Role.STAINED).size()).as(what).isGreaterThanOrEqualTo(6 * footprint[2]);
                    // The nave runs along the lot's longer side, so the door is in a gable end across it.
                    var front = plan.front();
                    if (width != depth) {
                        assertThat(width > depth ? front.dz() : front.dx()).as(what).isZero();
                    }
                }
            }
        }
    }

    @Test
    void the_same_recipe_gives_the_same_church() {
        for (int grade = 1; grade <= ChurchGenerator.MAX_GRADE; grade++) {
            var recipe = recipe(27, 41, grade, "oak_stone", 42L);

            var once = Structures.emit(recipe).orElseThrow();
            var again = Structures.emit(recipe).orElseThrow();

            assertThat(again.blueprint()).isEqualTo(once.blueprint());
            assertThat(again.states()).isEqualTo(once.states());
            assertThat(plan(27, 41, grade, "oak_stone", 42L).grid()).isEqualTo(plan(27, 41, grade, "oak_stone", 42L).grid());
        }
    }

    @Test
    void the_door_opens_onto_the_land_and_an_aisle_runs_clear_from_it_to_the_sanctuary_and_the_altar() {
        for (var footprint : List.of(new int[] {7, 11, 1}, new int[] {9, 17, 1}, new int[] {11, 21, 1}, new int[] {15, 19, 2},
                new int[] {21, 33, 2}, new int[] {21, 29, 3}, new int[] {27, 41, 3})) {
            for (long seed = 0; seed < 6; seed++) {
                var plan = plan(footprint[0], footprint[1], footprint[2], "spruce", seed);
                var grid = plan.grid();
                var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
                var front = plan.front();
                var in = front.rotated(2);
                var what = footprint[0] + "x" + footprint[1] + " grade " + footprint[2] + " seed " + seed + "\n" + grid.render();

                assertThat(grid.role(door.x(), 1, door.z())).as(what).isEqualTo(Role.DOOR_LOWER);
                assertThat(grid.facing(door.x(), 1, door.z())).as(what).isEqualTo(in);
                assertThat(List.of(grid.role(door.x() + front.dx(), 1, door.z() + front.dz()),
                        grid.role(door.x() + front.dx(), 2, door.z() + front.dz())))
                        .as(what).allMatch(role -> role.matter() == Role.Matter.OPEN);
                int x = door.x() + in.dx();
                int z = door.z() + in.dz();
                int clear = 0;
                var runner = new ArrayList<Houses.Cell>();
                // Nothing stands in the aisle; the runner lies along it and is walked over.
                while (walked(grid.role(x, 1, z)) && grid.role(x, 2, z) == Role.CLEAR) {
                    assertThat(grid.role(x, 0, z)).as(what).isEqualTo(Role.FLOOR);
                    if (grid.role(x, 1, z) != Role.CLEAR) {
                        runner.add(new Houses.Cell(x, 1, z));
                    }
                    clear++;
                    x += in.dx();
                    z += in.dz();
                }
                // The runner is the church's only rug, and all of it is in the aisle.
                assertThat(runner).as(what).hasSizeGreaterThanOrEqualTo(2);
                assertThat(Furnishing.RUGS.stream().flatMap(rug -> Houses.cells(grid, rug).stream())).as(what)
                        .containsExactlyInAnyOrderElementsOf(runner);
                // The aisle ends at the sanctuary's step, which leads on to the altar.
                assertThat(clear).as(what).isGreaterThanOrEqualTo(footprint[1] / 3);
                assertThat(grid.role(x, 1, z)).as(what).isEqualTo(Role.MASONRY_SLAB);
                while (grid.role(x, 1, z) == Role.MASONRY_SLAB) {
                    x += in.dx();
                    z += in.dz();
                }
                assertThat(grid.role(x, 1, z)).as(what).isEqualTo(Role.DRESSED);
                assertThat(Houses.cells(grid, Role.STEP)).as(what).isNotEmpty()
                        .allMatch(pew -> grid.facing(pew.x(), pew.y(), pew.z()) == front);
            }
        }
    }

    @Test
    void every_light_is_a_lantern_standing_on_something() {
        for (int grade = 1; grade <= ChurchGenerator.MAX_GRADE; grade++) {
            var plan = plan(27, 41, grade, "oak", 5L);
            var grid = plan.grid();
            var lights = plan.anchors(Anchor.Kind.LIGHT);

            assertThat(lights).hasSizeGreaterThanOrEqualTo(3);
            assertThat(lights).hasSameSizeAs(Houses.cells(grid, Role.LANTERN));
            for (var light : lights) {
                assertThat(grid.role(light.x(), light.y(), light.z())).isEqualTo(Role.LANTERN);
                assertThat(grid.role(light.x(), light.y() - 1, light.z()).solid()).isTrue();
            }
        }
    }

    @Test
    void the_roof_overhangs_the_walls_on_every_side() {
        for (var footprint : List.of(new int[] {7, 11, 1}, new int[] {11, 19, 1}, new int[] {15, 21, 2}, new int[] {21, 29, 3},
                new int[] {27, 41, 3})) {
            for (long seed = 0; seed < 4; seed++) {
                var grid = plan(footprint[0], footprint[1], footprint[2], "oak_stone", seed).grid();
                var roofs = new ArrayList<Houses.Cell>();
                for (var role : List.of(Role.ROOF, Role.MASONRY_STAIR)) {
                    roofs.addAll(Houses.cells(grid, role));
                }
                var hanging = roofs.stream().filter(cell -> !grid.role(cell.x(), cell.y() - 1, cell.z()).solid()
                        && grid.role(cell.x(), 1, cell.z()).matter() == Role.Matter.OPEN).toList();
                var what = footprint[0] + "x" + footprint[1] + " grade " + footprint[2] + " seed " + seed;

                // The walls keep off the lot's edges; the roof reaches them, over the open air.
                assertThat(hanging).as(what).anyMatch(cell -> cell.x() == 0);
                assertThat(hanging).as(what).anyMatch(cell -> cell.x() == grid.width() - 1);
                assertThat(hanging).as(what).anyMatch(cell -> cell.z() == 0);
                assertThat(hanging).as(what).anyMatch(cell -> cell.z() == grid.depth() - 1);
                for (int z = 0; z < grid.depth(); z++) {
                    for (int x : new int[] {0, grid.width() - 1}) {
                        assertThat(grid.role(x, 1, z)).as(what).isNotIn(Role.WALL, Role.DOOR_LOWER, Role.STAINED);
                    }
                }
            }
        }
    }

    @Test
    void a_chapel_has_a_bell_cote_on_its_front_gable_and_no_tower() {
        for (long seed = 0; seed < 10; seed++) {
            var plan = plan(9, 15, 1, "oak", seed);
            var grid = plan.grid();
            var bell = Houses.cells(grid, Role.BELL).getFirst();
            var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();

            assertThat(bell.x()).isEqualTo(door.x());
            assertThat(bell.z()).isEqualTo(door.z());
            assertThat(grid.role(bell.x(), bell.y() - 1, bell.z())).isEqualTo(Role.RIDGE);
            // Over it a little gable with a cross.
            assertThat(grid.role(bell.x(), bell.y() + 4, bell.z())).isEqualTo(Role.PARAPET);
            assertThat(grid.role(bell.x(), bell.y() + 5, bell.z())).isEqualTo(Role.PARAPET);
            // A porch before the door, on two posts.
            assertThat(Houses.cells(grid, Role.PARAPET).stream().filter(cell -> cell.y() <= 3)).hasSize(6);
        }
    }

    @Test
    void a_parish_church_has_its_bell_in_a_tower_over_its_roofs_and_aisles_lower_than_its_nave() {
        for (long seed = 0; seed < 8; seed++) {
            var plan = plan(17, 25, 2, "spruce", seed);
            var grid = plan.grid();
            var bell = Houses.cells(grid, Role.BELL).getFirst();
            var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
            int ridge = Houses.cells(grid, Role.RIDGE).stream()
                    .filter(cell -> Math.abs(cell.z() - door.z()) > 8).mapToInt(Houses.Cell::y).max().orElseThrow();

            assertThat(bell.y()).isGreaterThan(ridge);
            // The tower stands over the door; the bell has floor under it and open air beside it.
            assertThat(bell.x()).isEqualTo(door.x());
            assertThat(Math.abs(bell.z() - door.z())).isLessThanOrEqualTo(3);
            assertThat(grid.role(bell.x(), bell.y() - 1, bell.z()).solid()).isTrue();
            assertThat(grid.height()).isGreaterThan(ridge + 10);
            // Aisles: at the side walls the roof is low; the nave's walls rise over it with their own windows.
            int sideRoof = Houses.cells(grid, Role.ROOF).stream().filter(cell -> cell.x() == 1)
                    .mapToInt(Houses.Cell::y).max().orElseThrow();
            assertThat(sideRoof).isLessThan(ridge - 8);
            assertThat(Houses.cells(grid, Role.STAINED).stream().filter(cell -> cell.y() > sideRoof)).isNotEmpty();
            assertThat(Houses.cells(grid, Role.MASONRY_STAIR)).isNotEmpty();
        }
    }

    @Test
    void a_cathedral_is_a_cross_with_twin_towers_and_flying_buttresses() {
        for (long seed = 0; seed < 6; seed++) {
            var plan = plan(23, 35, 3, "oak_brick", seed);
            var grid = plan.grid();
            var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
            var bells = Houses.cells(grid, Role.BELL);

            // Twin towers either side of the door, each with its bell.
            assertThat(bells).hasSize(2);
            assertThat(bells).allMatch(bell -> Math.abs(bell.z() - door.z()) <= 4);
            assertThat(bells.get(0).x() + bells.get(1).x()).isEqualTo(2 * door.x());
            // The transepts reach out past the aisles: high walls near the lot's sides, on a few rows only.
            int high = 13;
            var arms = new ArrayList<Integer>();
            for (int z = 0; z < grid.depth(); z++) {
                if (grid.role(1, high, z).solid() && grid.role(grid.width() - 2, high, z).solid()) {
                    arms.add(z);
                }
            }
            assertThat(arms).hasSizeBetween(5, 15);
            // Flying buttresses: corbels under sloping stone, pinnacles on their piers.
            assertThat(Houses.cells(grid, Role.CORBEL).size()).isGreaterThan(8);
            assertThat(Houses.cells(grid, Role.PARAPET).size()).isGreaterThan(8);
            // Three doors in the portal.
            assertThat(Houses.cells(grid, Role.DOOR_LOWER)).hasSize(3);
        }
    }

    @Test
    void a_lot_larger_than_the_grade_keeps_the_church_in_its_middle_and_a_path_to_its_door() {
        var plan = plan(21, 33, 1, "oak", 3L);
        var grid = plan.grid();
        var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
        var front = plan.front();

        assertThat(grid.width()).isEqualTo(21);
        assertThat(grid.depth()).isEqualTo(33);
        assertThat(door.x()).isEqualTo(10);
        for (int z = door.z() + front.dz(); z >= 0 && z < grid.depth(); z += front.dz()) {
            assertThat(grid.role(door.x(), 0, z)).isEqualTo(Role.PAVING);
        }
        assertThat(grid.role(0, 0, 0)).isEqualTo(Role.GROUND);
        assertThat(grid.role(0, 1, door.z())).isEqualTo(Role.OUTSIDE);
    }

    @Test
    void a_church_grown_on_its_lot_keeps_its_door_on_the_same_side() {
        for (long seed = 0; seed < 10; seed++) {
            var fronts = new ArrayList<Facing>();
            for (int grade = 1; grade <= ChurchGenerator.MAX_GRADE; grade++) {
                fronts.add(plan(27, 41, grade, "oak", seed).front());
            }
            assertThat(fronts).as("seed " + seed).containsOnly(fronts.getFirst());
        }
    }

    @Test
    void an_even_span_leaves_its_last_column_to_the_land() {
        var grid = plan(10, 15, 1, "oak", 1L).grid();

        for (int z = 0; z < grid.depth(); z++) {
            assertThat(grid.role(9, 0, z)).isEqualTo(Role.GROUND);
            for (int y = 1; y < grid.height(); y++) {
                assertThat(grid.role(9, y, z)).isEqualTo(Role.OUTSIDE);
            }
        }
    }

    @Test
    void what_a_church_cannot_be_is_inviable() {
        var generator = new ChurchGenerator();
        assertThat(generator.type()).isEqualTo("church");
        assertThat(generator.version()).isEqualTo(ChurchGenerator.VERSION);
        assertThat(generator.minSize()).isEqualTo(ChurchGenerator.MIN_SIZE);
        assertThat(generator.maxSize()).isEqualTo(ChurchGenerator.MAX_SIZE);

        var wrong = List.of(
                new StructureRecipe("house", ChurchGenerator.VERSION, 9, 15, 1, 0, "oak", 1L),
                new StructureRecipe("church", ChurchGenerator.VERSION + 1, 9, 15, 1, 0, "oak", 1L),
                new StructureRecipe("church", ChurchGenerator.VERSION, 9, 15, 1, 0, "marble", 1L),
                new StructureRecipe("church", ChurchGenerator.VERSION, 9, 15, 4, 0, "oak", 1L),
                new StructureRecipe("church", ChurchGenerator.VERSION, 9, 15, 1, 1, "oak", 1L));
        for (var recipe : wrong) {
            assertThat(generator.generate(recipe)).as(recipe.toString())
                    .isInstanceOfSatisfying(Outcome.Inviable.class, inviable -> assertThat(inviable.phase()).isEqualTo(Phase.PROGRAM));
        }
        var tooSmall = List.of(recipe(6, 15, 1, "oak", 1L), recipe(9, 10, 1, "oak", 1L), recipe(14, 30, 2, "oak", 1L),
                recipe(17, 18, 2, "oak", 1L), recipe(20, 41, 3, "oak", 1L),
                recipe(27, 33, 3, "oak", 1L), recipe(27, 42, 3, "oak", 1L));
        for (var recipe : tooSmall) {
            assertThat(generator.generate(recipe)).as(recipe.toString())
                    .isInstanceOfSatisfying(Outcome.Inviable.class, inviable -> assertThat(inviable.phase()).isEqualTo(Phase.MASSING));
        }
    }

    @Test
    void its_blueprint_is_raised_by_its_id() {
        var recipe = recipe(15, 21, 2, "oak_stone", 9L);
        var emitted = Structures.emit(recipe.id()).orElseThrow();

        assertThat(Structures.generator("church")).containsInstanceOf(ChurchGenerator.class);
        assertThat(emitted.blueprint().bill()).containsKeys(ResourceId.parse("minecraft:bell"),
                ResourceId.parse("minecraft:white_stained_glass_pane"), ResourceId.parse("minecraft:stone_bricks"));
    }

    @Test
    void bays_split_a_wall_evenly_and_windows_stand_between_their_buttresses() {
        assertThat(ChurchGenerator.bays(2, 10)).containsExactly(2, 6, 10);
        assertThat(ChurchGenerator.bays(0, 2)).containsExactly(0, 2);
        assertThat(ChurchGenerator.bays(5, 12)).containsExactly(5, 9, 12);
        assertThat(ChurchGenerator.windows(List.of(2, 6, 10))).containsExactly(4, 8);
        assertThat(ChurchGenerator.windows(List.of(5, 9, 12))).containsExactly(7, 10, 11);
        assertThat(ChurchGenerator.windows(List.of(0, 1, 6))).containsExactly(3, 4);
    }
}
