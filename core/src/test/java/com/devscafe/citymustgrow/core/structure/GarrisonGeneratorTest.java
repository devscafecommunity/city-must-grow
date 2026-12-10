package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class GarrisonGeneratorTest {

    private static final List<AgentProfile> EVERYONE = List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER);
    private static final List<String> PALETTES = List.of("oak", "spruce_stone", "birch_brick", "dark_oak", "acacia_stone",
            "sandstone", "sandstone_brick", "cherry_brick");

    static StructureRecipe recipe(int width, int depth, int floors, int beds, String palette, long seed) {
        return new StructureRecipe(GarrisonGenerator.TYPE, GarrisonGenerator.VERSION, width, depth, floors, beds, palette, seed);
    }

    static StructurePlan plan(int width, int depth, int floors, int beds, String palette, long seed) {
        var outcome = Structures.generate(recipe(width, depth, floors, beds, palette, seed));
        if (outcome instanceof Outcome.Built built) {
            return built.plan();
        }
        throw new AssertionError("no garrison " + width + "x" + depth + " " + floors + "f" + beds + "b " + palette
                + " seed " + seed + ": " + outcome);
    }

    private static String what(StructurePlan plan) {
        return plan.recipe().id() + "\n" + plan.grid().render();
    }

    @Test
    void every_garrison_of_a_roomy_lot_is_sound_and_of_its_size() {
        int built = 0;
        for (int width = 15; width <= GarrisonGenerator.MAX_SIZE; width += 2) {
            for (int depth = 17; depth <= GarrisonGenerator.MAX_SIZE; depth += 4) {
                for (int floors = 1; floors <= GarrisonGenerator.MAX_FLOORS; floors++) {
                    for (long seed = 0; seed < 4; seed++) {
                        int beds = GarrisonGenerator.MIN_BEDS + (int) ((seed * 5 + width + depth) % 11);
                        var palette = PALETTES.get((int) ((seed + width + floors) % PALETTES.size()));
                        // Either way round: the barracks takes the shorter side.
                        var plan = seed % 2 == 0 ? plan(width, depth, floors, beds, palette, seed)
                                : plan(depth, width, floors, beds, palette, seed);
                        var grid = plan.grid();

                        assertThat(VoxelValidator.check(plan, EVERYONE)).as(what(plan)).isEmpty();
                        assertThat(grid.width()).isEqualTo(plan.recipe().width());
                        assertThat(grid.depth()).isEqualTo(plan.recipe().depth());
                        assertThat(plan.anchors(Anchor.Kind.BED)).as(what(plan)).hasSize(beds);
                        assertThat(Houses.cells(grid, Role.BED_FOOT)).hasSize(beds);
                        assertThat(Houses.cells(grid, Role.BED_HEAD)).hasSize(beds);
                        assertThat(Houses.cells(grid, Role.DOOR_LOWER)).hasSize(1);
                        assertThat(plan.anchors(Anchor.Kind.ENTRANCE)).hasSize(1);
                        assertThat(plan.anchors(Anchor.Kind.MUSTER)).hasSize(1);
                        assertThat(plan.anchors(Anchor.Kind.LIGHT)).isNotEmpty();
                        built++;
                    }
                }
            }
        }
        // Six widths, three depths, two floor counts, four seeds: every one of them built.
        assertThat(built).isEqualTo(6 * 3 * 2 * 4);
    }

    @Test
    void most_recipes_over_every_size_floor_and_bed_count_give_a_sound_garrison() {
        int asked = 0;
        int built = 0;
        for (int width = GarrisonGenerator.MIN_SIZE; width <= GarrisonGenerator.MAX_SIZE; width++) {
            for (int depth = GarrisonGenerator.MIN_DEPTH; depth <= GarrisonGenerator.MAX_SIZE; depth += 3) {
                for (int beds = GarrisonGenerator.MIN_BEDS; beds <= GarrisonGenerator.MAX_BEDS; beds += 5) {
                    for (int floors = 1; floors <= 2; floors++) {
                        long seed = width * 131L + depth * 17L + beds * 3L + floors;
                        var palette = PALETTES.get((int) (seed % PALETTES.size()));
                        var outcome = Structures.generate(recipe(width, depth, floors, beds, palette, seed));
                        asked++;
                        if (outcome instanceof Outcome.Built found) {
                            built++;
                            assertThat(VoxelValidator.check(found.plan(), EVERYONE)).as(what(found.plan())).isEmpty();
                        } else {
                            // What cannot be had is given up with a reason, never drawn broken.
                            assertThat(((Outcome.Inviable) outcome).phase()).isNotEqualTo(Phase.VOXEL);
                        }
                    }
                }
            }
        }
        assertThat(built).as(built + " of " + asked).isGreaterThan(asked * 85 / 100);
    }

    @Test
    void the_same_recipe_gives_the_same_garrison() {
        var recipe = recipe(17, 21, 2, 8, "spruce_stone", 42L);

        var once = Structures.emit(recipe).orElseThrow();
        var again = Structures.emit(recipe).orElseThrow();

        assertThat(again.blueprint()).isEqualTo(once.blueprint());
        assertThat(plan(17, 21, 2, 8, "spruce_stone", 42L).grid()).isEqualTo(plan(17, 21, 2, 8, "spruce_stone", 42L).grid());
        assertThat(plan(17, 21, 2, 8, "spruce_stone", 42L).anchors())
                .isEqualTo(plan(17, 21, 2, 8, "spruce_stone", 42L).anchors());
    }

    @Test
    void a_garrison_grown_by_bunks_keeps_its_walls_its_gate_and_its_tower() {
        for (long seed = 0; seed < 20; seed++) {
            var small = plan(17, 21, 1, 2, "oak_stone", seed);
            var fuller = plan(17, 21, 1, 5, "oak_stone", seed);

            assertThat(fuller.anchors(Anchor.Kind.ENTRANCE)).isEqualTo(small.anchors(Anchor.Kind.ENTRANCE));
            assertThat(fuller.front()).isEqualTo(small.front());
            for (var role : List.of(Role.GATE, Role.PARAPET, Role.CORBEL, Role.MASONRY_STAIR)) {
                assertThat(Houses.cells(fuller.grid(), role)).as(role + " seed " + seed)
                        .isEqualTo(Houses.cells(small.grid(), role));
            }
        }
    }

    @Test
    void the_yard_is_shut_in_and_entered_only_by_its_gate() {
        for (long seed = 0; seed < 30; seed++) {
            var plan = plan(15 + (int) (seed % 5), 17 + (int) (seed % 7), 1 + (int) (seed % 2), 4,
                    PALETTES.get((int) (seed % PALETTES.size())), seed);
            var grid = plan.grid();
            var muster = plan.anchors(Anchor.Kind.MUSTER).getFirst();
            var gates = Houses.cells(grid, Role.GATE);

            assertThat(gates).as(what(plan)).hasSizeBetween(1, 2).allMatch(gate -> gate.y() == 1);
            // The gate lies in the wall on the side the plan faces, and opens into the yard.
            assertThat(gates).allMatch(gate -> grid.facing(gate.x(), 1, gate.z()) == plan.front().rotated(2));
            assertThat(gates).allMatch(gate -> plan.front().dx() == 0
                    ? gate.z() == (plan.front() == Facing.NORTH ? 1 : grid.depth() - 2)
                    : gate.x() == (plan.front() == Facing.WEST ? 1 : grid.width() - 2));
            assertThat(walkable(grid, true)[muster.z() * grid.width() + muster.x()]).as(what(plan)).isTrue();
            assertThat(walkable(grid, false)[muster.z() * grid.width() + muster.x()]).as(what(plan)).isFalse();
            // Paved, and the muster point stands in the open with room to stand.
            assertThat(grid.role(muster.x(), 0, muster.z())).isEqualTo(Role.PAVING);
            assertThat(grid.role(muster.x(), 1, muster.z()).matter()).isEqualTo(Role.Matter.OPEN);
            assertThat(grid.role(muster.x(), 2, muster.z()).matter()).isEqualTo(Role.Matter.OPEN);
        }
    }

    /** Where one walks at the land's level from around the structure, through its gates or not. */
    private static boolean[] walkable(Grid grid, boolean throughGates) {
        int width = grid.width();
        var reached = new boolean[width * grid.depth()];
        var queue = new ArrayDeque<int[]>();
        for (int z = 0; z < grid.depth(); z++) {
            for (int x = 0; x < width; x++) {
                if ((x == 0 || z == 0 || x == width - 1 || z == grid.depth() - 1) && open(grid, x, z, throughGates)) {
                    reached[z * width + x] = true;
                    queue.add(new int[] {x, z});
                }
            }
        }
        while (!queue.isEmpty()) {
            var cell = queue.poll();
            for (var side : Facing.values()) {
                int x = cell[0] + side.dx();
                int z = cell[1] + side.dz();
                if (x >= 0 && z >= 0 && x < width && z < grid.depth() && !reached[z * width + x]
                        && open(grid, x, z, throughGates)) {
                    reached[z * width + x] = true;
                    queue.add(new int[] {x, z});
                }
            }
        }
        return reached;
    }

    private static boolean open(Grid grid, int x, int z, boolean throughGates) {
        var low = grid.role(x, 1, z);
        boolean passes = low.matter() == Role.Matter.OPEN || throughGates && low == Role.GATE;
        return passes && grid.role(x, 2, z).matter() == Role.Matter.OPEN && grid.role(x, 0, z).solid();
    }

    @Test
    void the_lookout_rises_over_the_barracks_and_is_climbed_where_the_yard_has_room() {
        int watched = 0;
        for (long seed = 0; seed < 30; seed++) {
            var plan = plan(17, 21, 1 + (int) (seed % 2), 6, PALETTES.get((int) (seed % PALETTES.size())), seed);
            var grid = plan.grid();
            var corbels = Houses.cells(grid, Role.CORBEL);
            var merlons = Houses.cells(grid, Role.PARAPET).stream().mapToInt(Houses.Cell::y).max().orElse(0);

            assertThat(corbels).as(what(plan)).isNotEmpty();
            assertThat(merlons).as(what(plan)).isGreaterThanOrEqualTo(GarrisonGenerator.PLATFORM_LOW + 1);
            // The highest thing in the compound but a chimney is the lookout, within its ring of corbels.
            int west = corbels.stream().mapToInt(Houses.Cell::x).min().orElseThrow();
            int east = corbels.stream().mapToInt(Houses.Cell::x).max().orElseThrow();
            int north = corbels.stream().mapToInt(Houses.Cell::z).min().orElseThrow();
            int south = corbels.stream().mapToInt(Houses.Cell::z).max().orElseThrow();
            var highest = new ArrayList<Houses.Cell>();
            for (var role : Role.values()) {
                if (role.solid() && role != Role.CHIMNEY) {
                    highest.addAll(Houses.cells(grid, role));
                }
            }
            int top = highest.stream().mapToInt(Houses.Cell::y).max().orElseThrow();
            assertThat(highest.stream().filter(cell -> cell.y() == top)).as(what(plan))
                    .allMatch(cell -> cell.x() >= west && cell.x() <= east && cell.z() >= north && cell.z() <= south);
            for (var watch : plan.anchors(Anchor.Kind.LOOKOUT)) {
                watched++;
                // One stands on the platform, under the lookout's roof or between its merlons.
                assertThat(grid.role(watch.x(), watch.y() - 1, watch.z()).solid()).as(what(plan)).isTrue();
                assertThat(grid.role(watch.x(), watch.y(), watch.z()).matter()).isEqualTo(Role.Matter.OPEN);
                assertThat(grid.role(watch.x(), watch.y() + 1, watch.z()).matter()).isEqualTo(Role.Matter.OPEN);
                // And the steps climb to it, one a level.
                var steps = Houses.cells(grid, Role.MASONRY_STAIR);
                assertThat(steps.stream().map(Houses.Cell::y).distinct()).as(what(plan)).hasSize(watch.y() - 2);
            }
        }
        assertThat(watched).isEqualTo(30);
    }

    @Test
    void every_sloped_roof_overhangs_its_walls() {
        for (long seed = 0; seed < 20; seed++) {
            var palette = seed % 2 == 0 ? "oak" : "spruce_brick";
            var grid = plan(13 + (int) (seed % 6), 17 + (int) (seed % 5), 1 + (int) (seed % 2), 4, palette, seed).grid();
            var overhangs = Houses.cells(grid, Role.ROOF).stream()
                    .filter(step -> grid.role(step.x(), 0, step.z()) == Role.GROUND)
                    .toList();
            // Eaves and verges on the barracks, the lookout's roof out over its corbels: land under them all.
            assertThat(overhangs).as(grid.render()).hasSizeGreaterThan(2 * Math.min(grid.width(), grid.depth()));
            assertThat(Houses.cells(grid, Role.ROOF)).noneMatch(step -> grid.role(step.x(), step.y() - 1, step.z()) == Role.MASONRY
                    && grid.role(step.x(), 0, step.z()) == Role.GROUND);
        }
    }

    @Test
    void the_barracks_is_a_stone_hall_with_rows_of_bunks_an_armoury_and_a_walkway() {
        for (long seed = 0; seed < 20; seed++) {
            var plan = plan(15, 19, 1 + (int) (seed % 2), 8, PALETTES.get((int) (seed % PALETTES.size())), seed);
            var grid = plan.grid();
            var beds = plan.anchors(Anchor.Kind.BED);

            // Bunks stand in rows, their heads against the long walls (one may take the end of the room by the stairs).
            var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
            boolean alongX = door.facing().dx() == 0;
            assertThat(beds.stream().filter(bed -> alongX ? bed.facing().dx() == 0 : bed.facing().dz() == 0)).as(what(plan))
                    .hasSizeGreaterThanOrEqualTo(beds.size() * 3 / 4);
            assertThat(Houses.cells(grid, Role.BARREL)).hasSizeGreaterThanOrEqualTo(2);
            assertThat(Houses.cells(grid, Role.DRESSED)).isNotEmpty();
            assertThat(Houses.cells(grid, Role.SHUTTER)).isNotEmpty();
            // Out of the barracks door one stands on the walkway's boards, under its roof.
            int outX = door.x() + door.facing().dx();
            int outZ = door.z() + door.facing().dz();
            assertThat(grid.role(outX, 0, outZ)).as(what(plan)).isEqualTo(Role.DECK);
            assertThat(Houses.cells(grid, Role.AWNING)).isNotEmpty();
            assertThat(Houses.cells(grid, Role.DECK)).anyMatch(deck -> grid.role(deck.x(), 1, deck.z()) == Role.POST);
            if (plan.recipe().floors() == 2) {
                assertThat(beds).anyMatch(bed -> bed.y() > 1);
                assertThat(Houses.cells(grid, Role.STEP)).isNotEmpty();
            }
        }
    }

    @Test
    void a_lot_or_a_program_it_cannot_hold_is_given_up_with_its_reason() {
        assertThat(Structures.generate(recipe(10, 20, 1, 4, "oak", 1L))).isInstanceOf(Outcome.Inviable.class);
        assertThat(Structures.generate(recipe(11, 12, 1, 4, "oak", 1L))).isInstanceOf(Outcome.Inviable.class);
        assertThat(Structures.generate(recipe(15, 26, 1, 4, "oak", 1L))).isInstanceOf(Outcome.Inviable.class);
        assertThat(Structures.generate(recipe(15, 19, 3, 4, "oak", 1L))).isInstanceOf(Outcome.Inviable.class);
        assertThat(Structures.generate(recipe(15, 19, 1, 1, "oak", 1L))).isInstanceOf(Outcome.Inviable.class);
        assertThat(Structures.generate(recipe(15, 19, 1, 13, "oak", 1L))).isInstanceOf(Outcome.Inviable.class);
        assertThat(Structures.generate(recipe(15, 19, 1, 4, "marble", 1L))).isInstanceOf(Outcome.Inviable.class);
        assertThat(Structures.generate(new StructureRecipe(GarrisonGenerator.TYPE, GarrisonGenerator.VERSION + 1, 15, 19, 1,
                4, "oak", 1L))).isInstanceOf(Outcome.Inviable.class);
        // Twelve bunks on one floor of a short barracks do not fit: said so, at the interior.
        var crowded = Structures.generate(recipe(11, 13, 1, 12, "oak", 1L));
        assertThat(crowded).isInstanceOf(Outcome.Inviable.class);
        assertThat(((Outcome.Inviable) crowded).phase()).isIn(Phase.MASSING, Phase.INTERIOR);
    }

    @Test
    void the_smallest_lots_still_give_a_compound() {
        var built = new ArrayList<StructurePlan>();
        for (long seed = 0; seed < 20; seed++) {
            if (Structures.generate(recipe(11, 13, 1, 3, "oak", seed)) instanceof Outcome.Built found) {
                built.add(found.plan());
            }
        }
        assertThat(built).hasSize(20);
        assertThat(built).allMatch(plan -> !Houses.cells(plan.grid(), Role.GATE).isEmpty()
                && !Houses.cells(plan.grid(), Role.CORBEL).isEmpty());
    }

    @Test
    void the_garrison_is_registered_and_designed_from_a_brief() {
        assertThat(Structures.generator(GarrisonGenerator.TYPE)).containsInstanceOf(GarrisonGenerator.class);
        var recipe = Structures.design(new Brief(GarrisonGenerator.TYPE, 1, 4, 15, 21, 15, 21, "spruce_stone",
                Long.MAX_VALUE, 9L));

        assertThat(recipe).isPresent();
        assertThat(recipe.get().version()).isEqualTo(GarrisonGenerator.VERSION);
        assertThat(Structures.emit(recipe.get())).isPresent();
    }
}
