package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The tavern (decision tavernas-e-mercenarios §3): a house of two floors whose ground floor is the
 * taproom, with a bar of barrels behind a counter and its keeper's place between them, tables with
 * chairs, and rooms upstairs.
 */
class TavernGeneratorTest {

    private static final List<AgentProfile> EVERYONE = List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER);
    private static final List<String> PALETTES = List.of("oak", "spruce_stone", "birch_brick", "acacia", "sandstone",
            "dark_oak_stone");
    private static final int SEEDS = 4;

    static StructurePlan plan(int width, int depth, String palette, long seed) {
        var outcome = Structures.generate(new StructureRecipe(TavernGenerator.TYPE, TavernGenerator.VERSION, width, depth,
                TavernGenerator.FLOORS, 3, palette, seed));
        if (outcome instanceof Outcome.Built built) {
            return built.plan();
        }
        throw new AssertionError("no tavern " + width + "x" + depth + " " + palette + " seed " + seed + ": " + outcome);
    }

    private static boolean taproom(Grid grid, Houses.Cell cell) {
        return cell.y() == 1 && grid.role(cell.x(), 0, cell.z()) == Role.FLOOR;
    }

    @Test
    void every_tavern_is_sound_with_its_bar_its_keeper_its_tables_and_its_rooms() {
        int built = 0;
        for (int width = TavernGenerator.MIN_SIZE; width <= 13; width += 2) {
            for (int depth = 11; depth <= TavernGenerator.MAX_SIZE; depth += 2) {
                for (var palette : PALETTES) {
                    for (long seed = 0; seed < SEEDS; seed++) {
                        var plan = plan(width, depth, palette, seed);
                        var grid = plan.grid();
                        var what = width + "x" + depth + " " + palette + " seed " + seed;

                        assertThat(VoxelValidator.check(plan, EVERYONE)).as(what).isEmpty();
                        assertThat(grid.width()).as(what).isEqualTo(width);
                        assertThat(grid.depth()).as(what).isEqualTo(depth);
                        // The keeper's place: one, on the ground floor, a counter before it and a barrel behind.
                        var keeper = plan.anchors(Anchor.Kind.WORK_SPOT);
                        assertThat(keeper).as(what).hasSize(1);
                        var spot = keeper.getFirst();
                        assertThat(spot.y()).as(what).isEqualTo(1);
                        assertThat(grid.role(spot.x() + spot.facing().dx(), 1, spot.z() + spot.facing().dz()))
                                .as(what + " counter before the keeper").isEqualTo(Role.LEDGE);
                        assertThat(grid.role(spot.x() - spot.facing().dx(), 1, spot.z() - spot.facing().dz()))
                                .as(what + " barrel behind the keeper").isEqualTo(Role.BARREL);
                        var counter = Houses.cells(grid, Role.LEDGE).stream().filter(cell -> taproom(grid, cell)).toList();
                        assertThat(counter).as(what + " counter and tables").hasSizeGreaterThanOrEqualTo(TavernGenerator.COUNTER + 1);
                        assertThat(Houses.cells(grid, Role.BARREL).stream().filter(cell -> taproom(grid, cell)))
                                .as(what + " barrels").hasSizeGreaterThanOrEqualTo(2);
                        // At least one table, with its chairs facing it.
                        assertThat(TavernGenerator.tables(grid)).as(what + " tables").isPositive();
                        assertThat(tablesApart(grid)).as(what + " tables touching\n" + grid.render()).isTrue();
                        // Rooms for travellers upstairs.
                        assertThat(plan.anchors(Anchor.Kind.BED)).as(what).hasSize(3)
                                .allMatch(bed -> bed.y() > 1);
                        built++;
                    }
                }
            }
        }
        assertThat(built).isGreaterThan(100);
    }

    /** No table stands right beside another (each has the floor round it to itself). */
    private static boolean tablesApart(Grid grid) {
        var tables = Houses.cells(grid, Role.LEDGE).stream().filter(cell -> taproom(grid, cell))
                .filter(cell -> java.util.Arrays.stream(Facing.values()).anyMatch(side ->
                        grid.role(cell.x() + side.dx(), 1, cell.z() + side.dz()) == Role.STEP
                                && grid.facing(cell.x() + side.dx(), 1, cell.z() + side.dz()) == side))
                .toList();
        for (var one : tables) {
            for (var other : tables) {
                if (one != other && Math.max(Math.abs(one.x() - other.x()), Math.abs(one.z() - other.z())) < 2) {
                    return false;
                }
            }
        }
        return true;
    }

    @Test
    void the_same_recipe_gives_the_same_tavern_and_another_seed_another() {
        var one = plan(11, 13, "oak", 7);
        assertThat(plan(11, 13, "oak", 7)).isEqualTo(one);
        assertThat(java.util.stream.LongStream.range(0, 8).mapToObj(seed -> plan(11, 13, "oak", seed).grid()).distinct().count())
                .isGreaterThan(1);
    }

    @Test
    void a_tavern_of_another_type_or_version_or_size_is_refused() {
        assertThat(Structures.generate(new StructureRecipe(TavernGenerator.TYPE, TavernGenerator.VERSION + 1, 11, 13, 2, 3,
                "oak", 1))).isInstanceOf(Outcome.Inviable.class);
        assertThat(Structures.generate(new StructureRecipe(TavernGenerator.TYPE, TavernGenerator.VERSION, 7, 7, 2, 3,
                "oak", 1))).isInstanceOf(Outcome.Inviable.class);
        assertThat(Structures.generate(new StructureRecipe(TavernGenerator.TYPE, TavernGenerator.VERSION, 11, 13, 2, 3,
                "no_such_wood", 1))).isInstanceOf(Outcome.Inviable.class);
        assertThat(new TavernGenerator().generate(new StructureRecipe("inn", 3, 11, 13, 2, 3, "oak", 1)))
                .isInstanceOf(Outcome.Inviable.class);
    }

    @Test
    void a_village_designs_a_tavern_from_its_brief() {
        var recipe = Structures.design(new Brief(TavernGenerator.TYPE, TavernGenerator.FLOORS, 3, 9, 13, 11, 15, "spruce",
                Long.MAX_VALUE, 42L));
        assertThat(recipe).hasValueSatisfying(found -> {
            assertThat(found.type()).isEqualTo(TavernGenerator.TYPE);
            assertThat(Structures.emit(found)).isPresent();
            assertThat(Structures.anchors(found)).extracting(Anchor::kind).contains(Anchor.Kind.WORK_SPOT,
                    Anchor.Kind.ENTRANCE, Anchor.Kind.BED);
        });
    }

    @Test
    void a_chair_has_its_back_away_from_its_table() {
        var plan = plan(11, 13, "oak", 3);
        var grid = plan.grid();
        int chairs = 0;
        for (var cell : Houses.cells(grid, Role.STEP)) {
            if (!taproom(grid, cell)) {
                continue;
            }
            var facing = grid.facing(cell.x(), 1, cell.z());
            var toward = facing.rotated(2);
            if (grid.role(cell.x() + toward.dx(), 1, cell.z() + toward.dz()) == Role.LEDGE) {
                chairs++;
            }
        }
        assertThat(chairs).isGreaterThanOrEqualTo(2);
        assertThat(Facing.NORTH.rotated(2)).isEqualTo(Facing.SOUTH);
    }
}
