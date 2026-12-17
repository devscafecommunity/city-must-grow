package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class StorehouseGeneratorTest {

    private static final List<AgentProfile> EVERYONE = List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER);
    private static final List<String> PALETTES = List.of("oak", "spruce_stone", "dark_oak_brick", "birch", "sandstone",
            "cherry_stone", "acacia_brick", "sandstone_brick");

    static StructureRecipe recipe(int width, int depth, int floors, String palette, long seed) {
        return new StructureRecipe(StorehouseGenerator.TYPE, StorehouseGenerator.VERSION, width, depth, floors, 0, palette,
                seed);
    }

    static StructurePlan plan(int width, int depth, int floors, long seed) {
        return plan(recipe(width, depth, floors, Palettes.DEFAULT, seed));
    }

    static StructurePlan plan(StructureRecipe recipe) {
        var outcome = Structures.generate(recipe);
        if (outcome instanceof Outcome.Built built) {
            return built.plan();
        }
        throw new AssertionError("no storehouse for " + recipe + ": " + outcome);
    }

    /** Drawn once for the whole class: every test looks at all of them. */
    private static List<StructurePlan> every;

    /** Every storehouse that may be asked for: both floors, both turns, every size, a few seeds and palettes each. */
    private static synchronized List<StructurePlan> every() {
        if (every == null) {
            every = drawEvery();
        }
        return every;
    }

    private static List<StructurePlan> drawEvery() {
        var plans = new ArrayList<StructurePlan>();
        for (int span = StorehouseGenerator.MIN_SIZE; span <= StorehouseGenerator.MAX_SPAN; span++) {
            for (int length = Math.max(span, StorehouseGenerator.MIN_LENGTH); length <= StorehouseGenerator.MAX_SIZE; length++) {
                for (int floors = 1; floors <= StorehouseGenerator.MAX_FLOORS; floors++) {
                    if (floors == 2 && (length < StorehouseGenerator.STOREYED_FROM || span < StorehouseGenerator.STOREYED_SPAN)) {
                        continue;
                    }
                    for (long seed = 0; seed < 3; seed++) {
                        var palette = PALETTES.get((int) ((span * 7 + length * 3 + seed) % PALETTES.size()));
                        boolean turned = (span + length + seed) % 2 == 0;
                        long drawn = seed * 7_919 + span * 31L + length;
                        plans.add(plan(turned ? recipe(length, span, floors, palette, drawn)
                                : recipe(span, length, floors, palette, drawn)));
                    }
                }
            }
        }
        return plans;
    }

    private static String what(StructurePlan plan) {
        return plan.recipe() + "\n" + plan.grid().render();
    }

    @Test
    void every_size_floor_count_palette_and_seed_gives_a_sound_storehouse_of_that_size() {
        var plans = every();

        assertThat(plans).hasSizeGreaterThan(300);
        for (var plan : plans) {
            var grid = plan.grid();
            var what = what(plan);
            assertThat(VoxelValidator.check(plan, EVERYONE)).as(what).isEmpty();
            assertThat(grid.width()).as(what).isEqualTo(plan.recipe().width());
            assertThat(grid.depth()).as(what).isEqualTo(plan.recipe().depth());
            assertThat(plan.anchors(Anchor.Kind.ENTRANCE)).as(what).hasSize(1);
            assertThat(plan.anchors(Anchor.Kind.BED)).as(what).isEmpty();
            assertThat(Houses.cells(grid, Role.BED_FOOT)).as(what).isEmpty();
            // A pair of cart doors, and a side door where there is a porch to open onto.
            boolean porch = !Houses.cells(grid, Role.DECK).isEmpty();
            assertThat(Houses.cells(grid, Role.DOOR_LOWER)).as(what).hasSize(porch ? 3 : 2);
            assertThat(Houses.cells(grid, Role.DOOR_UPPER)).as(what).hasSize(porch ? 3 : 2);
            assertThat(Houses.cells(grid, Role.HAY)).as(what).isNotEmpty();
            assertThat(Houses.cells(grid, Role.BARREL)).as(what).isNotEmpty();
            assertThat(plan.anchors(Anchor.Kind.STORAGE)).as(what).isNotEmpty()
                    .allMatch(store -> grid.role(store.x(), store.y(), store.z()) == Role.BARREL);
            assertThat(plan.anchors(Anchor.Kind.LIGHT)).as(what).isNotEmpty()
                    .allMatch(light -> grid.role(light.x(), light.y(), light.z()) == Role.LANTERN);
        }
    }

    @Test
    void the_same_recipe_gives_the_same_storehouse() {
        var recipe = recipe(13, 19, 2, "spruce_stone", 42L);

        var once = Structures.emit(recipe).orElseThrow();
        var again = Structures.emit(recipe).orElseThrow();

        assertThat(again.blueprint()).isEqualTo(once.blueprint());
        assertThat(again.states()).isEqualTo(once.states());
        assertThat(plan(recipe).grid()).isEqualTo(plan(recipe).grid());
        assertThat(plan(recipe).anchors()).isEqualTo(plan(recipe).anchors());
    }

    @Test
    void seeds_give_many_different_storehouses() {
        var stores = new TreeSet<String>();
        LongStream.range(0, 60).forEach(seed -> stores.add(plan(13, 17, 1, seed).grid().render()));

        assertThat(stores).hasSizeGreaterThan(30);
    }

    @Test
    void the_cart_doors_are_a_pair_in_a_gable_end_under_a_dressed_lintel_with_paving_before_them() {
        for (var plan : every()) {
            var grid = plan.grid();
            var what = what(plan);
            var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
            var out = door.facing();
            assertThat(out).as(what).isEqualTo(plan.front());
            assertThat(grid.role(door.x(), 1, door.z())).as(what).isEqualTo(Role.DOOR_LOWER);
            assertThat(grid.facing(door.x(), 1, door.z())).as(what).isEqualTo(out.rotated(2));
            // Its twin stands beside it, the lintel over both, the land before them paved and open.
            var aside = grid.role(door.x() + out.rotated(1).dx(), 1, door.z() + out.rotated(1).dz()) == Role.DOOR_LOWER
                    ? out.rotated(1) : out.rotated(3);
            int twinX = door.x() + aside.dx();
            int twinZ = door.z() + aside.dz();
            assertThat(grid.role(twinX, 1, twinZ)).as(what).isEqualTo(Role.DOOR_LOWER);
            assertThat(grid.role(door.x(), 3, door.z())).as(what).isEqualTo(Role.DRESSED);
            assertThat(grid.role(twinX, 3, twinZ)).as(what).isEqualTo(Role.DRESSED);
            assertThat(grid.role(door.x() + out.dx(), 0, door.z() + out.dz())).as(what).isEqualTo(Role.PAVING);
            assertThat(grid.role(door.x() + out.dx(), 1, door.z() + out.dz()).matter()).as(what).isEqualTo(Role.Matter.OPEN);
            assertThat(grid.role(door.x() + out.dx(), 2, door.z() + out.dz()).matter()).as(what).isEqualTo(Role.Matter.OPEN);
            // The ridge runs away from the doors: they are in a gable end.
            assertThat(Houses.cells(grid, Role.ROOF)).as(what)
                    .allMatch(step -> grid.facing(step.x(), step.y(), step.z()).dx() * out.dx()
                            + grid.facing(step.x(), step.y(), step.z()).dz() * out.dz() == 0);
        }
    }

    @Test
    void the_roof_overhangs_the_walls_on_every_side() {
        for (var plan : every()) {
            var grid = plan.grid();
            var what = what(plan);
            var covers = EnumSet.of(Role.ROOF, Role.RIDGE, Role.AWNING);
            // On each edge of the lot the roof (or the porch's) runs out over air: no wall stands flush under it.
            for (var edge : Facing.values()) {
                var edgeRoof = new ArrayList<Houses.Cell>();
                for (var role : covers) {
                    Houses.cells(grid, role).stream().filter(cell -> onEdge(grid, cell, edge)).forEach(edgeRoof::add);
                }
                assertThat(edgeRoof).as(edge + " edge in " + what).isNotEmpty();
                assertThat(edgeRoof).as(edge + " edge in " + what)
                        .allMatch(cell -> grid.role(cell.x(), cell.y() - 1, cell.z()).matter() == Role.Matter.OPEN);
            }
            // No wall of the hall, the frame or the gables stands on the edge of the lot.
            for (var role : List.of(Role.WALL, Role.GABLE, Role.CORBEL, Role.DOOR_LOWER, Role.WINDOW)) {
                assertThat(Houses.cells(grid, role)).as(role + " in " + what)
                        .noneMatch(cell -> cell.x() == 0 || cell.z() == 0 || cell.x() == grid.width() - 1
                                || cell.z() == grid.depth() - 1);
            }
        }
    }

    private static boolean onEdge(Grid grid, Houses.Cell cell, Facing edge) {
        return switch (edge) {
            case NORTH -> cell.z() == 0;
            case SOUTH -> cell.z() == grid.depth() - 1;
            case WEST -> cell.x() == 0;
            case EAST -> cell.x() == grid.width() - 1;
        };
    }

    @Test
    void it_is_more_than_a_box_a_battered_footing_buttresses_corbelled_jetties_and_many_materials() {
        for (var plan : every()) {
            var grid = plan.grid();
            var what = what(plan);
            // The footing's steps run round the foot of the walls, at the level of the doors' foot.
            assertThat(Houses.cells(grid, Role.MASONRY_STAIR)).as(what).anyMatch(cell -> cell.y() == 1);
            // Every corbel juts out of the stone with a jettied frame standing on it.
            var corbels = Houses.cells(grid, Role.CORBEL);
            assertThat(corbels).as(what).isNotEmpty().allMatch(corbel -> {
                var back = grid.facing(corbel.x(), corbel.y(), corbel.z());
                var into = grid.role(corbel.x() + back.dx(), corbel.y(), corbel.z() + back.dz());
                var over = grid.role(corbel.x(), corbel.y() + 1, corbel.z());
                return (into == Role.MASONRY || into == Role.DRESSED || into == Role.CORBEL) && over.solid();
            });
            // Dressed stone at the corners, from the footing to the top of the stone.
            assertThat(Houses.cells(grid, Role.DRESSED).size()).as(what).isGreaterThanOrEqualTo(4 * 4);
            // Stone, frame, planks, roof, glass, hay, barrels, doors, lanterns at the least.
            var roles = new LinkedHashSet<Role>();
            for (int y = 0; y < grid.height(); y++) {
                for (int z = 0; z < grid.depth(); z++) {
                    for (int x = 0; x < grid.width(); x++) {
                        roles.add(grid.role(x, y, z));
                    }
                }
            }
            assertThat(roles).as(what).contains(Role.MASONRY, Role.DRESSED, Role.MASONRY_STAIR, Role.CORBEL, Role.BEAM,
                    Role.GABLE, Role.ROOF, Role.WINDOW, Role.HAY, Role.BARREL, Role.LANTERN, Role.DOOR_LOWER);
            assertThat(roles.size()).as(what).isGreaterThanOrEqualTo(19);
        }
        // Long walls get buttresses at their beat.
        assertThat(plan(13, 17, 1, 1L).grid()).satisfies(grid -> assertThat(Houses.cells(grid, Role.MASONRY_STAIR))
                .anyMatch(cell -> cell.y() > 1));
    }

    @Test
    void a_wide_hall_of_one_floor_raises_a_knee_wall_of_timber_on_its_stone() {
        for (long seed = 0; seed < 20; seed++) {
            var narrow = plan(StorehouseGenerator.KNEE_FROM - 1, 15, 1, seed).grid();
            var wide = plan(StorehouseGenerator.KNEE_FROM, 15, 1, seed).grid();

            assertThat(Houses.cells(narrow, Role.WALL)).as(narrow.render()).isEmpty();
            assertThat(Houses.cells(wide, Role.WALL)).as(wide.render()).isNotEmpty();
            // Under the knee wall there are no boards: the hall is open to the roof.
            int stone = Houses.cells(wide, Role.MASONRY).stream().mapToInt(Houses.Cell::y).max().orElseThrow();
            assertThat(Houses.cells(wide, Role.FLOOR)).allMatch(floor -> floor.y() <= 1);
            assertThat(Houses.cells(wide, Role.WALL)).allMatch(wall -> wall.y() > stone);
        }
    }

    @Test
    void a_porch_runs_along_a_long_wall_under_a_lean_to_on_posts_with_a_side_door_onto_it() {
        int porches = 0;
        for (long seed = 0; seed < 60; seed++) {
            var plan = plan(13, 17, 1 + (int) (seed % 2), seed);
            var grid = plan.grid();
            var deck = Houses.cells(grid, Role.DECK);
            if (deck.isEmpty()) {
                continue;
            }
            porches++;
            var what = what(plan);
            var front = plan.front();
            // Along a long wall: the boards run the way the doors look.
            long across = deck.stream().map(cell -> front.dx() == 0 ? cell.x() : cell.z()).distinct().count();
            assertThat(across).as(what).isEqualTo(2);
            assertThat(deck).as(what).allMatch(cell -> cell.y() == 0);
            // A lean-to over every board, stepping down away from the wall, on posts standing on the boards.
            var awning = Houses.cells(grid, Role.AWNING);
            assertThat(awning).as(what).isNotEmpty();
            for (var board : deck) {
                assertThat(awning).as(what).anyMatch(step -> step.x() == board.x() && step.z() == board.z());
            }
            assertThat(deck.stream().filter(cell -> grid.role(cell.x(), 1, cell.z()) == Role.POST).count()).as(what)
                    .isGreaterThanOrEqualTo(3);
            // A side door opens onto it.
            assertThat(Houses.cells(grid, Role.DOOR_LOWER)).as(what).anyMatch(door -> {
                var out = grid.facing(door.x(), 1, door.z()).rotated(2);
                return grid.role(door.x() + out.dx(), 0, door.z() + out.dz()) == Role.DECK;
            });
        }
        assertThat(porches).isBetween(20, 59);
        // Not where the hall would be left too narrow.
        assertThat(LongStream.range(0, 30).mapToObj(seed -> plan(10, 15, 1, seed).grid()))
                .allMatch(grid -> Houses.cells(grid, Role.DECK).isEmpty());
    }

    @Test
    void the_aisle_from_the_cart_doors_to_the_far_gable_is_kept_clear() {
        for (var plan : every()) {
            var grid = plan.grid();
            var what = what(plan);
            var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
            var in = door.facing().rotated(2);
            // Walk the ground floor from inside the doors, around the stores, to the row inside the far gable.
            var start = new Houses.Cell(door.x() + in.dx(), 1, door.z() + in.dz());
            var reached = new LinkedHashSet<Houses.Cell>();
            var queue = new ArrayDeque<Houses.Cell>();
            reached.add(start);
            queue.add(start);
            int farthest = 0;
            while (!queue.isEmpty()) {
                var cell = queue.poll();
                farthest = Math.max(farthest, Math.abs(cell.x() - door.x()) * Math.abs(in.dx())
                        + Math.abs(cell.z() - door.z()) * Math.abs(in.dz()));
                for (var side : Facing.values()) {
                    var next = new Houses.Cell(cell.x() + side.dx(), 1, cell.z() + side.dz());
                    if (reached.contains(next) || grid.role(next.x(), 0, next.z()) != Role.FLOOR
                            || grid.role(next.x(), 1, next.z()) != Role.CLEAR || grid.role(next.x(), 2, next.z()) != Role.CLEAR) {
                        continue;
                    }
                    reached.add(next);
                    queue.add(next);
                }
            }
            int inner = (in.dx() == 0 ? grid.depth() : grid.width()) - 6;
            assertThat(farthest).as(what).isEqualTo(inner);
            // The rows inside the doors are left for a cart to turn: no stores there.
            for (int back = 1; back <= 2; back++) {
                int x = door.x() + in.dx() * back;
                int z = door.z() + in.dz() * back;
                assertThat(grid.role(x, 1, z)).as(what).isEqualTo(Role.CLEAR);
            }
        }
    }

    @Test
    void no_floor_is_left_too_far_from_a_lantern() {
        for (var plan : every()) {
            var grid = plan.grid();
            var lanterns = Houses.cells(grid, Role.LANTERN);
            var what = what(plan);
            for (var floor : Houses.cells(grid, Role.FLOOR)) {
                // Where one can stand indoors: a floor with nothing built on it.
                if (grid.role(floor.x(), floor.y() + 1, floor.z()) != Role.CLEAR) {
                    continue;
                }
                int nearest = lanterns.stream().filter(lantern -> lantern.y() == floor.y() + 2)
                        .mapToInt(lantern -> Math.abs(lantern.x() - floor.x()) + Math.abs(lantern.z() - floor.z()))
                        .min().orElse(Integer.MAX_VALUE);
                assertThat(nearest).as("lantern near " + floor + " in " + what).isLessThanOrEqualTo(StorehouseGenerator.LIT);
            }
        }
    }

    @Test
    void a_second_floor_is_jettied_out_and_reached_by_a_flight_of_stairs() {
        for (long seed = 0; seed < 30; seed++) {
            var plan = plan(13, 17, 2, seed);
            var grid = plan.grid();
            var what = what(plan);
            var steps = Houses.cells(grid, Role.STEP);
            int deck = steps.stream().mapToInt(Houses.Cell::y).max().orElseThrow();
            // One step for each level, all turned the same way up; the boards give way over all but the last.
            assertThat(steps.stream().map(Houses.Cell::y).sorted().toList()).as(what)
                    .isEqualTo(java.util.stream.IntStream.rangeClosed(1, deck).boxed().toList());
            assertThat(steps.stream().map(step -> grid.facing(step.x(), step.y(), step.z())).distinct()).as(what).hasSize(1);
            for (var step : steps) {
                if (step.y() < deck) {
                    assertThat(grid.role(step.x(), deck, step.z())).as(what).isEqualTo(Role.CLEAR);
                }
            }
            assertThat(Houses.cells(grid, Role.FLOOR).stream().filter(cell -> cell.y() == deck)).as(what).isNotEmpty();
            // Stores and lanterns upstairs too.
            assertThat(Houses.cells(grid, Role.BARREL).stream().map(Houses.Cell::y)).as(what).contains(1, deck + 1);
            assertThat(Houses.cells(grid, Role.LANTERN).stream().map(Houses.Cell::y)).as(what).contains(deck + 2);
            // The loft hatch and its hoist over the cart doors.
            assertThat(Houses.cells(grid, Role.GATE)).as(what).hasSize(2).allMatch(gate -> gate.y() == deck + 1);
            // The upper storey's wall stands out past the stone on its long sides, over corbels.
            int stoneWest = Houses.cells(grid, Role.MASONRY).stream().filter(cell -> cell.y() >= 4)
                    .mapToInt(cell -> plan.front().dx() == 0 ? cell.x() : cell.z()).min().orElseThrow();
            int frameWest = Houses.cells(grid, Role.WALL).stream()
                    .mapToInt(cell -> plan.front().dx() == 0 ? cell.x() : cell.z()).min().orElseThrow();
            int stoneEast = Houses.cells(grid, Role.MASONRY).stream().filter(cell -> cell.y() >= 4)
                    .mapToInt(cell -> plan.front().dx() == 0 ? cell.x() : cell.z()).max().orElseThrow();
            int frameEast = Houses.cells(grid, Role.WALL).stream()
                    .mapToInt(cell -> plan.front().dx() == 0 ? cell.x() : cell.z()).max().orElseThrow();
            assertThat(frameWest < stoneWest || frameEast > stoneEast).as(what).isTrue();
        }
    }

    @Test
    void a_big_roof_carries_a_vent_on_its_ridge() {
        for (long seed = 0; seed < 20; seed++) {
            var big = plan(15, 19, 1, seed).grid();
            var small = plan(9, 13, 1, seed).grid();
            int ridge = Houses.cells(big, Role.ROOF).stream().mapToInt(Houses.Cell::y).max().orElseThrow();

            assertThat(Houses.cells(big, Role.RAIL)).as(big.render()).isNotEmpty()
                    .allMatch(rail -> big.role(rail.x(), rail.y() - 1, rail.z()).solid());
            assertThat(Houses.cells(small, Role.RAIL)).as(small.render()).isEmpty();
            assertThat(ridge).isEqualTo(big.height() - 1);
        }
    }

    @Test
    void what_is_not_a_storehouse_of_this_version_is_given_up_at_once() {
        var store = recipe(11, 15, 1, "oak", 1L);

        assertThat(Structures.generator(StorehouseGenerator.TYPE)).isPresent();
        assertThat(Structures.generate(store)).isInstanceOf(Outcome.Built.class);
        assertThat(inviable(new StructureRecipe("storehouse", 99, 11, 15, 1, 0, "oak", 1L))).isEqualTo(Phase.PROGRAM);
        assertThat(inviable(new StructureRecipe("storehouse", StorehouseGenerator.VERSION, 11, 15, 1, 0, "marble", 1L)))
                .isEqualTo(Phase.PROGRAM);
        assertThat(inviable(store.formed(3, 0))).isEqualTo(Phase.PROGRAM);
        assertThat(inviable(store.formed(1, 1))).isEqualTo(Phase.PROGRAM);
        assertThat(inviable(store.sized(8, 15))).isEqualTo(Phase.MASSING);
        assertThat(inviable(store.sized(16, 17))).isEqualTo(Phase.MASSING);
        assertThat(inviable(store.sized(11, 22))).isEqualTo(Phase.MASSING);
        assertThat(inviable(store.sized(10, 10))).isEqualTo(Phase.MASSING);
        assertThat(inviable(store.formed(2, 0).sized(11, 12))).isEqualTo(Phase.STAIRS);
        assertThat(inviable(store.formed(2, 0).sized(9, 15))).isEqualTo(Phase.STAIRS);
        assertThat(Structures.generate(store.formed(2, 0).sized(11, 13))).isInstanceOf(Outcome.Built.class);
        assertThat(Structures.emit(new StructureRecipe("storehouse", 99, 11, 15, 1, 0, "oak", 1L))).isEmpty();
        var generator = new StorehouseGenerator();
        assertThat(generator.type()).isEqualTo("storehouse");
        assertThat(generator.version()).isEqualTo(StorehouseGenerator.VERSION);
        assertThat(generator.minSize()).isEqualTo(StorehouseGenerator.MIN_SIZE);
        assertThat(generator.maxSize()).isEqualTo(StorehouseGenerator.MAX_SIZE);
    }

    @Test
    void a_village_brief_for_a_storehouse_is_answered_with_a_recipe_that_builds() {
        var brief = new Brief(StorehouseGenerator.TYPE, 1, 0, 11, 13, 15, 19, "spruce_stone", 10_000, 7L);

        var recipe = Structures.design(brief).orElseThrow();

        assertThat(recipe.type()).isEqualTo(StorehouseGenerator.TYPE);
        assertThat(Structures.emit(recipe)).isPresent();
    }

    @Test
    void its_anchors_follow_it_through_every_turn_and_mirror() {
        Set<Facing> fronts = EnumSet.noneOf(Facing.class);
        for (long seed = 0; seed < 40; seed++) {
            for (var plan : List.of(plan(13, 17, 1, seed), plan(17, 13, 1, seed))) {
                fronts.add(plan.front());
                var door = plan.anchors(Anchor.Kind.ENTRANCE).getFirst();
                assertThat(plan.grid().role(door.x(), door.y(), door.z())).isEqualTo(Role.DOOR_LOWER);
            }
        }
        assertThat(fronts).containsExactlyInAnyOrder(Facing.values());
    }

    private static Phase inviable(StructureRecipe recipe) {
        return ((Outcome.Inviable) Structures.generate(recipe)).phase();
    }
}
