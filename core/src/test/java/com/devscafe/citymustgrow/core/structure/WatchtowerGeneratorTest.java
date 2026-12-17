package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class WatchtowerGeneratorTest {

    private static final List<AgentProfile> EVERYONE = List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER);
    private static final List<String> PALETTES = List.of("oak", "spruce_stone", "birch_brick", "dark_oak", "sandstone",
            "acacia_stone");
    private static final int SEEDS = 4;

    private static StructureRecipe recipe(int width, int depth, int floors, String palette, long seed) {
        return new StructureRecipe(WatchtowerGenerator.TYPE, WatchtowerGenerator.VERSION, width, depth, floors, 0, palette,
                seed);
    }

    private static StructurePlan plan(int width, int depth, int floors, String palette, long seed) {
        var outcome = Structures.generate(recipe(width, depth, floors, palette, seed));
        if (outcome instanceof Outcome.Built built) {
            return built.plan();
        }
        throw new AssertionError("no watchtower " + width + "x" + depth + " " + floors + "f " + palette + " seed " + seed
                + ": " + outcome);
    }

    private static List<Houses.Cell> cells(Grid grid, Role role) {
        return Houses.cells(grid, role);
    }

    /** The lowest and highest x and z of the cells of these roles, above the ground layer. */
    private static int[] extent(Grid grid, Role... roles) {
        int[] box = {Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE};
        for (var role : roles) {
            for (var cell : cells(grid, role)) {
                if (cell.y() == 0) {
                    continue;
                }
                box[0] = Math.min(box[0], cell.x());
                box[1] = Math.max(box[1], cell.x());
                box[2] = Math.min(box[2], cell.z());
                box[3] = Math.max(box[3], cell.z());
            }
        }
        return box;
    }

    @Test
    void every_size_floor_palette_and_seed_gives_a_sound_tower_of_that_size() {
        for (int width = WatchtowerGenerator.MIN_SIZE; width <= WatchtowerGenerator.MAX_SIZE; width++) {
            for (int depth = WatchtowerGenerator.MIN_SIZE; depth <= WatchtowerGenerator.MAX_SIZE; depth++) {
                for (int floors = 1; floors <= WatchtowerGenerator.MAX_FLOORS; floors++) {
                    for (var palette : PALETTES) {
                        for (long seed = 0; seed < SEEDS; seed++) {
                            var plan = plan(width, depth, floors, palette, seed * 7_919 + width * 31L + depth);
                            var grid = plan.grid();
                            var what = width + "x" + depth + " " + floors + "f " + palette + " seed " + seed;

                            assertThat(VoxelValidator.check(plan, EVERYONE)).as(what).isEmpty();
                            assertThat(grid.width()).as(what).isEqualTo(width);
                            assertThat(grid.depth()).as(what).isEqualTo(depth);
                            assertThat(cells(grid, Role.DOOR_LOWER)).as(what).hasSize(1);
                            assertThat(cells(grid, Role.DOOR_UPPER)).as(what).hasSize(1);
                            assertThat(cells(grid, Role.HATCH)).as(what).hasSize(3);
                            assertThat(plan.anchors(Anchor.Kind.ENTRANCE)).as(what).hasSize(1);
                            assertThat(plan.anchors(Anchor.Kind.LOOKOUT)).as(what).hasSize(1);
                            assertThat(plan.anchors(Anchor.Kind.BED)).as(what).isEmpty();
                        }
                    }
                }
            }
        }
    }

    @Test
    void the_same_recipe_gives_the_same_tower() {
        var recipe = recipe(9, 10, 2, "spruce", 42L);

        var once = Structures.emit(recipe).orElseThrow();
        var again = Structures.emit(recipe).orElseThrow();

        assertThat(again.blueprint()).isEqualTo(once.blueprint());
        assertThat(again.states()).isEqualTo(once.states());
        assertThat(plan(9, 10, 2, "spruce", 42L).grid()).isEqualTo(plan(9, 10, 2, "spruce", 42L).grid());
        assertThat(plan(9, 10, 2, "spruce", 42L).grid()).isNotEqualTo(plan(9, 10, 2, "spruce", 43L).grid());
    }

    @Test
    void a_tower_stands_some_three_times_its_side_and_rises_with_its_floors() {
        for (int size = WatchtowerGenerator.MIN_SIZE; size <= WatchtowerGenerator.MAX_SIZE; size++) {
            int side = size % 2 == 1 ? size : size - 1;
            for (long seed = 0; seed < 20; seed++) {
                int previous = 0;
                for (int floors = 1; floors <= WatchtowerGenerator.MAX_FLOORS; floors++) {
                    int height = plan(size, size, floors, "oak", seed).grid().height();

                    assertThat(height).as(size + " " + floors + "f seed " + seed)
                            .isBetween((int) (2.5 * side), 4 * side).isGreaterThan(previous);
                    previous = height;
                }
            }
        }
    }

    @Test
    void the_tower_is_square_odd_and_in_the_middle_of_its_lot() {
        for (int width = WatchtowerGenerator.MIN_SIZE; width <= WatchtowerGenerator.MAX_SIZE; width++) {
            for (int depth = WatchtowerGenerator.MIN_SIZE; depth <= WatchtowerGenerator.MAX_SIZE; depth++) {
                var grid = plan(width, depth, 2, "oak", width * 13L + depth).grid();
                var box = extent(grid, Role.ROOF, Role.RIDGE);
                int side = Math.min(width, depth) % 2 == 1 ? Math.min(width, depth) : Math.min(width, depth) - 1;

                assertThat(box[1] - box[0] + 1).isEqualTo(side);
                assertThat(box[3] - box[2] + 1).isEqualTo(side);
                assertThat(box[0]).isEqualTo((width - side) / 2);
                assertThat(box[2]).isEqualTo((depth - side) / 2);
            }
        }
    }

    @Test
    void the_roof_overhangs_the_lookouts_posts_and_ends_in_a_finial() {
        for (int size = WatchtowerGenerator.MIN_SIZE; size <= WatchtowerGenerator.MAX_SIZE; size += 2) {
            for (long seed = 0; seed < 10; seed++) {
                var plan = plan(size, size, 1 + (int) (seed % 3), "spruce", seed);
                var grid = plan.grid();
                int lookout = plan.anchors(Anchor.Kind.LOOKOUT).getFirst().y() - 1;
                int eaves = cells(grid, Role.ROOF).stream().mapToInt(Houses.Cell::y).min().orElseThrow();
                var roof = extent(grid, Role.ROOF);
                var what = size + " seed " + seed;

                assertThat(eaves).as(what).isEqualTo(lookout + WatchtowerGenerator.OPEN + 1);
                // Every post of the lookout stands one in from the eaves, all round.
                var posts = cells(grid, Role.POST).stream().filter(cell -> cell.y() > lookout && cell.y() < eaves).toList();
                assertThat(posts).as(what).hasSizeGreaterThanOrEqualTo(4).allSatisfy(post -> {
                    assertThat(post.x()).isBetween(roof[0] + 1, roof[1] - 1);
                    assertThat(post.z()).isBetween(roof[2] + 1, roof[3] - 1);
                });
                // The eaves run round the whole edge, a step facing in at each cell.
                for (int x = roof[0]; x <= roof[1]; x++) {
                    assertThat(grid.role(x, eaves, roof[2])).as(what).isEqualTo(Role.ROOF);
                    assertThat(grid.role(x, eaves, roof[3])).as(what).isEqualTo(Role.ROOF);
                }
                assertThat(grid.facing((roof[0] + roof[1]) / 2, eaves, roof[2])).as(what).isEqualTo(Facing.SOUTH);
                assertThat(grid.facing((roof[0] + roof[1]) / 2, eaves, roof[3])).as(what).isEqualTo(Facing.NORTH);
                // The rail runs round the gallery under the eaves, a lantern on each of its corners.
                assertThat(cells(grid, Role.RAIL)).as(what).hasSize(4 * (size - 1))
                        .allMatch(rail -> rail.y() == lookout + 1);
                int centre = (roof[0] + roof[1]) / 2;
                assertThat(grid.role(centre, grid.height() - 3, (roof[2] + roof[3]) / 2)).isEqualTo(Role.RIDGE);
                assertThat(grid.role(centre, grid.height() - 2, (roof[2] + roof[3]) / 2)).isEqualTo(Role.POST);
                assertThat(grid.role(centre, grid.height() - 1, (roof[2] + roof[3]) / 2)).isEqualTo(Role.LANTERN);
            }
        }
    }

    @Test
    void the_gallery_juts_out_on_corbels_and_a_wide_tower_jetties_its_first_stage_over_the_shaft() {
        for (int size = WatchtowerGenerator.MIN_SIZE; size <= WatchtowerGenerator.MAX_SIZE; size += 2) {
            for (int floors = 1; floors <= WatchtowerGenerator.MAX_FLOORS; floors++) {
                var plan = plan(size, size, floors, "oak", 5L);
                var grid = plan.grid();
                int lookout = plan.anchors(Anchor.Kind.LOOKOUT).getFirst().y() - 1;
                var foot = extent(grid, Role.MASONRY_STAIR);
                var what = size + " " + floors + "f\n" + grid.render();

                // The shaft above its foot stands in from the lookout's edge.
                var upper = cells(grid, Role.MASONRY).stream().filter(cell -> cell.y() > 3).toList();
                int shaftWest = upper.stream().mapToInt(Houses.Cell::x).min().orElseThrow();
                assertThat(shaftWest).as(what).isEqualTo(size >= WatchtowerGenerator.JETTY_FROM ? 2 : 1);
                assertThat(foot[0]).as("the foot is wider " + what).isLessThan(shaftWest);
                var corbels = cells(grid, Role.CORBEL);
                assertThat(corbels).as(what).anyMatch(corbel -> corbel.y() == lookout - 1 && corbel.x() == 0);
                assertThat(cells(grid, Role.LEDGE)).as(what).hasSize(4 * (size - 1)).allMatch(ledge -> ledge.y() == lookout);
                if (floors > 1) {
                    var stage = extent(grid, Role.GABLE);
                    int stageWest = cells(grid, Role.GABLE).stream().filter(cell -> cell.y() < lookout)
                            .mapToInt(Houses.Cell::x).min().orElseThrow();
                    assertThat(stageWest).as(what).isEqualTo(1);
                    assertThat(stage[0]).as(what).isLessThanOrEqualTo(shaftWest);
                    assertThat(cells(grid, Role.SHUTTER)).as(what).hasSize(8 * (floors - 1));
                    assertThat(cells(grid, Role.WINDOW).stream().filter(cell -> cell.y() > 3)).as(what).isNotEmpty();
                    if (size >= WatchtowerGenerator.JETTY_FROM) {
                        assertThat(stageWest).as("jettied " + what).isLessThan(shaftWest);
                        assertThat(corbels).as(what).anyMatch(corbel -> corbel.x() == 1 && corbel.y() < lookout - 2);
                    }
                }
            }
        }
    }

    @Test
    void a_stair_winds_from_the_door_up_to_a_hatch_in_the_lookouts_floor() {
        for (int size = WatchtowerGenerator.MIN_SIZE; size <= WatchtowerGenerator.MAX_SIZE; size += 2) {
            for (long seed = 0; seed < 8; seed++) {
                var plan = plan(size, size, 1 + (int) (seed % 3), "oak_stone", seed);
                var grid = plan.grid();
                var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
                int lookout = plan.anchors(Anchor.Kind.LOOKOUT).getFirst().y() - 1;
                var steps = cells(grid, Role.STEP);
                var what = size + " seed " + seed;

                assertThat(steps).as(what).hasSize(lookout - 1);
                assertThat(steps.stream().mapToInt(Houses.Cell::y).distinct().count()).as(what).isEqualTo(lookout - 1);
                assertThat(cells(grid, Role.HATCH)).as(what).allMatch(hatch -> hatch.y() == lookout);
                // The first step is beside the cell inside the door.
                int insideX = door.x() - door.facing().dx();
                int insideZ = door.z() - door.facing().dz();
                var first = steps.stream().filter(step -> step.y() == 1).findFirst().orElseThrow();
                assertThat(Math.abs(first.x() - insideX) + Math.abs(first.z() - insideZ)).as(what).isEqualTo(1);
                assertThat(grid.role(insideX, 1, insideZ)).as(what).isEqualTo(Role.CLEAR);
                // Out of the door is a paved way to the edge of the lot.
                assertThat(grid.role(door.x() + door.facing().dx(), 0, door.z() + door.facing().dz())).as(what)
                        .isEqualTo(Role.PAVING);
            }
        }
    }

    @Test
    void the_shaft_has_quoins_slits_and_a_framed_door_and_the_foot_a_lantern_either_side_of_it() {
        var plan = plan(9, 9, 2, "spruce_stone", 3L);
        var grid = plan.grid();
        var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
        var along = door.facing().rotated(1);

        assertThat(grid.role(door.x(), 3, door.z())).isEqualTo(Role.DRESSED);
        assertThat(grid.role(door.x() + along.dx(), 1, door.z() + along.dz())).isEqualTo(Role.DRESSED);
        assertThat(grid.role(door.x() - along.dx(), 2, door.z() - along.dz())).isEqualTo(Role.DRESSED);
        int outX = door.x() + door.facing().dx();
        int outZ = door.z() + door.facing().dz();
        assertThat(grid.role(outX + along.dx(), 2, outZ + along.dz())).isEqualTo(Role.LANTERN);
        assertThat(grid.role(outX - along.dx(), 2, outZ - along.dz())).isEqualTo(Role.LANTERN);
        // The corners of the shaft are dressed all the way up; the long walls are mostly rough.
        for (int y = 3; y < 10; y++) {
            assertThat(grid.role(2, y, 2)).isEqualTo(Role.DRESSED);
        }
        assertThat(cells(grid, Role.MASONRY).size()).isGreaterThan(cells(grid, Role.DRESSED).size());
        // A wider shaft has long-and-short quoins: beside a corner, one face's stone is dressed at a level, the other's at the next.
        var wide = plan(11, 11, 1, "spruce_stone", 3L).grid();
        for (int y = 3; y < 12; y++) {
            assertThat(wide.role(3, y, 2) == Role.DRESSED).as("level " + y).isNotEqualTo(wide.role(2, y, 3) == Role.DRESSED);
        }
        assertThat(cells(grid, Role.WINDOW).stream().filter(cell -> cell.y() < 12)).hasSizeGreaterThanOrEqualTo(4);
        assertThat(cells(grid, Role.MASONRY_STAIR)).isNotEmpty();
    }

    @Test
    void a_palette_that_builds_flat_crowns_the_tower_with_merlons_instead_of_a_roof() {
        for (int floors = 1; floors <= WatchtowerGenerator.MAX_FLOORS; floors++) {
            var plan = plan(9, 9, floors, "sandstone", 11L);
            var grid = plan.grid();
            int lookout = plan.anchors(Anchor.Kind.LOOKOUT).getFirst().y() - 1;

            assertThat(cells(grid, Role.ROOF)).isEmpty();
            assertThat(cells(grid, Role.RAIL)).isEmpty();
            assertThat(cells(grid, Role.PARAPET).stream().filter(cell -> cell.y() == lookout + 1)).hasSize(32);
            assertThat(cells(grid, Role.PARAPET).stream().filter(cell -> cell.y() == lookout + 2)).hasSize(16);
            assertThat(cells(grid, Role.LANTERN).stream().filter(cell -> cell.y() == lookout + 3)).hasSize(4);
        }
    }

    @Test
    void a_tower_grown_by_a_floor_keeps_its_foot_and_its_door() {
        for (int size = WatchtowerGenerator.MIN_SIZE; size <= WatchtowerGenerator.MAX_SIZE; size++) {
            for (long seed = 0; seed < 10; seed++) {
                var low = plan(size, size, 1, "oak", seed);
                var high = plan(size, size, 3, "oak", seed);

                assertThat(high.anchors(Anchor.Kind.ENTRANCE)).isEqualTo(low.anchors(Anchor.Kind.ENTRANCE));
                for (int y = 0; y <= 2; y++) {
                    for (int z = 0; z < size; z++) {
                        for (int x = 0; x < size; x++) {
                            assertThat(high.grid().role(x, y, z)).isEqualTo(low.grid().role(x, y, z));
                        }
                    }
                }
            }
        }
    }

    @Test
    void every_door_side_and_both_ways_round_the_stair_come_up() {
        var fronts = new ArrayList<Facing>();
        var firstSteps = new ArrayList<Facing>();
        for (long seed = 0; seed < 40; seed++) {
            var plan = plan(9, 9, 1, "oak", seed);
            fronts.add(plan.front());
            var first = cells(plan.grid(), Role.STEP).stream().filter(step -> step.y() == 1).findFirst().orElseThrow();
            var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
            // Seen from inside the door, the first step is to the left or to the right.
            var right = door.facing().rotated(1);
            int across = (first.x() - door.x()) * right.dx() + (first.z() - door.z()) * right.dz();
            firstSteps.add(across > 0 ? right : right.rotated(2));
        }

        assertThat(fronts).containsAll(List.of(Facing.values()));
        assertThat(firstSteps.stream().distinct().count()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void the_checks_find_a_lookout_no_one_can_reach_and_a_hatch_left_open() {
        var plan = plan(7, 7, 1, "oak", 1L);
        var hatches = cells(plan.grid(), Role.HATCH);
        var shut = plan.grid().copy();
        var open = plan.grid().copy();
        for (var hatch : hatches) {
            shut.set(hatch.x(), hatch.y(), hatch.z(), Role.FLOOR);
            open.set(hatch.x(), hatch.y(), hatch.z(), Role.CLEAR);
        }

        assertThat(VoxelValidator.check(plan.with(shut), EVERYONE)).extracting(Flaw::kind).contains(Flaw.Kind.NO_PATH);
        assertThat(VoxelValidator.check(plan.with(open), EVERYONE)).extracting(Flaw::kind).contains(Flaw.Kind.LEAK);
        // A hatch hangs from the floor round it: alone in the air it does not hold.
        var hanging = plan.grid().copy();
        var hatch = hatches.getFirst();
        for (var side : Facing.values()) {
            hanging.set(hatch.x() + side.dx(), hatch.y(), hatch.z() + side.dz(), Role.CLEAR);
        }
        assertThat(VoxelValidator.check(plan.with(hanging), EVERYONE)).extracting(Flaw::kind)
                .contains(Flaw.Kind.UNSUPPORTED);
    }

    @Test
    void the_hatch_is_a_shut_trapdoor_of_the_palettes_wood() {
        var oak = Palettes.find("oak").orElseThrow();
        var desert = Palettes.find("sandstone").orElseThrow();

        assertThat(oak.state(Role.HATCH, Facing.EAST)).isEqualTo("minecraft:oak_trapdoor[facing=east,half=top,open=false]");
        assertThat(desert.block(Role.HATCH).path()).isEqualTo("jungle_trapdoor");
        assertThat(Role.HATCH.matter()).isEqualTo(Role.Matter.DOOR);
    }

    @Test
    void what_is_not_a_watchtower_is_not_drawn() {
        var generator = new WatchtowerGenerator();

        assertThat(generator.type()).isEqualTo("watchtower");
        assertThat(Structures.generator("watchtower")).containsInstanceOf(WatchtowerGenerator.class);
        assertThat(generator.minSize()).isEqualTo(7);
        assertThat(generator.maxSize()).isEqualTo(11);
        assertThat(generator.generate(new StructureRecipe("house", 1, 9, 9, "oak", 1L)))
                .isInstanceOfSatisfying(Outcome.Inviable.class, no -> assertThat(no.phase()).isEqualTo(Phase.PROGRAM));
        assertThat(generator.generate(new StructureRecipe("watchtower", WatchtowerGenerator.VERSION + 1, 9, 9, "oak", 1L)))
                .isInstanceOfSatisfying(Outcome.Inviable.class, no -> assertThat(no.phase()).isEqualTo(Phase.PROGRAM));
        assertThat(generator.generate(recipe(9, 9, 1, "marble", 1L)))
                .isInstanceOfSatisfying(Outcome.Inviable.class, no -> assertThat(no.phase()).isEqualTo(Phase.PROGRAM));
        assertThat(generator.generate(recipe(9, 9, 4, "oak", 1L)))
                .isInstanceOfSatisfying(Outcome.Inviable.class, no -> assertThat(no.phase()).isEqualTo(Phase.PROGRAM));
        for (int[] size : new int[][] {{6, 9}, {9, 6}, {12, 9}, {9, 12}, {5, 5}}) {
            assertThat(generator.generate(recipe(size[0], size[1], 1, "oak", 1L))).as(size[0] + "x" + size[1])
                    .isInstanceOfSatisfying(Outcome.Inviable.class, no -> assertThat(no.phase()).isEqualTo(Phase.MASSING));
        }
        // Beds are not asked of it: a recipe with some gets the same tower.
        assertThat(((Outcome.Built) generator.generate(new StructureRecipe("watchtower", 1, 9, 9, 1, 2, "oak", 3L))).plan()
                .grid()).isEqualTo(plan(9, 9, 1, "oak", 3L).grid());
    }
}
