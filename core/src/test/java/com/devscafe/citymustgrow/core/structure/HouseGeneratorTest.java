package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class HouseGeneratorTest {

    private static final List<AgentProfile> EVERYONE = List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER);
    private static final int SEEDS = 24;

    @Test
    void every_size_and_seed_gives_a_sound_house_of_that_size() {
        for (int width = HouseGenerator.MIN_SIZE; width <= HouseGenerator.MAX_SIZE; width++) {
            for (int depth = HouseGenerator.MIN_SIZE; depth <= HouseGenerator.MAX_SIZE; depth++) {
                for (long seed = 0; seed < SEEDS; seed++) {
                    var plan = Houses.plan(width, depth, seed * 7_919 + width * 31L + depth);
                    var grid = plan.grid();
                    var what = width + "x" + depth + " seed " + seed + "\n" + grid.render();

                    assertThat(VoxelValidator.check(plan, EVERYONE)).as(what).isEmpty();
                    assertThat(grid.width()).as(what).isEqualTo(width);
                    assertThat(grid.depth()).as(what).isEqualTo(depth);
                    for (var once : List.of(Role.DOOR_LOWER, Role.DOOR_UPPER, Role.BED_FOOT, Role.BED_HEAD, Role.LIGHT)) {
                        assertThat(Houses.cells(grid, once)).as(once + " in " + what).hasSize(1);
                    }
                }
            }
        }
    }

    @Test
    void the_door_is_in_the_front_wall_and_opens_onto_the_land() {
        for (int size = HouseGenerator.MIN_SIZE; size <= 9; size++) {
            for (long seed = 0; seed < 100; seed++) {
                var plan = Houses.plan(size, 14 - size, seed);
                var grid = plan.grid();
                var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
                var front = plan.front();
                int outX = door.x() + front.dx();
                int outZ = door.z() + front.dz();
                var what = size + "x" + (14 - size) + " seed " + seed + "\n" + grid.render();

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
            var long_ = Houses.plan(5, 9, seed).grid();
            var wide = Houses.plan(9, 5, seed).grid();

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
                assertThat(next == Role.ROOF || level == Role.RIDGE || level == Role.ROOF)
                        .as("step at " + step + "\n" + grid.render()).isTrue();
            }
        }
    }

    @Test
    void only_a_house_wide_enough_has_eaves() {
        var narrow = LongStream.range(0, 100).mapToObj(seed -> Houses.plan(6, 9, seed).grid());
        var wide = LongStream.range(0, 100).mapToObj(seed -> Houses.plan(9, 11, seed).grid()).toList();

        assertThat(narrow).noneMatch(HouseGeneratorTest::hasEaves);
        assertThat(wide).anyMatch(HouseGeneratorTest::hasEaves);
        assertThat(wide).anyMatch(grid -> !hasEaves(grid));
    }

    /** Eaves are roof with nothing of the house under it down to the land. */
    private static boolean hasEaves(Grid grid) {
        return Houses.cells(grid, Role.ROOF).stream().anyMatch(step -> grid.role(step.x(), 0, step.z()) == Role.GROUND);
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

        assertThat(inviable(new StructureRecipe("house", 2, 7, 7, "oak", 1L))).isEqualTo(Phase.PROGRAM);
        assertThat(inviable(new StructureRecipe("tower", 1, 7, 7, "oak", 1L))).isEqualTo(Phase.PROGRAM);
        assertThat(inviable(new StructureRecipe("house", 1, 7, 7, "marble", 1L))).isEqualTo(Phase.PROGRAM);
        assertThat(inviable(new StructureRecipe("house", 1, 4, 7, "oak", 1L))).isEqualTo(Phase.MASSING);
        assertThat(inviable(new StructureRecipe("house", 1, 7, 16, "oak", 1L))).isEqualTo(Phase.MASSING);
        assertThat(Structures.generate(house)).isInstanceOf(Outcome.Built.class);
        assertThat(Structures.emit(new StructureRecipe("house", 2, 7, 7, "oak", 1L))).isEmpty();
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
