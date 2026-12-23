package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class FurnishingTest {

    private static final List<String> PALETTES = List.of("oak", "oak_stone", "oak_brick", "spruce", "sandstone");
    /** What the game would take for a villager's job site, or for a bed. */
    private static final Set<String> CLAIMED = Set.of("barrel", "composter", "smoker", "blast_furnace", "lectern",
            "cartography_table", "loom", "stonecutter", "grindstone", "fletching_table", "smithing_table", "cauldron",
            "brewing_stand", "bell", "lodestone");

    private static List<StructurePlan> houses() {
        var houses = new ArrayList<StructurePlan>();
        for (var palette : PALETTES) {
            for (int size = 7; size <= 15; size += 2) {
                for (int floors = 1; floors <= 2; floors++) {
                    for (long seed = 1; seed <= 6; seed++) {
                        var recipe = new StructureRecipe(HouseGenerator.TYPE, HouseGenerator.VERSION, size, Math.min(15, size + 2),
                                floors, floors, palette, seed);
                        if (Structures.generate(recipe) instanceof Outcome.Built built) {
                            houses.add(built.plan());
                        }
                    }
                }
            }
        }
        assertThat(houses).hasSizeGreaterThan(150);
        return houses;
    }

    /** Houses with more beds than a storey sleeps in one room: where the pass has rooms to divide. */
    private static List<StructurePlan> crowded() {
        var houses = new ArrayList<StructurePlan>();
        for (var palette : PALETTES) {
            for (int size = 7; size <= 13; size += 2) {
                for (long seed = 1; seed <= 8; seed++) {
                    var recipe = new StructureRecipe(HouseGenerator.TYPE, HouseGenerator.VERSION, size, size + 2, 2, 4, palette, seed);
                    if (Structures.generate(recipe) instanceof Outcome.Built built) {
                        houses.add(built.plan());
                    }
                }
            }
        }
        assertThat(houses).hasSizeGreaterThan(100);
        return houses;
    }

    private static List<StructurePlan> taverns() {
        var taverns = new ArrayList<StructurePlan>();
        for (var palette : PALETTES) {
            for (int size = 9; size <= 13; size += 2) {
                for (int floors = 1; floors <= 2; floors++) {
                    for (long seed = 1; seed <= 6; seed++) {
                        var recipe = new StructureRecipe(TavernGenerator.TYPE, TavernGenerator.VERSION, size, size + 2, floors,
                                2 * floors, palette, seed);
                        if (Structures.generate(recipe) instanceof Outcome.Built built) {
                            taverns.add(built.plan());
                        }
                    }
                }
            }
        }
        assertThat(taverns).hasSizeGreaterThan(100);
        return taverns;
    }

    private static List<int[]> cells(Grid grid, Role role) {
        var cells = new ArrayList<int[]>();
        for (int y = 0; y < grid.height(); y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    if (grid.role(x, y, z) == role) {
                        cells.add(new int[] {x, y, z});
                    }
                }
            }
        }
        return cells;
    }

    /** Those of the role that stand in the room: on its floor, or at the edge of it. */
    private static List<int[]> in(Grid grid, Furnishing.Room room, Role role) {
        return cells(grid, role).stream()
                .filter(cell -> cell[1] == room.y && room.cells.stream()
                        .anyMatch(spot -> Math.abs(spot.x() - cell[0]) + Math.abs(spot.z() - cell[2]) <= 1))
                .toList();
    }

    private static long standing(Grid grid, Furnishing.Room room, Role role) {
        return in(grid, room, role).size();
    }

    private static boolean beside(Grid grid, int[] cell, Role role) {
        for (var side : Facing.values()) {
            if (grid.role(cell[0] + side.dx(), cell[1], cell[2] + side.dz()) == role) {
                return true;
            }
        }
        return false;
    }

    @Test
    void no_furnishing_is_a_job_site_or_a_bed_in_any_palette() {
        for (var wood : Palettes.WOODS) {
            for (var tier : Palettes.Tier.values()) {
                var palette = Palettes.find(Palettes.key(wood, tier)).orElseThrow();
                for (var role : Furnishing.PIECES) {
                    var block = palette.block(role).path();
                    assertThat(CLAIMED).as(role + " in " + palette.key()).doesNotContain(block);
                    assertThat(block).as(role + " in " + palette.key()).doesNotEndWith("_bed");
                }
            }
        }
    }

    @Test
    void every_house_is_furnished_and_the_beds_stay_where_the_shell_put_them() {
        for (var plan : houses()) {
            var what = plan.recipe().id() + "\n" + plan.grid().render();
            var shell = ((Outcome.Built) new HouseGenerator().shell(plan.recipe())).plan();

            assertThat(plan.anchors()).as(what).isEqualTo(shell.anchors());
            assertThat(Measures.of(plan).get(Measures.FURNISHINGS)).as(what).isGreaterThanOrEqualTo(3);
            assertThat(Measures.of(plan).get(Measures.FREE_FLOOR)).as(what).isGreaterThanOrEqualTo(Furnishing.ROOM_TO_WALK);
            assertThat(VoxelValidator.check(plan, List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER))).as(what).isEmpty();
            // What the shell built is still there: the pass only stands things on floor that was free.
            var grid = plan.grid();
            for (int y = 0; y < grid.height(); y++) {
                for (int z = 0; z < grid.depth(); z++) {
                    for (int x = 0; x < grid.width(); x++) {
                        var before = shell.grid().role(x, y, z);
                        if (before != Role.CLEAR) {
                            assertThat(grid.role(x, y, z)).as(what).isEqualTo(before);
                        } else {
                            assertThat(grid.role(x, y, z)).as(what).matches(role -> role == Role.CLEAR || Furnishing.PIECES.contains(role));
                        }
                    }
                }
            }
        }
    }

    /**
     * The pass gives the structure back as it was if what it put breaks one of its checks, so a
     * mistake of the pass shows as a house with nothing in it, not as a flaw. None is left so: a
     * crowded house keeps a way to every bed, and what a tavern's oven wears hangs from a wall.
     */
    @Test
    void no_crowded_house_and_no_tavern_is_left_a_bare_box() {
        for (var plan : crowded()) {
            var what = plan.recipe().id() + "\n" + plan.grid().render();
            assertThat(Measures.of(plan).get(Measures.FURNISHINGS)).as(what).isGreaterThanOrEqualTo(3);
            assertThat(Measures.of(plan).get(Measures.FREE_FLOOR)).as(what).isGreaterThanOrEqualTo(Furnishing.ROOM_TO_WALK);
        }
        for (var plan : taverns()) {
            var what = plan.recipe().id() + "\n" + plan.grid().render();
            // What only the pass puts: the tavern's own tables and seats are there before it.
            assertThat(cells(plan.grid(), Role.CHEST).size() + cells(plan.grid(), Role.HEARTH).size()
                    + cells(plan.grid(), Role.FURNACE).size()).as(what).isPositive();
            assertThat(VoxelValidator.check(plan, List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER))).as(what).isEmpty();
        }
    }

    @Test
    void a_wall_of_boards_has_a_door_one_walks_through_and_a_light_in_every_bedroom() {
        int dividedTaverns = 0;
        int dividedHouses = 0;
        var taverns = taverns();
        var all = new ArrayList<>(taverns);
        all.addAll(crowded());
        for (var plan : all) {
            var grid = plan.grid();
            var what = plan.recipe().id() + "\n" + grid.render();
            var doors = cells(grid, Role.INNER_DOOR_LOWER);
            assertThat(doors.isEmpty()).as(what).isEqualTo(cells(grid, Role.PARTITION).isEmpty());
            if (doors.isEmpty()) {
                continue;
            }
            dividedTaverns += plan.recipe().type().equals(TavernGenerator.TYPE) ? 1 : 0;
            dividedHouses += plan.recipe().type().equals(HouseGenerator.TYPE) ? 1 : 0;
            for (var door : doors) {
                var through = grid.facing(door[0], door[1], door[2]);
                assertThat(grid.role(door[0], door[1] + 1, door[2])).as(what).isEqualTo(Role.INNER_DOOR_UPPER);
                for (var side : List.of(through, through.rotated(2))) {
                    assertThat(grid.role(door[0] + side.dx(), door[1], door[2] + side.dz()).matter()).as(what).isEqualTo(Role.Matter.OPEN);
                }
            }
            // The boards go up to what is over them: no gap to look through over the wall.
            for (var board : cells(grid, Role.PARTITION)) {
                assertThat(grid.role(board[0], board[1] + 1, board[2])).as(what).isNotEqualTo(Role.CLEAR);
            }
            // A house's wall leaves sleepers on both sides of it; a tavern's may shut all its guests off the landing.
            boolean house = plan.recipe().type().equals(HouseGenerator.TYPE);
            var slept = Furnishing.rooms(plan).stream().filter(room -> room.y == doors.getFirst()[1] && !room.beds.isEmpty()).toList();
            assertThat(slept).as(what).hasSizeGreaterThanOrEqualTo(house ? 2 : 1);
            for (var room : slept) {
                assertThat(room.cells.stream().filter(spot -> grid.role(spot.x(), room.y, spot.z()) == Role.LIGHT)).as(what).isNotEmpty();
            }
        }
        // Every guest has a room where the storey has the floor for it; a house only where its beds leave a wall room.
        assertThat(dividedTaverns * 10).isGreaterThanOrEqualTo(taverns.size() * 8);
        assertThat(dividedHouses).isGreaterThanOrEqualTo(10);
    }

    /**
     * The boards of a wall stand on floor that was walked on, and the pass takes them out of what
     * is left: the tightest tavern there is (nine wide, a room for each of six guests) is not
     * furnished past its share.
     */
    @Test
    void a_wall_of_boards_is_counted_in_the_floor_left_to_walk_on() {
        int divided = 0;
        for (var palette : PALETTES) {
            for (long seed = 1; seed <= 10; seed++) {
                var recipe = new StructureRecipe(TavernGenerator.TYPE, TavernGenerator.VERSION, 9, 11, 1, 6, palette, seed);
                var plan = ((Outcome.Built) Structures.generate(recipe)).plan();
                divided += cells(plan.grid(), Role.PARTITION).isEmpty() ? 0 : 1;
                assertThat(Measures.of(plan).get(Measures.FREE_FLOOR)).as(recipe.id() + "\n" + plan.grid().render())
                        .isGreaterThanOrEqualTo(Furnishing.ROOM_TO_WALK);
            }
        }
        assertThat(divided).isGreaterThanOrEqualTo(10);
    }

    /**
     * A bedroom keeps what its sleepers own: a chest at the foot of a bed or a table at its head,
     * and where neither has room (beds side by side with the wall at their heads: a chest at a
     * foot would shut one of them in) one chest by a wall for them all. So it is behind a wall of
     * boards too, whose door is the room's way in. Never more chests than beds.
     */
    @Test
    void a_bedroom_keeps_a_chest_by_the_wall_where_no_bed_has_room_for_one() {
        int bedrooms = 0;
        int kept = 0;
        var all = new ArrayList<>(taverns());
        all.addAll(crowded());
        for (var plan : all) {
            var grid = plan.grid();
            var rooms = Furnishing.rooms(plan);
            int ground = rooms.stream().mapToInt(room -> room.y).min().orElseThrow();
            for (var room : rooms) {
                if (room.y == ground || room.beds.isEmpty()) {
                    continue;
                }
                long chests = standing(grid, room, Role.CHEST);
                assertThat(chests).as(plan.recipe().id() + "\n" + grid.render()).isLessThanOrEqualTo(room.beds.size());
                bedrooms++;
                kept += chests + standing(grid, room, Role.TABLE) > 0 ? 1 : 0;
            }
        }
        // What is left bare is a room one cell wide: anything put in it would stand in the way to the bed.
        assertThat(bedrooms).isGreaterThan(300);
        assertThat(kept * 100).isGreaterThanOrEqualTo(bedrooms * 85);
    }

    /**
     * The chest a bedroom keeps by its wall opens onto free floor: what is put after it (a writing
     * table, a case of books) does not go before it. Not so the chest at the foot of a bed, which
     * has the bed behind it and is opened from beside.
     */
    @Test
    void the_chest_by_a_bedroom_wall_opens_onto_free_floor() {
        int chests = 0;
        var all = new ArrayList<>(crowded());
        // The widest taverns, in every tier: where a guest's room has the wall for a table and a case of books too.
        for (var palette : PALETTES) {
            for (int beds = 2; beds <= 4; beds += 2) {
                for (long seed = 1; seed <= 10; seed++) {
                    var recipe = new StructureRecipe(TavernGenerator.TYPE, TavernGenerator.VERSION, 13, 15, 1, beds, palette, seed);
                    all.add(((Outcome.Built) Structures.generate(recipe)).plan());
                }
            }
        }
        for (var plan : all) {
            var grid = plan.grid();
            var rooms = Furnishing.rooms(plan);
            int ground = rooms.stream().mapToInt(room -> room.y).min().orElseThrow();
            for (var room : rooms) {
                if (room.y == ground || room.beds.isEmpty()) {
                    continue;
                }
                for (var chest : in(grid, room, Role.CHEST)) {
                    var front = grid.facing(chest[0], chest[1], chest[2]);
                    if (!grid.role(chest[0] - front.dx(), chest[1], chest[2] - front.dz()).solid()) {
                        continue;
                    }
                    chests++;
                    assertThat(grid.role(chest[0] + front.dx(), chest[1], chest[2] + front.dz()).matter())
                            .as(plan.recipe().id() + " chest at " + chest[0] + " " + chest[1] + " " + chest[2] + "\n" + grid.render())
                            .isEqualTo(Role.Matter.OPEN);
                }
            }
        }
        assertThat(chests).isGreaterThan(50);
    }

    @Test
    void nothing_stands_inside_the_door_nor_at_the_foot_of_the_stairs() {
        for (var plan : houses()) {
            var grid = plan.grid();
            var what = plan.recipe().id() + "\n" + grid.render();
            var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
            var in = door.facing().rotated(2);
            for (int step = 1; step <= 2; step++) {
                assertThat(grid.role(door.x() + step * in.dx(), 1, door.z() + step * in.dz()).matter()).as(what)
                        .isEqualTo(Role.Matter.OPEN);
            }
            for (var stair : cells(grid, Role.STEP)) {
                for (var side : Facing.values()) {
                    var beside = grid.role(stair[0] + side.dx(), stair[1], stair[2] + side.dz());
                    assertThat(beside.matter() == Role.Matter.FURNITURE && Furnishing.PIECES.contains(beside)).as(what).isFalse();
                }
            }
        }
    }

    @Test
    void a_hearth_lies_before_the_chimney_with_air_over_it_and_is_not_lit() {
        int hearths = 0;
        for (var plan : houses()) {
            var grid = plan.grid();
            var what = plan.recipe().id() + "\n" + grid.render();
            for (var hearth : cells(grid, Role.HEARTH)) {
                hearths++;
                assertThat(hearth[1]).as(what).isEqualTo(1);
                assertThat(beside(grid, hearth, Role.CHIMNEY)).as(what).isTrue();
                assertThat(grid.role(hearth[0], 2, hearth[2])).as(what).isEqualTo(Role.CLEAR);
            }
            if (Palettes.find(plan.recipe().palette()).orElseThrow().flatRoofed()) {
                // No chimney under a flat roof: a closed oven instead of an open hearth.
                assertThat(cells(grid, Role.HEARTH)).as(what).isEmpty();
                assertThat(cells(grid, Role.FURNACE)).as(what).isNotEmpty();
            }
        }
        assertThat(hearths).isGreaterThan(80);
        assertThat(Palettes.find("oak").orElseThrow().state(Role.HEARTH, Facing.NORTH)).isEqualTo("minecraft:campfire[lit=false]");
    }

    @Test
    void a_table_has_a_seat_beside_it_unless_it_stands_at_the_head_of_a_bed() {
        int tables = 0;
        for (var plan : houses()) {
            var grid = plan.grid();
            for (var table : cells(grid, Role.TABLE)) {
                tables++;
                assertThat(beside(grid, table, Role.SEAT) || beside(grid, table, Role.TABLE) || beside(grid, table, Role.BED_HEAD))
                        .as(plan.recipe().id() + "\n" + grid.render()).isTrue();
            }
            for (var seat : cells(grid, Role.SEAT)) {
                assertThat(beside(grid, seat, Role.TABLE)).as(plan.recipe().id() + "\n" + grid.render()).isTrue();
            }
        }
        assertThat(tables).isGreaterThan(150);
    }

    @Test
    void a_richer_tier_is_better_furnished() {
        double wood = 0;
        double stone = 0;
        double brick = 0;
        for (var plan : houses()) {
            double pieces = Measures.of(plan).get(Measures.FURNISHINGS);
            switch (plan.recipe().palette()) {
                case "oak" -> wood += pieces;
                case "oak_stone" -> stone += pieces;
                case "oak_brick" -> brick += pieces;
                default -> {
                }
            }
        }
        assertThat(stone).isGreaterThan(wood * 1.15);
        assertThat(brick).isGreaterThan(stone * 1.05);
        assertThat(wood).isGreaterThan(0);
    }

    @Test
    void the_same_recipe_is_furnished_the_same_way() {
        var recipe = new StructureRecipe(HouseGenerator.TYPE, HouseGenerator.VERSION, 11, 13, 2, 4, "oak_stone", 2L);
        var once = ((Outcome.Built) Structures.generate(recipe)).plan();
        var again = ((Outcome.Built) Structures.generate(recipe)).plan();

        assertThat(again.grid()).isEqualTo(once.grid());
        assertThat(Furnishing.rooms(once)).hasSize(2);
    }
}
