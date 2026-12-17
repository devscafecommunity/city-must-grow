package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.defense.Walls;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class WallTowerGeneratorTest {

    private static final int SEEDS = 6;

    @Test
    void every_size_floor_palette_and_seed_gives_a_sound_tower_of_that_size() {
        int built = 0;
        for (int width = WallTowerGenerator.MIN_SIZE; width <= WallTowerGenerator.MAX_SIZE; width++) {
            for (int depth = WallTowerGenerator.MIN_SIZE; depth <= WallTowerGenerator.MAX_SIZE; depth++) {
                for (int floors = 1; floors <= WallTowerGenerator.MAX_FLOORS; floors++) {
                    for (long seed = 0; seed < SEEDS; seed++) {
                        var palette = Ramparts.PALETTES.get((int) ((width * 7L + depth * 3L + floors + seed * 5L)
                                % Ramparts.PALETTES.size()));
                        var recipe = Ramparts.tower(width, depth, floors, palette, seed * 7_919 + width * 31L + depth);
                        var plan = Ramparts.plan(recipe);
                        var what = recipe.id() + "\n" + plan.grid().render();

                        assertThat(VoxelValidator.check(plan, Ramparts.EVERYONE)).as(what).isEmpty();
                        assertThat(plan.grid().width()).as(what).isEqualTo(width);
                        assertThat(plan.grid().depth()).as(what).isEqualTo(depth);
                        assertThat(plan.front()).isEqualTo(Facing.EAST);
                        assertThat(plan.anchors(Anchor.Kind.ENTRANCE)).as(what).hasSize(3);
                        built++;
                    }
                }
            }
        }
        assertThat(built).isEqualTo(25 * 3 * SEEDS);
    }

    @Test
    void every_palette_builds_one() {
        for (var palette : Ramparts.PALETTES) {
            for (int floors = 1; floors <= WallTowerGenerator.MAX_FLOORS; floors++) {
                var plan = Ramparts.plan(Ramparts.tower(9, 9, floors, palette, 11L * floors));
                assertThat(VoxelValidator.check(plan, Ramparts.EVERYONE)).as(palette).isEmpty();
                assertThat(Emission.of(plan, Palettes.find(palette).orElseThrow()).blueprint().bill()).isNotEmpty();
            }
        }
    }

    @Test
    void the_same_recipe_gives_the_same_tower() {
        var recipe = Ramparts.tower(9, 11, 2, "spruce_stone", 42L);

        var once = Structures.emit(recipe).orElseThrow();
        var again = Structures.emit(recipe).orElseThrow();

        assertThat(again.blueprint()).isEqualTo(once.blueprint());
        assertThat(again.states()).isEqualTo(once.states());
        assertThat(Ramparts.plan(recipe).grid()).isEqualTo(Ramparts.plan(recipe).grid());
        assertThat(new WallTowerGenerator().generate(recipe)).isEqualTo(new WallTowerGenerator().generate(recipe));
    }

    @Test
    void the_walk_comes_in_at_a_door_on_each_side_the_wall_comes_from() {
        for (var palette : List.of("oak", "oak_stone", "birch_brick", "sandstone")) {
            for (int size = WallTowerGenerator.MIN_SIZE; size <= WallTowerGenerator.MAX_SIZE; size++) {
                for (int floors = 1; floors <= WallTowerGenerator.MAX_FLOORS; floors++) {
                    var recipe = Ramparts.tower(size, size + (size < WallTowerGenerator.MAX_SIZE ? 1 : 0), floors, palette,
                            size * 13L + floors);
                    var plan = Ramparts.plan(recipe);
                    var grid = plan.grid();
                    var shaft = Ramparts.towerShaft(recipe);
                    var what = recipe.id() + "\n" + grid.render();
                    var doors = WallTowerGenerator.walkDoors(plan);

                    assertThat(doors).as(what).hasSize(2);
                    assertThat(doors).extracting(Anchor::facing).containsExactlyInAnyOrder(Facing.NORTH, Facing.SOUTH);
                    for (var door : doors) {
                        assertThat(door.y()).isEqualTo(Walls.RAMPART + 1);
                        assertThat(door.x()).as(what).isEqualTo(shaft.midX());
                        assertThat(grid.role(door.x(), door.y(), door.z())).isEqualTo(Role.DOOR_LOWER);
                        // From the door to the grid's edge a stretch of wall, RAMPART high, its top free to walk.
                        for (int z = door.z() + door.facing().dz(); z >= 0 && z < grid.depth(); z += door.facing().dz()) {
                            for (int y = 1; y <= Walls.RAMPART; y++) {
                                assertThat(grid.role(door.x(), y, z).solid()).as(what).isTrue();
                            }
                            assertThat(Ramparts.open(grid, door.x(), Walls.RAMPART + 1, z)).as(what).isTrue();
                            assertThat(Ramparts.open(grid, door.x(), Walls.RAMPART + 2, z)).as(what).isTrue();
                        }
                    }
                }
            }
        }
    }

    @Test
    void the_stair_leads_from_the_door_at_the_foot_to_both_doors_onto_the_walk_and_to_the_top() {
        for (int size = WallTowerGenerator.MIN_SIZE; size <= WallTowerGenerator.MAX_SIZE; size++) {
            for (int floors = 1; floors <= WallTowerGenerator.MAX_FLOORS; floors++) {
                for (long seed = 0; seed < 4; seed++) {
                    var recipe = Ramparts.tower(size, size, floors, "oak_stone", seed);
                    var plan = Ramparts.plan(recipe);
                    var grid = plan.grid();
                    var what = recipe.id() + "\n" + grid.render();
                    var foot = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
                    var outside = new int[] {foot.x() + 1, 1, foot.z()};

                    assertThat(foot.facing()).isEqualTo(Facing.EAST);
                    assertThat(foot.y()).isEqualTo(1);
                    for (var door : WallTowerGenerator.walkDoors(plan)) {
                        var inside = new int[] {door.x() - door.facing().dx(), door.y(), door.z() - door.facing().dz()};
                        assertThat(Ramparts.villagerWalks(grid, outside, inside)).as(what).isTrue();
                    }
                    var shaft = Ramparts.towerShaft(recipe);
                    var top = Towers.STOREY * floors + 1;
                    boolean reachesTop = false;
                    for (int z = shaft.z0() + 1; z < shaft.z1(); z++) {
                        for (int x = shaft.x0() + 1; x < shaft.x1(); x++) {
                            reachesTop |= Ramparts.villagerWalks(grid, outside, new int[] {x, top, z});
                        }
                    }
                    assertThat(reachesTop).as(what).isTrue();
                }
            }
        }
    }

    @Test
    void it_stands_over_the_rampart_by_its_floors_and_its_top_overhangs_the_walls_all_round() {
        for (var palette : List.of("oak", "spruce_stone", "dark_oak_brick", "sandstone_stone")) {
            for (int floors = 1; floors <= WallTowerGenerator.MAX_FLOORS; floors++) {
                for (long seed = 0; seed < 8; seed++) {
                    var recipe = Ramparts.tower(9, 9, floors, palette, seed);
                    var grid = Ramparts.plan(recipe).grid();
                    var shaft = Ramparts.towerShaft(recipe);
                    int wallTop = Towers.wallTop(Towers.STOREY * floors);
                    var what = recipe.id() + "\n" + grid.render();

                    assertThat(wallTop).isEqualTo(Walls.RAMPART + Towers.STOREY * floors - 1);
                    assertThat(grid.role(shaft.x0(), wallTop, shaft.midZ()).solid()).as(what).isTrue();
                    // Every cell beside the walls, on every face, has the roof's eaves or the crown's corbels over it.
                    for (var out : Facing.values()) {
                        for (var cell : shaft.face(out)) {
                            int x = cell[0] + out.dx();
                            int z = cell[1] + out.dz();
                            var top = new ArrayList<Role>();
                            for (int y = wallTop; y <= wallTop + 1; y++) {
                                top.add(grid.role(x, y, z));
                            }
                            assertThat(top).as(what).containsAnyOf(Role.ROOF, Role.CORBEL);
                            if (top.getFirst() == Role.ROOF) {
                                assertThat(grid.facing(x, wallTop, z)).as(what).isEqualTo(out.rotated(2));
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    void a_hamlets_tower_is_timber_on_a_stone_foot_and_a_towns_is_masonry() {
        var wood = Ramparts.plan(Ramparts.tower(9, 9, 2, "oak", 3L)).grid();
        var stone = Ramparts.plan(Ramparts.tower(9, 9, 2, "oak_stone", 3L)).grid();

        assertThat(Houses.cells(wood, Role.WALL)).isNotEmpty();
        assertThat(Houses.cells(wood, Role.POST)).isNotEmpty();
        assertThat(Houses.cells(wood, Role.MASONRY)).allMatch(cell -> cell.y() < Walls.RAMPART);
        assertThat(Houses.cells(stone, Role.MASONRY).size()).isGreaterThan(Houses.cells(stone, Role.WALL).size());
        assertThat(Houses.cells(stone, Role.DRESSED)).isNotEmpty();
        for (var grid : List.of(wood, stone)) {
            assertThat(Houses.cells(grid, Role.WINDOW)).isNotEmpty();
            assertThat(Houses.cells(grid, Role.MASONRY_STAIR)).isNotEmpty();
            assertThat(Houses.cells(grid, Role.LANTERN)).isNotEmpty();
            assertThat(Houses.cells(grid, Role.STEP)).hasSize(Towers.STOREY * 2);
        }
    }

    @Test
    void what_it_cannot_build_it_says_why() {
        var generator = new WallTowerGenerator();

        assertThat(generator.generate(new StructureRecipe("wall_tower", 99, 9, 9, 1, 0, "oak", 1L)))
                .isInstanceOf(Outcome.Inviable.class).extracting("phase").isEqualTo(Phase.PROGRAM);
        assertThat(generator.generate(new StructureRecipe("house", WallTowerGenerator.VERSION, 9, 9, 1, 0, "oak", 1L)))
                .extracting("phase").isEqualTo(Phase.PROGRAM);
        assertThat(generator.generate(Ramparts.tower(9, 9, 1, "marble", 1L))).extracting("phase").isEqualTo(Phase.PROGRAM);
        assertThat(generator.generate(Ramparts.tower(9, 9, WallTowerGenerator.MAX_FLOORS + 1, "oak", 1L)))
                .extracting("phase").isEqualTo(Phase.PROGRAM);
        assertThat(generator.generate(Ramparts.tower(9, 9, 1, "oak", 1L).formed(1, 1))).extracting("phase")
                .isEqualTo(Phase.PROGRAM);
        assertThat(generator.generate(Ramparts.tower(WallTowerGenerator.MIN_SIZE - 1, 9, 1, "oak", 1L)))
                .extracting("phase").isEqualTo(Phase.MASSING);
        assertThat(generator.generate(Ramparts.tower(9, WallTowerGenerator.MAX_SIZE + 1, 1, "oak", 1L)))
                .extracting("phase").isEqualTo(Phase.MASSING);
        assertThat(Structures.generator(WallTowerGenerator.TYPE)).containsInstanceOf(WallTowerGenerator.class);
        assertThat(Structures.emit(Ramparts.tower(9, 9, 1, "oak", 1L).id())).isPresent();
    }
}
