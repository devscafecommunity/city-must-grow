package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.building.Facing;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class BridgeGeneratorTest {

    private static final BridgeGenerator GENERATOR = new BridgeGenerator();
    /** The shortest span each grade builds: a timber trestle, one stone arch, three grand ones. */
    private static final int[] SHORTEST = {0, 9, 11, 27};
    private static final Set<Role> WALKED = Set.of(Role.PAVING, Role.DECK, Role.STEP, Role.MASONRY_STAIR);

    private static StructureRecipe bridge(int width, int depth, int grade, String palette, long seed) {
        return new StructureRecipe(BridgeGenerator.TYPE, BridgeGenerator.VERSION, width, depth, grade, 0, palette, seed);
    }

    private static StructurePlan built(StructureRecipe recipe) {
        var outcome = GENERATOR.generate(recipe);
        assertThat(outcome).as(recipe.id().toString()).isInstanceOf(Outcome.Built.class);
        return ((Outcome.Built) outcome).plan();
    }

    /** Every grade over a spread of spans, breadths, palettes and seeds. */
    static Stream<StructureRecipe> recipes() {
        var recipes = new ArrayList<StructureRecipe>();
        var palettes = List.of("oak", "spruce_stone", "dark_oak_brick", "sandstone", "birch", "acacia_stone");
        int n = 0;
        for (int grade = BridgeGenerator.TIMBER; grade <= BridgeGenerator.GRAND; grade++) {
            for (int width = SHORTEST[grade]; width <= BridgeGenerator.MAX_SIZE; width += 3) {
                for (int depth = BridgeGenerator.minBreadth(grade); depth <= BridgeGenerator.MAX_BREADTH; depth++) {
                    n++;
                    recipes.add(bridge(width, depth, grade, palettes.get(n % palettes.size()), 7L * n + width));
                }
            }
        }
        return recipes.stream();
    }

    @Test
    void a_recipe_always_gives_the_same_bridge() {
        for (int grade = 1; grade <= 3; grade++) {
            var recipe = bridge(31, 7, grade, "oak_stone", 42L);
            var first = built(recipe);
            GENERATOR.generate(bridge(29, 6, 3, "spruce", 7L));
            var again = built(recipe);
            assertThat(again.grid()).isEqualTo(first.grid());
            assertThat(again.anchors()).isEqualTo(first.anchors());
        }
    }

    @Test
    void another_seed_may_give_another_bridge_of_the_same_kind() {
        var grids = Stream.of(1L, 2L, 3L, 4L, 5L).map(seed -> built(bridge(33, 5, 2, "oak", seed)).grid()).distinct().count();
        assertThat(grids).isGreaterThan(1);
    }

    @Test
    void every_span_from_the_shortest_of_its_grade_is_built() {
        for (int grade = 1; grade <= 3; grade++) {
            for (int width = SHORTEST[grade]; width <= BridgeGenerator.MAX_SIZE; width++) {
                for (long seed = 1; seed <= 3; seed++) {
                    built(bridge(width, BridgeGenerator.MAX_BREADTH, grade, "oak", seed));
                }
            }
            assertThat(GENERATOR.generate(bridge(SHORTEST[grade] - 1, 7, grade, "oak", 1L)))
                    .isInstanceOf(Outcome.Inviable.class);
        }
    }

    @Test
    void what_is_no_bridge_is_refused() {
        assertThat(GENERATOR.generate(new StructureRecipe("house", 1, 15, 5, 1, 0, "oak", 1L))).isInstanceOf(Outcome.Inviable.class);
        assertThat(GENERATOR.generate(new StructureRecipe("bridge", 99, 15, 5, 1, 0, "oak", 1L))).isInstanceOf(Outcome.Inviable.class);
        assertThat(GENERATOR.generate(bridge(15, 5, 1, "marble", 1L))).isInstanceOf(Outcome.Inviable.class);
        assertThat(GENERATOR.generate(new StructureRecipe("bridge", 1, 15, 5, 1, 1, "oak", 1L)))
                .as("a bridge has no beds").isInstanceOf(Outcome.Inviable.class);
        assertThat(GENERATOR.generate(bridge(31, 7, 4, "oak", 1L))).as("no fourth grade").isInstanceOf(Outcome.Inviable.class);
        assertThat(GENERATOR.generate(bridge(15, 2, 1, "oak", 1L))).isInstanceOf(Outcome.Inviable.class);
        assertThat(GENERATOR.generate(bridge(15, 8, 1, "oak", 1L))).isInstanceOf(Outcome.Inviable.class);
        assertThat(GENERATOR.generate(bridge(31, 5, 3, "oak", 1L))).as("a grand bridge is broad")
                .isInstanceOf(Outcome.Inviable.class);
        assertThat(GENERATOR.generate(bridge(BridgeGenerator.MAX_SIZE + 1, 5, 1, "oak", 1L))).isInstanceOf(Outcome.Inviable.class);
        assertThat(((Outcome.Inviable) GENERATOR.generate(bridge(5, 5, 1, "oak", 1L))).phase()).isEqualTo(Phase.MASSING);
    }

    @Test
    void the_registry_knows_bridges_and_raises_their_blueprints() {
        assertThat(Structures.generator(BridgeGenerator.TYPE)).containsInstanceOf(BridgeGenerator.class);
        for (var palette : List.of("oak", "spruce_stone", "cherry_brick", "sandstone", "sandstone_brick")) {
            for (int grade = 1; grade <= 3; grade++) {
                var recipe = bridge(31, 7, grade, palette, 3L);
                var emission = Structures.emit(recipe);
                assertThat(emission).as(recipe.id().toString()).isPresent();
                assertThat(emission.get().blueprint().bill()).isNotEmpty();
                assertThat(Structures.emit(recipe.id())).isEqualTo(emission);
            }
        }
    }

    @ParameterizedTest
    @MethodSource("recipes")
    void villagers_and_players_walk_from_bank_to_bank(StructureRecipe recipe) {
        var grid = built(recipe).grid();

        assertThat(BridgeGenerator.crossable(grid, AgentProfile.VILLAGER)).isTrue();
        assertThat(BridgeGenerator.crossable(grid, AgentProfile.PLAYER)).isTrue();
        // On the way itself, every column of it: a block to walk on and the air over it free.
        int middle = grid.depth() / 2;
        for (int x = 0; x < grid.width(); x++) {
            int top = top(grid, x, middle);
            assertThat(grid.role(x, top, middle)).as("walked at x=" + x).isIn(WALKED);
            for (int y = top + 1; y <= top + 2; y++) {
                assertThat(grid.role(x, y, middle).matter()).as("headroom at x=" + x).isEqualTo(Role.Matter.OPEN);
            }
        }
        // Both ends meet the bank: paving in place of its top block.
        assertThat(grid.role(0, BridgeGenerator.BANK, middle)).isEqualTo(Role.PAVING);
        assertThat(grid.role(grid.width() - 1, BridgeGenerator.BANK, middle)).isEqualTo(Role.PAVING);
        assertThat(grid.role(0, 0, middle)).isEqualTo(Role.GROUND);
    }

    @Test
    void a_gap_in_the_deck_is_no_way_across() {
        for (int grade = 1; grade <= 3; grade++) {
            var grid = built(bridge(31, 7, grade, "oak", 5L)).grid().copy();
            int x = grid.width() / 2;
            for (int z = 0; z < grid.depth(); z++) {
                for (int y = 1; y < grid.height(); y++) {
                    grid.set(x, y, z, Role.OUTSIDE);
                }
            }
            assertThat(BridgeGenerator.crossable(grid, AgentProfile.PLAYER)).as("grade " + grade).isFalse();
        }
    }

    @ParameterizedTest
    @MethodSource("recipes")
    void everything_stands_on_the_bed_or_the_banks(StructureRecipe recipe) {
        var plan = built(recipe);

        assertThat(VoxelValidator.check(plan, List.of())).isEmpty();
        var grid = plan.grid();
        for (var light : plan.anchors(Anchor.Kind.LIGHT)) {
            assertThat(grid.role(light.x(), light.y(), light.z())).isEqualTo(Role.LANTERN);
            assertThat(grid.role(light.x(), light.y() - 1, light.z()).solid()).as("lantern on something").isTrue();
        }
        assertThat(plan.anchors(Anchor.Kind.LIGHT)).hasSize(count(grid, Role.LANTERN)).isNotEmpty();
        assertThat(plan.anchors(Anchor.Kind.ENTRANCE)).isEmpty();
        assertThat(plan.front()).isEqualTo(Facing.EAST);
    }

    @ParameterizedTest
    @MethodSource("recipes")
    void the_river_is_left_to_flow(StructureRecipe recipe) {
        var grid = built(recipe).grid();
        for (int x : river(grid)) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int y = 0; y <= BridgeGenerator.WATER; y++) {
                    var role = grid.role(x, y, z);
                    // What stands in the water is a pier or a post, never air that would empty the river.
                    assertThat(role == Role.OUTSIDE || role.solid()).as("x=%d y=%d z=%d is %s", x, y, z, role).isTrue();
                    if (y >= 1) {
                        assertThat(role).isNotIn(Role.CLEAR, Role.GROUND);
                    }
                }
            }
        }
    }

    @ParameterizedTest
    @MethodSource("recipes")
    void the_bridge_is_the_same_seen_from_either_bank(StructureRecipe recipe) {
        var grid = built(recipe).grid();
        for (int y = 0; y < grid.height(); y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    int mirror = grid.width() - 1 - x;
                    assertThat(kind(grid, mirror, y, z)).as("x=%d y=%d z=%d", x, y, z).isEqualTo(kind(grid, x, y, z));
                }
            }
        }
    }

    @Test
    void a_trestle_stands_on_bents_at_an_even_beat() {
        for (int width = SHORTEST[1]; width <= BridgeGenerator.MAX_SIZE; width++) {
            for (long seed = 1; seed <= 4; seed++) {
                var grid = built(bridge(width, 5, 1, "spruce", seed)).grid();
                var river = river(grid);
                var supports = new ArrayList<Integer>();
                supports.add(river.getFirst() - 1);
                for (int x : river) {
                    if (grid.role(x, 0, 0) == Role.POST) {
                        supports.add(x);
                        assertThat(grid.role(x, 0, grid.depth() - 1)).isEqualTo(Role.POST);
                        assertThat(grid.role(x, BridgeGenerator.TIMBER_DECK - 1, 2)).isEqualTo(Role.BEAM);
                    }
                }
                supports.add(river.getLast() + 1);
                for (int i = 1; i < supports.size(); i++) {
                    int gap = supports.get(i) - supports.get(i - 1);
                    // Bents three or four apart, as the seed has it; five over a crossing too short to halve.
                    assertThat(gap).as("width " + width).isBetween(2, 5);
                }
                // Rails along both sides, a post over every bent.
                for (int x : river) {
                    var rail = grid.role(x, BridgeGenerator.TIMBER_DECK + 1, 0);
                    assertThat(rail).isEqualTo(supports.contains(x) ? Role.POST : Role.RAIL);
                }
            }
        }
    }

    @Test
    void stone_arches_keep_an_even_beat_on_piers_with_cutwaters() {
        for (int grade = 2; grade <= 3; grade++) {
            for (int width = SHORTEST[grade]; width <= BridgeGenerator.MAX_SIZE; width++) {
                var grid = built(bridge(width, 7, grade, "oak_stone", width)).grid();
                var runs = runs(grid);
                var spans = new ArrayList<Integer>();
                var piers = new ArrayList<Integer>();
                for (int i = 0; i < runs.size(); i++) {
                    (i % 2 == 0 ? spans : piers).add(runs.get(i));
                }
                assertThat(spans).as("width " + width).isEqualTo(spans.reversed());
                assertThat(spans).allMatch(span -> span >= BridgeGenerator.MIN_OPENING && span <= BridgeGenerator.MAX_OPENING);
                assertThat(piers).allMatch(pier -> pier == BridgeGenerator.PIER || pier == BridgeGenerator.PIER + 1);
                assertThat(piers.stream().filter(pier -> pier > BridgeGenerator.PIER)).hasSizeLessThanOrEqualTo(1);
                int widest = spans.stream().mapToInt(Integer::intValue).max().orElseThrow();
                int narrowest = spans.stream().mapToInt(Integer::intValue).min().orElseThrow();
                if (grade == 2) {
                    assertThat(widest - narrowest).as("width " + width + ": " + spans).isLessThanOrEqualTo(1);
                } else {
                    assertThat(spans).hasSizeGreaterThanOrEqualTo(3);
                    // The middle arch is the widest, by the crown's two at least over the side ones.
                    int middle = spans.get(spans.size() / 2);
                    assertThat(middle).isEqualTo(widest);
                    assertThat(middle - spans.getFirst()).isBetween(BridgeGenerator.CROWN - 1, BridgeGenerator.CROWN + 1);
                }
                cutwaters(grid);
            }
        }
    }

    @Test
    void arches_rise_to_their_crown_and_are_rounded_by_corbels() {
        for (int grade = 2; grade <= 3; grade++) {
            var grid = built(bridge(41, 6, grade, "oak", 9L)).grid();
            int z = grid.depth() / 2;
            var river = river(grid);
            int x = river.getFirst();
            while (x <= river.getLast()) {
                if (grid.role(x, 1, z) != Role.OUTSIDE) {
                    x++;
                    continue;
                }
                int from = x;
                while (grid.role(x, 1, z) == Role.OUTSIDE) {
                    x++;
                }
                var heights = new ArrayList<Integer>();
                for (int column = from; column < x; column++) {
                    int y = 1;
                    while (grid.role(column, y + 1, z) == Role.OUTSIDE) {
                        y++;
                    }
                    heights.add(y);
                }
                assertThat(heights).isEqualTo(heights.reversed());
                for (int i = 1; i <= heights.size() / 2; i++) {
                    assertThat(heights.get(i)).isGreaterThanOrEqualTo(heights.get(i - 1));
                }
                assertThat(heights.get(heights.size() / 2)).isGreaterThan(heights.getFirst());
                // Where the soffit steps up, the stone at the step is a corbel turned back to the pier.
                for (int i = 0; i < heights.size() / 2; i++) {
                    if (heights.get(i + 1) > heights.get(i)) {
                        assertThat(grid.role(from + i, heights.get(i) + 1, z)).isEqualTo(Role.CORBEL);
                        assertThat(grid.facing(from + i, heights.get(i) + 1, z)).isEqualTo(Facing.WEST);
                    }
                }
            }
        }
    }

    @Test
    void stone_bridges_have_parapets_lanterns_and_weathered_stone() {
        var stone = built(bridge(33, 5, 2, "oak_stone", 4L)).grid();
        assertThat(count(stone, Role.PARAPET)).isGreaterThan(20);
        assertThat(count(stone, Role.WEATHERED)).isGreaterThan(0);
        assertThat(count(stone, Role.DRESSED)).isGreaterThan(0);
        assertThat(count(stone, Role.CORBEL)).isGreaterThan(0);
        // A lantern at the foot of each flight at least.
        assertThat(stone.role(0, BridgeGenerator.BANK + 3, 0)).isEqualTo(Role.LANTERN);
        assertThat(stone.role(32, BridgeGenerator.BANK + 3, 4)).isEqualTo(Role.LANTERN);
    }

    @Test
    void a_grand_bridge_opens_a_refuge_with_a_lamp_post_over_every_pier() {
        for (long seed = 1; seed <= 6; seed++) {
            var plan = built(bridge(41, 7, 3, "spruce_stone", seed));
            var grid = plan.grid();
            int deck = deck(grid);
            var runs = runs(grid);
            int x = river(grid).getFirst();
            for (int i = 0; i < runs.size(); i++) {
                if (i % 2 == 1) {
                    int nose = x + runs.get(i) / 2;
                    for (int z : new int[] {0, grid.depth() - 1}) {
                        assertThat(grid.role(nose, deck + 3, z)).isEqualTo(Role.LANTERN);
                        assertThat(grid.role(nose, deck + 2, z)).isEqualTo(Role.PARAPET);
                    }
                    // The refuge: the walk spreads over the pier into the parapet's row.
                    for (int z : new int[] {1, grid.depth() - 2}) {
                        assertThat(grid.role(nose, deck, z)).isEqualTo(Role.PAVING);
                        assertThat(grid.role(nose, deck + 1, z)).isEqualTo(Role.CLEAR);
                        assertThat(grid.role(x - 1, deck + 1, z)).isEqualTo(Role.PARAPET);
                    }
                }
                x += runs.get(i);
            }
        }
    }

    @Test
    void a_grand_bridge_given_room_has_roofed_gateways() {
        int gated = 0;
        for (long seed = 1; seed <= 20; seed++) {
            var grid = built(bridge(47, 7, 3, "oak_brick", seed)).grid();
            if (count(grid, Role.ROOF) == 0) {
                continue;
            }
            gated++;
            int lintel = BridgeGenerator.BANK + 4;
            for (int x : new int[] {1, grid.width() - 2}) {
                assertThat(grid.role(x, lintel, 3)).isEqualTo(Role.DRESSED);
                assertThat(grid.role(x, BridgeGenerator.BANK + 1, 1)).isIn(Role.MASONRY, Role.WEATHERED);
                // The roof overhangs the gate's piers on every side.
                assertThat(grid.role(x, lintel + 2, 0)).isEqualTo(Role.ROOF);
                assertThat(grid.role(x - 1 + (x == 1 ? 0 : 2), lintel + 1, 3)).isEqualTo(Role.ROOF);
            }
        }
        // Two in three, as the seed has it.
        assertThat(gated).isBetween(1, 19);
    }

    // ---------------------------------------------------------------------------------------------

    /** The columns of the river: between the two abutments, where no bank is. */
    private static List<Integer> river(Grid grid) {
        var river = new ArrayList<Integer>();
        boolean past = false;
        for (int x = 0; x < grid.width(); x++) {
            boolean bank = grid.role(x, 0, 0) == Role.GROUND;
            boolean abutment = !bank && (grid.role(x - 1, 0, 0) == Role.GROUND || grid.role(x + 1, 0, 0) == Role.GROUND);
            if (!bank && !abutment) {
                river.add(x);
                past = true;
            } else if (past && bank) {
                break;
            }
        }
        return river;
    }

    /** The river's runs at the waterline of the middle row: an opening, a pier, an opening... */
    private static List<Integer> runs(Grid grid) {
        var runs = new ArrayList<Integer>();
        int z = grid.depth() / 2;
        boolean open = true;
        int length = 0;
        for (int x : river(grid)) {
            boolean here = grid.role(x, 1, z) == Role.OUTSIDE;
            if (here != open) {
                runs.add(length);
                open = here;
                length = 0;
            }
            length++;
        }
        runs.add(length);
        return runs;
    }

    private static void cutwaters(Grid grid) {
        var runs = runs(grid);
        int x = river(grid).getFirst();
        for (int i = 0; i < runs.size(); i++) {
            if (i % 2 == 1) {
                int nose = x + runs.get(i) / 2;
                for (int z : new int[] {0, grid.depth() - 1}) {
                    assertThat(grid.role(nose, 1, z).solid()).isTrue();
                    assertThat(grid.role(x, 1, z)).isEqualTo(Role.MASONRY_STAIR);
                    assertThat(grid.facing(x, 1, z)).isEqualTo(Facing.EAST);
                }
            }
            x += runs.get(i);
        }
    }

    private static int deck(Grid grid) {
        return top(grid, grid.width() / 2, grid.depth() / 2);
    }

    /** The level of the block one walks on in the column: the first, from the bank's level up, with air over it. */
    private static int top(Grid grid, int x, int z) {
        for (int y = BridgeGenerator.BANK; y < grid.height(); y++) {
            if (grid.role(x, y, z).solid() && grid.role(x, y + 1, z).matter() == Role.Matter.OPEN) {
                return y;
            }
        }
        return -1;
    }

    private static int count(Grid grid, Role role) {
        int count = 0;
        for (int y = 0; y < grid.height(); y++) {
            for (int z = 0; z < grid.depth(); z++) {
                for (int x = 0; x < grid.width(); x++) {
                    count += grid.role(x, y, z) == role ? 1 : 0;
                }
            }
        }
        return count;
    }

    /** What a cell is, weathering aside and turned to be read from the other bank. */
    private static String kind(Grid grid, int x, int y, int z) {
        var role = grid.role(x, y, z) == Role.WEATHERED ? Role.MASONRY : grid.role(x, y, z);
        var facing = grid.facing(x, y, z);
        boolean faced = role == Role.CORBEL || role == Role.MASONRY_STAIR || role == Role.STEP || role == Role.ROOF;
        if (!faced) {
            return role.name();
        }
        boolean mirrored = x >= (grid.width() + 1) / 2;
        var seen = mirrored && facing.dx() != 0 ? facing.rotated(2) : facing;
        return role.name() + seen;
    }
}
