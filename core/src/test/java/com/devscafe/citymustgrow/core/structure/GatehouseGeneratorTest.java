package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.defense.Walls;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class GatehouseGeneratorTest {

    private static final int SEEDS = 3;

    @Test
    void every_size_floor_palette_and_seed_gives_a_sound_gatehouse_of_that_size() {
        int built = 0;
        for (int width = GatehouseGenerator.MIN_SIZE; width <= 13; width++) {
            for (int depth = 15; depth <= GatehouseGenerator.MAX_SIZE; depth++) {
                for (int floors = 1; floors <= GatehouseGenerator.MAX_FLOORS; floors++) {
                    for (long seed = 0; seed < SEEDS; seed++) {
                        var palette = Ramparts.PALETTES.get((int) ((width * 5L + depth * 3L + floors + seed * 7L)
                                % Ramparts.PALETTES.size()));
                        var recipe = Ramparts.gatehouse(width, depth, floors, palette, seed * 104_729 + width * 31L + depth);
                        var plan = Ramparts.plan(recipe);
                        var what = recipe.id() + "\n" + plan.grid().render();

                        assertThat(VoxelValidator.check(plan, Ramparts.EVERYONE)).as(what).isEmpty();
                        assertThat(plan.grid().width()).isEqualTo(width);
                        assertThat(plan.grid().depth()).isEqualTo(depth);
                        assertThat(plan.front()).isEqualTo(Facing.WEST);
                        assertThat(plan.anchors(Anchor.Kind.ENTRANCE)).as(what).hasSize(6);
                        built++;
                    }
                }
            }
        }
        assertThat(built).isEqualTo(7 * 9 * 2 * SEEDS);
    }

    @Test
    void every_palette_builds_one() {
        for (var palette : Ramparts.PALETTES) {
            for (int floors = 1; floors <= GatehouseGenerator.MAX_FLOORS; floors++) {
                var plan = Ramparts.plan(Ramparts.gatehouse(9, 19, floors, palette, 5L * floors));
                assertThat(VoxelValidator.check(plan, Ramparts.EVERYONE)).as(palette).isEmpty();
            }
        }
    }

    @Test
    void the_same_recipe_gives_the_same_gatehouse() {
        var recipe = Ramparts.gatehouse(9, 19, 1, "oak_brick", 77L);

        var once = Structures.emit(recipe).orElseThrow();
        var again = Structures.emit(recipe).orElseThrow();

        assertThat(again.blueprint()).isEqualTo(once.blueprint());
        assertThat(again.states()).isEqualTo(once.states());
        assertThat(new GatehouseGenerator().generate(recipe)).isEqualTo(new GatehouseGenerator().generate(recipe));
    }

    @Test
    void the_passage_is_the_walls_gateway_clear_paved_and_walked_through_by_villagers() {
        for (var palette : List.of("oak", "spruce_stone", "oak_brick", "sandstone")) {
            for (int width = 7; width <= 11; width += 2) {
                for (int depth : new int[] {15, 18, 19, 23}) {
                    var recipe = Ramparts.gatehouse(width, depth, 1, palette, width * 7L + depth);
                    var plan = Ramparts.plan(recipe);
                    var grid = plan.grid();
                    var what = recipe.id() + "\n" + grid.render();
                    int wall = Ramparts.gatehouseShafts(recipe).getFirst().midX();

                    // Along the wall line: exactly GATE_WIDTH rows with the way open, and the towers either side.
                    var through = new ArrayList<Integer>();
                    for (int z = 0; z < grid.depth(); z++) {
                        boolean way = true;
                        for (int x = 0; x < grid.width(); x++) {
                            way &= grid.role(x, 0, z) == Role.PAVING && Ramparts.open(grid, x, 1, z)
                                    && Ramparts.open(grid, x, 2, z);
                        }
                        if (way) {
                            through.add(z);
                        }
                    }
                    assertThat(through).as(what).hasSize(Walls.GATE_WIDTH);
                    assertThat(through.getLast() - through.getFirst()).isEqualTo(Walls.GATE_WIDTH - 1);
                    assertThat(grid.role(wall, 1, through.getFirst() - 1).solid()).as(what).isTrue();
                    assertThat(grid.role(wall, 1, through.getLast() + 1).solid()).as(what).isTrue();
                    // Three high in the middle of the way, under the arch and the room over it.
                    assertThat(Ramparts.open(grid, wall, 3, through.get(1))).as(what).isTrue();
                    assertThat(grid.role(wall, Walls.RAMPART, through.get(1))).isEqualTo(Role.FLOOR);
                    // No gate stands in the way: villagers do not open gates.
                    for (int z : through) {
                        for (int x = 0; x < grid.width(); x++) {
                            for (int y = 1; y < Walls.RAMPART; y++) {
                                assertThat(grid.role(x, y, z)).as(what).isNotEqualTo(Role.GATE);
                            }
                        }
                    }
                    assertThat(Houses.cells(grid, Role.GATE)).as(what).isNotEmpty();
                    for (int z : through) {
                        assertThat(Ramparts.villagerWalks(grid, new int[] {-1, 1, z}, new int[] {grid.width(), 1, z}))
                                .as(what).isTrue();
                    }
                }
            }
        }
    }

    @Test
    void the_walk_comes_in_on_both_sides_runs_on_through_the_room_and_up_to_the_walkway() {
        for (var palette : List.of("oak", "acacia_stone", "jungle_brick", "sandstone_brick")) {
            for (int floors = 1; floors <= GatehouseGenerator.MAX_FLOORS; floors++) {
                for (long seed = 0; seed < 4; seed++) {
                    var recipe = Ramparts.gatehouse(9, 19, floors, palette, seed);
                    var plan = Ramparts.plan(recipe);
                    var grid = plan.grid();
                    var what = recipe.id() + "\n" + grid.render();
                    var doors = WallTowerGenerator.walkDoors(plan);
                    var shafts = Ramparts.gatehouseShafts(recipe);

                    assertThat(doors).as(what).hasSize(2);
                    assertThat(doors).extracting(Anchor::facing).containsExactlyInAnyOrder(Facing.NORTH, Facing.SOUTH);
                    assertThat(doors).allMatch(door -> door.y() == Walls.RAMPART + 1 && door.x() == shafts.getFirst().midX());
                    var north = doors.stream().filter(door -> door.facing() == Facing.NORTH).findFirst().orElseThrow();
                    var south = doors.stream().filter(door -> door.facing() == Facing.SOUTH).findFirst().orElseThrow();
                    assertThat(north.z()).isEqualTo(shafts.getFirst().z0());
                    assertThat(south.z()).isEqualTo(shafts.getLast().z1());
                    for (int z = 0; z < north.z(); z++) {
                        assertThat(grid.role(north.x(), Walls.RAMPART, z).solid()).as(what).isTrue();
                    }
                    // On the walk, one goes in by one tower's door and out by the other's.
                    var onNorth = new int[] {north.x(), Walls.RAMPART + 1, north.z() - 1};
                    var onSouth = new int[] {south.x(), Walls.RAMPART + 1, south.z() + 1};
                    assertThat(Ramparts.villagerWalks(grid, onNorth, onSouth)).as(what).isTrue();
                    // And from the foot of either tower up to the walkway over the gate.
                    var foot = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
                    var walkway = new int[] {shafts.getFirst().midX(), GatehouseGenerator.WALKWAY, shafts.getFirst().z1() + 2};
                    assertThat(grid.role(walkway[0], walkway[1] - 1, walkway[2])).isEqualTo(Role.FLOOR);
                    assertThat(Ramparts.villagerWalks(grid, new int[] {foot.x() + 1, 1, foot.z()}, walkway)).as(what).isTrue();
                }
            }
        }
    }

    @Test
    void the_towers_rise_over_the_walkway_under_tops_that_overhang_them_and_the_walkway_is_crenellated() {
        for (var palette : List.of("oak", "birch_stone", "mangrove_brick", "sandstone")) {
            for (int floors = 1; floors <= GatehouseGenerator.MAX_FLOORS; floors++) {
                for (long seed = 0; seed < 6; seed++) {
                    var recipe = Ramparts.gatehouse(9, 19, floors, palette, seed);
                    var grid = Ramparts.plan(recipe).grid();
                    var what = recipe.id() + "\n" + grid.render();
                    int wallTop = Towers.wallTop(Towers.STOREY * (1 + floors));
                    for (var shaft : Ramparts.gatehouseShafts(recipe)) {
                        assertThat(wallTop).isGreaterThan(GatehouseGenerator.WALKWAY + 1);
                        for (var out : Facing.values()) {
                            for (var cell : shaft.face(out)) {
                                int x = cell[0] + out.dx();
                                int z = cell[1] + out.dz();
                                assertThat(List.of(grid.role(x, wallTop, z), grid.role(x, wallTop + 1, z))).as(what)
                                        .containsAnyOf(Role.ROOF, Role.CORBEL);
                            }
                        }
                    }
                    // The walkway's parapets: merlons and a wall-post between, the field's on corbels.
                    var north = Ramparts.gatehouseShafts(recipe).getFirst();
                    int middle = north.z1() + 2;
                    int field = north.x0();
                    int merlons = GatehouseGenerator.WALKWAY + 1;
                    assertThat(grid.role(field, merlons, middle)).isEqualTo(Role.PARAPET);
                    assertThat(grid.role(field, merlons, middle - 1)).isEqualTo(Role.MASONRY);
                    assertThat(grid.role(field, GatehouseGenerator.WALKWAY - 1, middle)).isEqualTo(Role.CORBEL);
                    assertThat(grid.role(north.x1(), merlons, middle)).isEqualTo(Role.PARAPET);
                    assertThat(Houses.cells(grid, Role.LANTERN)).hasSizeGreaterThanOrEqualTo(4);
                }
            }
        }
    }

    @Test
    void what_it_cannot_build_it_says_why() {
        var generator = new GatehouseGenerator();

        assertThat(generator.generate(new StructureRecipe("gatehouse", 99, 9, 19, 1, 0, "oak", 1L)))
                .extracting("phase").isEqualTo(Phase.PROGRAM);
        assertThat(generator.generate(Ramparts.gatehouse(9, 19, 1, "oak", 1L).formed(1, 2))).extracting("phase")
                .isEqualTo(Phase.PROGRAM);
        assertThat(generator.generate(Ramparts.gatehouse(9, 19, GatehouseGenerator.MAX_FLOORS + 1, "oak", 1L)))
                .extracting("phase").isEqualTo(Phase.PROGRAM);
        assertThat(generator.generate(Ramparts.gatehouse(9, 19, 1, "basalt", 1L))).extracting("phase")
                .isEqualTo(Phase.PROGRAM);
        // Too shallow along the wall for two towers and the passage, or too narrow across it.
        assertThat(generator.generate(Ramparts.gatehouse(9, 14, 1, "oak", 1L))).extracting("phase")
                .isEqualTo(Phase.MASSING);
        assertThat(generator.generate(Ramparts.gatehouse(6, 19, 1, "oak", 1L))).extracting("phase")
                .isEqualTo(Phase.MASSING);
        assertThat(generator.generate(Ramparts.gatehouse(9, GatehouseGenerator.MAX_SIZE + 1, 1, "oak", 1L)))
                .extracting("phase").isEqualTo(Phase.MASSING);
        assertThat(Structures.generator(GatehouseGenerator.TYPE)).containsInstanceOf(GatehouseGenerator.class);
        // A village's brief gets a gatehouse within its bounds.
        var brief = new Brief(GatehouseGenerator.TYPE, 1, 0, 9, 11, 15, 23, "oak_stone", Long.MAX_VALUE, 5L);
        var recipe = Structures.design(brief).orElseThrow();
        assertThat(recipe.type()).isEqualTo(GatehouseGenerator.TYPE);
        assertThat(Structures.emit(recipe)).isPresent();
    }
}
