package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class HouseGeneratorTest {

    private static final List<AgentProfile> EVERYONE = List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER);
    private static final int SEEDS = 24;

    @Test
    void every_size_and_seed_gives_a_sound_house_of_that_size() {
        for (int width = HouseGenerator.MIN_SLOPED; width <= HouseGenerator.MAX_SIZE; width++) {
            for (int depth = HouseGenerator.MIN_SLOPED; depth <= HouseGenerator.MAX_SIZE; depth++) {
                for (long seed = 0; seed < SEEDS; seed++) {
                    var plan = Houses.plan(width, depth, seed * 7_919 + width * 31L + depth);
                    var grid = plan.grid();
                    var what = width + "x" + depth + " seed " + seed + "\n" + grid.render();

                    assertThat(VoxelValidator.check(plan, EVERYONE)).as(what).isEmpty();
                    assertThat(grid.width()).as(what).isEqualTo(width);
                    assertThat(grid.depth()).as(what).isEqualTo(depth);
                    for (var once : List.of(Role.DOOR_LOWER, Role.DOOR_UPPER, Role.BED_FOOT, Role.BED_HEAD)) {
                        assertThat(Houses.cells(grid, once)).as(once + " in " + what).hasSize(1);
                    }
                    // One light is enough for a small room; a big one gets as many as leave no corner dark.
                    assertThat(Houses.cells(grid, Role.LIGHT)).as(what).hasSizeBetween(1, Math.max(width, depth) <= 9 ? 1 : 4);
                }
            }
        }
    }

    @Test
    void the_door_is_in_the_front_wall_and_opens_onto_the_land() {
        for (int size = HouseGenerator.MIN_SLOPED; size <= 9; size++) {
            for (long seed = 0; seed < 100; seed++) {
                var plan = Houses.plan(size, 16 - size, seed);
                var grid = plan.grid();
                var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
                var front = plan.front();
                int outX = door.x() + front.dx();
                int outZ = door.z() + front.dz();
                var what = size + "x" + (16 - size) + " seed " + seed + "\n" + grid.render();

                assertThat(door.facing()).as(what).isEqualTo(front);
                assertThat(grid.role(door.x(), 1, door.z())).as(what).isEqualTo(Role.DOOR_LOWER);
                assertThat(grid.facing(door.x(), 1, door.z())).as(what).isEqualTo(front.rotated(2));
                assertThat(grid.role(door.x(), 0, door.z())).as(what).isEqualTo(Role.PLINTH);
                assertThat(grid.role(door.x() - front.dx(), 0, door.z() - front.dz())).as(what).isEqualTo(Role.FLOOR);
                // Out of the door there is the land, and nothing of the house in the way but the eaves overhead.
                assertThat(grid.role(outX, 0, outZ)).as(what).isIn(Role.OUTSIDE, Role.GROUND);
                assertThat(List.of(grid.role(outX, 1, outZ), grid.role(outX, 2, outZ))).as(what)
                        .allMatch(role -> role.matter() == Role.Matter.OPEN);
            }
        }
    }

    @Test
    void the_same_recipe_gives_the_same_house() {
        var recipe = Houses.recipe(9, 11, 42L);

        var once = Structures.emit(recipe).orElseThrow();
        var again = Structures.emit(recipe).orElseThrow();

        assertThat(again.blueprint()).isEqualTo(once.blueprint());
        assertThat(again.states()).isEqualTo(once.states());
        assertThat(Houses.plan(9, 11, 42L).grid()).isEqualTo(Houses.plan(9, 11, 42L).grid());
    }

    @Test
    void the_ridge_runs_along_the_longer_side() {
        for (long seed = 0; seed < 50; seed++) {
            var long_ = Houses.plan(7, 11, seed).grid();
            var wide = Houses.plan(11, 7, seed).grid();

            assertThat(Houses.cells(long_, Role.ROOF)).allMatch(cell -> long_.facing(cell.x(), cell.y(), cell.z()).dz() == 0);
            assertThat(Houses.cells(wide, Role.ROOF)).allMatch(cell -> wide.facing(cell.x(), cell.y(), cell.z()).dx() == 0);
        }
    }

    @Test
    void a_roof_step_always_rises_towards_the_ridge() {
        for (long seed = 0; seed < 50; seed++) {
            var grid = Houses.plan(8, 11, seed).grid();
            for (var step : Houses.cells(grid, Role.ROOF)) {
                Facing up = grid.facing(step.x(), step.y(), step.z());
                var next = grid.role(step.x() + up.dx(), step.y() + 1, step.z() + up.dz());
                var level = grid.role(step.x() + up.dx(), step.y(), step.z() + up.dz());
                // The next step is one up, unless this is the last before the ridge or its twin.
                // (or the chimney stands in its way)
                assertThat(next == Role.ROOF || next == Role.CHIMNEY || level == Role.RIDGE || level == Role.ROOF)
                        .as("step at " + step + "\n" + grid.render()).isTrue();
            }
        }
    }

    @Test
    void no_sloped_roof_ends_flush_with_a_wall_eaves_at_its_sides_and_a_verge_past_its_gable_ends() {
        for (int width = HouseGenerator.MIN_SLOPED; width <= HouseGenerator.MAX_SIZE; width++) {
            for (int depth = HouseGenerator.MIN_SLOPED; depth <= HouseGenerator.MAX_SIZE; depth++) {
                for (long seed = 0; seed < 4; seed++) {
                    var grid = Houses.plan(width, depth, seed).grid();
                    var what = width + "x" + depth + " seed " + seed + "\n" + grid.render();
                    assertThat(hasEaves(grid)).as(what).isTrue();
                    assertThat(hasVerge(grid)).as(what).isTrue();
                }
            }
        }
        // A house too small to spare a cell of roof past each wall is not drawn under a sloped roof.
        assertThat(Structures.generate(Houses.recipe(HouseGenerator.MIN_SLOPED - 1, 9, 1L))).isInstanceOf(Outcome.Inviable.class);
        assertThat(Structures.generate(Houses.recipe(9, HouseGenerator.MIN_SLOPED - 1, 1L))).isInstanceOf(Outcome.Inviable.class);
        // Where it builds flat it is: a flat roof lies on its walls.
        assertThat(Structures.generate(new StructureRecipe(HouseGenerator.TYPE, HouseGenerator.VERSION, HouseGenerator.MIN_SIZE,
                HouseGenerator.MIN_SIZE, 1, 1, "sandstone", 1L))).isInstanceOf(Outcome.Built.class);
    }

    /** Eaves are roof with nothing of the house under it down to the land, the wall's foot one step up the slope. */
    private static boolean hasEaves(Grid grid) {
        return Houses.cells(grid, Role.ROOF).stream().anyMatch(step -> {
            var up = grid.facing(step.x(), step.y(), step.z());
            return grid.role(step.x(), 0, step.z()) == Role.GROUND
                    && grid.role(step.x() + up.dx(), 0, step.z() + up.dz()) == Role.PLINTH;
        });
    }

    /** A verge is roof beyond a gable end: land under it, and land still one step up the slope. */
    private static boolean hasVerge(Grid grid) {
        return Houses.cells(grid, Role.ROOF).stream().anyMatch(step -> {
            var up = grid.facing(step.x(), step.y(), step.z());
            return grid.role(step.x(), 0, step.z()) == Role.GROUND
                    && grid.role(step.x() + up.dx(), 0, step.z() + up.dz()) == Role.GROUND
                    && grid.role(step.x() + up.dx(), step.y() + 1, step.z() + up.dz()) == Role.ROOF;
        });
    }

    @Test
    void a_long_house_of_one_floor_often_opens_its_gable_end_onto_a_porch() {
        int porches = 0;
        for (long seed = 0; seed < 60; seed++) {
            var plan = Houses.plan(9, HouseGenerator.PORCH_FROM + 2, seed);
            var grid = plan.grid();
            var deck = Houses.cells(grid, Role.DECK);
            if (deck.isEmpty()) {
                continue;
            }
            porches++;
            var what = "seed " + seed + "\n" + grid.render();
            // The door is in the gable end, and the porch's boards lie right outside it.
            var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
            var out = door.facing();
            assertThat(out.dx()).as(what).isZero();
            assertThat(grid.role(door.x() + out.dx(), 0, door.z() + out.dz())).as(what).isEqualTo(Role.DECK);
            assertThat(deck).as(what).hasSize(HouseGenerator.PORCH * (int) deck.stream().map(Houses.Cell::x).distinct().count())
                    .allMatch(cell -> cell.y() == 0);
            // Two posts carry it, and nothing grows on it.
            assertThat(deck.stream().filter(cell -> grid.role(cell.x(), 1, cell.z()) == Role.POST)).as(what).hasSize(2);
            assertThat(Houses.cells(grid, Role.BUSH)).as(what)
                    .noneMatch(bush -> grid.role(bush.x(), 0, bush.z()) == Role.DECK);
            // Its own roof covers every board, a step lower at the posts than at the wall, leaning on it.
            var awning = Houses.cells(grid, Role.AWNING);
            assertThat(awning).as(what).hasSameSizeAs(deck);
            assertThat(awning.stream().map(Houses.Cell::y).distinct()).as(what).hasSize(HouseGenerator.PORCH);
            assertThat(awning).as(what).allMatch(step -> grid.facing(step.x(), step.y(), step.z()) == out.rotated(2));
            // And one walks onto it and in, under the roof's low edge.
            assertThat(grid.role(door.x(), 2,
                    door.z() + out.dz() * HouseGenerator.PORCH).matter()).as(what).isEqualTo(Role.Matter.OPEN);
        }
        assertThat(porches).isBetween(20, 59);
        // Not in a house too short or too crowded to give up the room.
        assertThat(LongStream.range(0, 30).mapToObj(seed -> Houses.plan(9, HouseGenerator.PORCH_FROM - 1, seed).grid()))
                .allMatch(grid -> Houses.cells(grid, Role.DECK).isEmpty());
    }

    @Test
    void a_house_is_dressed_a_base_under_its_walls_a_plate_over_them_a_chimney_over_the_ridge() {
        for (long seed = 0; seed < 50; seed++) {
            var grid = Houses.plan(9, 12, seed).grid();
            var what = "seed " + seed + "\n" + grid.render();
            // The base course runs right round at the level of the door's foot, and nowhere else.
            assertThat(Houses.cells(grid, Role.BASE)).as(what).isNotEmpty().allMatch(cell -> cell.y() == 1);
            assertThat(Houses.cells(grid, Role.WALL)).as(what).noneMatch(cell -> cell.y() == 1);
            // One chimney, a single stack from the ground to one over everything else.
            var stack = Houses.cells(grid, Role.CHIMNEY);
            assertThat(stack).as(what).hasSize(grid.height() - 1);
            assertThat(stack.stream().map(cell -> cell.x() + "," + cell.z()).distinct()).as(what).hasSize(1);
            assertThat(Houses.cells(grid, Role.RIDGE)).as(what).allMatch(cell -> cell.y() < grid.height() - 1);
            // Bushes stand on land, outside, never in the door's way.
            var door = Houses.cells(grid, Role.DOOR_LOWER).getFirst();
            assertThat(Houses.cells(grid, Role.BUSH)).as(what).allMatch(bush -> bush.y() == 1
                    && grid.role(bush.x(), 0, bush.z()) == Role.GROUND
                    && Math.abs(bush.x() - door.x()) + Math.abs(bush.z() - door.z()) > 1);
        }
    }

    @Test
    void seeds_give_many_different_houses() {
        var houses = new TreeSet<String>();
        LongStream.range(0, 100).forEach(seed -> houses.add(Houses.plan(7, 9, seed).grid().render()));

        assertThat(houses).hasSizeGreaterThan(40);
    }

    @Test
    void what_is_not_a_house_of_this_version_is_given_up_at_once() {
        var house = Houses.recipe(7, 7, 1L);

        assertThat(inviable(new StructureRecipe("house", 1, 7, 7, "oak", 1L))).isEqualTo(Phase.PROGRAM);
        assertThat(inviable(new StructureRecipe("tower", 2, 7, 7, "oak", 1L))).isEqualTo(Phase.PROGRAM);
        assertThat(inviable(new StructureRecipe("house", 5, 7, 7, "marble", 1L))).isEqualTo(Phase.PROGRAM);
        assertThat(inviable(house.formed(3, 1))).isEqualTo(Phase.PROGRAM);
        assertThat(inviable(house.formed(1, 0))).isEqualTo(Phase.PROGRAM);
        assertThat(inviable(house.formed(1, 7))).isEqualTo(Phase.PROGRAM);
        assertThat(inviable(new StructureRecipe("house", HouseGenerator.VERSION, 4, 7, "oak", 1L))).isEqualTo(Phase.MASSING);
        assertThat(inviable(new StructureRecipe("house", HouseGenerator.VERSION, 7, 16, "oak", 1L))).isEqualTo(Phase.MASSING);
        assertThat(Structures.generate(house)).isInstanceOf(Outcome.Built.class);
        assertThat(Structures.emit(new StructureRecipe("house", 1, 7, 7, "oak", 1L))).isEmpty();
    }

    @Test
    void a_house_takes_the_beds_it_is_asked_for_on_one_floor_or_two() {
        for (int size = 7; size <= 11; size++) {
            for (int floors = 1; floors <= HouseGenerator.MAX_FLOORS; floors++) {
                for (int beds = 1; beds <= 4; beds++) {
                    for (long seed = 0; seed < SEEDS; seed++) {
                        var recipe = Houses.recipe(size, size + 1, seed * 31 + size).formed(floors, beds);
                        var outcome = Structures.generate(recipe);
                        if (size >= 9) {
                            assertThat(outcome).as(recipe.toString()).isInstanceOf(Outcome.Built.class);
                        }
                        if (!(outcome instanceof Outcome.Built built)) {
                            // A small house (its eaves and verge taken from its lot) has no room for the stairs, or
                            // for four beds, with every seed: the village then asks for a bigger one.
                            assertThat(((Outcome.Inviable) outcome).phase()).as(recipe.toString()).isIn(Phase.STAIRS, Phase.INTERIOR);
                            continue;
                        }
                        var grid = built.plan().grid();
                        var what = recipe + "\n" + grid.render();
                        assertThat(VoxelValidator.check(built.plan(), EVERYONE)).as(what).isEmpty();
                        assertThat(Houses.cells(grid, Role.BED_FOOT)).as(what).hasSize(beds);
                        assertThat(Houses.cells(grid, Role.BED_HEAD)).as(what).hasSize(beds);
                        assertThat(built.plan().anchors(Anchor.Kind.BED)).as(what).hasSize(beds);
                        assertThat(Houses.cells(grid, Role.DOOR_LOWER)).as(what).hasSize(1);
                        assertThat(Houses.cells(grid, Role.LIGHT)).as(what).isNotEmpty();
                    }
                }
            }
        }
    }

    @Test
    void a_second_floor_is_reached_by_a_flight_of_stairs_and_sleeps_upstairs() {
        for (long seed = 0; seed < 50; seed++) {
            var plan = ((Outcome.Built) Structures.generate(Houses.recipe(9, 11, seed).formed(2, 4))).plan();
            var grid = plan.grid();
            var steps = Houses.cells(grid, Role.STEP);
            var what = "seed " + seed + "\n" + grid.render();
            // One step for each level, the first on the floor, all turned the same way up.
            assertThat(steps.stream().map(Houses.Cell::y).toList()).as(what)
                    .containsExactlyElementsOf(IntStream.rangeClosed(1, steps.size()).boxed().toList());
            assertThat(steps.stream().map(step -> grid.facing(step.x(), step.y(), step.z())).distinct()).as(what).hasSize(1);
            int deck = steps.getLast().y();
            assertThat(deck).as(what).isBetween(HouseGenerator.MIN_WALL + 1, HouseGenerator.MAX_WALL + 1);
            // The boards upstairs are whole but for the well over the stairs.
            assertThat(Houses.cells(grid, Role.FLOOR).stream().filter(cell -> cell.y() == deck)).as(what).isNotEmpty();
            for (var step : steps.subList(0, steps.size() - 1)) {
                assertThat(grid.role(step.x(), deck, step.z())).as(what).isEqualTo(Role.CLEAR);
            }
            assertThat(plan.anchors(Anchor.Kind.BED)).as(what).allMatch(bed -> bed.y() == deck + 1);
            assertThat(Houses.cells(grid, Role.BEAM)).as(what).isNotEmpty().allMatch(beam -> beam.y() == deck);
        }
    }

    @Test
    void a_house_grown_keeps_its_box_its_door_and_its_first_bed() {
        for (long seed = 0; seed < 50; seed++) {
            var small = Houses.plan(9, 9, seed);
            var fuller = ((Outcome.Built) Structures.generate(Houses.recipe(9, 9, seed).formed(1, 2))).plan();
            var grownUp = new java.util.ArrayList<StructurePlan>(List.of(fuller));
            // Not every seed has room for the stairs in a box of seven, the verge and eaves taken off.
            if (Structures.generate(Houses.recipe(9, 9, seed).formed(2, 2).in("oak_brick")) instanceof Outcome.Built taller) {
                grownUp.add(taller.plan());
            }
            for (var grown : grownUp) {
                assertThat(grown.front()).isEqualTo(small.front());
                assertThat(grown.anchors(Anchor.Kind.ENTRANCE)).isEqualTo(small.anchors(Anchor.Kind.ENTRANCE));
                for (int y = 0; y <= HouseGenerator.MIN_WALL; y++) {
                    for (var role : List.of(Role.PLINTH, Role.POST, Role.WINDOW, Role.DOOR_LOWER, Role.DOOR_UPPER)) {
                        int level = y;
                        assertThat(Houses.cells(grown.grid(), role).stream().filter(cell -> cell.y() == level))
                                .as(role + " at " + y + ", seed " + seed)
                                .containsExactlyElementsOf(Houses.cells(small.grid(), role).stream()
                                        .filter(cell -> cell.y() == level).toList());
                    }
                }
            }
            // One more bed on the same floor: the first stays where it was.
            assertThat(fuller.anchors(Anchor.Kind.BED)).containsAll(small.anchors(Anchor.Kind.BED));
        }
    }

    @Test
    void no_floor_is_left_too_far_from_a_light() {
        for (int size = HouseGenerator.MIN_SLOPED; size <= HouseGenerator.MAX_SIZE; size += 2) {
            for (int floors = 1; floors <= HouseGenerator.MAX_FLOORS; floors++) {
                for (long seed = 0; seed < 12; seed++) {
                    if (!(Structures.generate(Houses.recipe(size, HouseGenerator.MAX_SIZE, seed).formed(floors, 2))
                            instanceof Outcome.Built built)) {
                        continue;
                    }
                    var grid = built.plan().grid();
                    var lights = Houses.cells(grid, Role.LIGHT);
                    var what = size + "x" + HouseGenerator.MAX_SIZE + ", " + floors + " floors, seed " + seed + "\n" + grid.render();
                    for (var floor : Houses.cells(grid, Role.FLOOR)) {
                        // Where one can stand: a floor with nothing built on it.
                        if (grid.role(floor.x(), floor.y() + 1, floor.z()).matter() == Role.Matter.SOLID) {
                            continue;
                        }
                        int nearest = lights.stream().filter(light -> light.y() == floor.y() + 1)
                                .mapToInt(light -> Math.abs(light.x() - floor.x()) + Math.abs(light.z() - floor.z()))
                                .min().orElse(Integer.MAX_VALUE);
                        assertThat(nearest).as("light near " + floor + " in " + what).isLessThanOrEqualTo(HouseGenerator.LIT);
                    }
                }
            }
        }
    }

    @Test
    void windows_keep_an_even_beat_along_every_wall_and_leave_the_corners_and_the_door() {
        for (int size = HouseGenerator.MIN_SLOPED; size <= 11; size++) {
            for (long seed = 0; seed < 20; seed++) {
                var grid = Houses.plan(size, size + 2, seed).grid();
                var windows = Houses.cells(grid, Role.WINDOW);
                var what = size + "x" + (size + 2) + " seed " + seed + "\n" + grid.render();
                // High in a gable, a window has the gable round it; the rest look out of the room.
                assertThat(windows.stream().filter(window -> window.y() != 2)).as(what)
                        .allMatch(window -> grid.role(window.x(), window.y() - 1, window.z()) == Role.GABLE
                                && grid.role(window.x(), window.y() + 1, window.z()) == Role.GABLE);
                windows = windows.stream().filter(window -> window.y() == 2).toList();
                assertThat(windows).as(what).hasSizeGreaterThanOrEqualTo(3);
                for (var window : windows) {
                    // A wall under it and over it, and the open air on the side it looks out of.
                    var out = grid.facing(window.x(), window.y(), window.z());
                    assertThat(grid.role(window.x(), 1, window.z())).as(what).isEqualTo(Role.BASE);
                    assertThat(grid.role(window.x(), 3, window.z())).as(what).isIn(Role.WALL, Role.BEAM, Role.GABLE);
                    assertThat(grid.role(window.x() + out.dx(), 2, window.z() + out.dz()).matter()).as(what)
                            .isEqualTo(Role.Matter.OPEN);
                    // Nothing stands before it inside but a pot of flowers on what is under the sill.
                    assertThat(grid.role(window.x() - out.dx(), 2, window.z() - out.dz())).as(what).isIn(Role.CLEAR, Role.POT);
                }
            }
        }
    }

    @Test
    void each_step_draws_from_a_stream_of_its_own() {
        var first = new TreeSet<Long>();
        for (var phase : Phase.values()) {
            first.add(phase.random(99L).nextLong());
            assertThat(phase.random(99L).nextLong()).isEqualTo(phase.random(99L).nextLong());
        }

        assertThat(first).hasSize(Phase.values().length);
    }

    private static Phase inviable(StructureRecipe recipe) {
        return ((Outcome.Inviable) Structures.generate(recipe)).phase();
    }
}
