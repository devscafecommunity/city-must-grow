package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/** The village's own farm, well and market, which take the place of the vanilla village's pieces. */
class NativeGeneratorsTest {

    private static final List<AgentProfile> EVERYONE = List.of(AgentProfile.VILLAGER, AgentProfile.PLAYER);
    private static final List<String> PALETTES = List.of("oak", "spruce_stone", "birch_brick", "acacia", "sandstone",
            "sandstone_stone");
    private static final int SEEDS = 3;

    private static StructurePlan plan(String type, int version, int width, int depth, String palette, long seed) {
        var outcome = Structures.generate(new StructureRecipe(type, version, width, depth, 1, 0, palette, seed));
        if (outcome instanceof Outcome.Built built) {
            return built.plan();
        }
        throw new AssertionError("no " + type + " " + width + "x" + depth + " " + palette + " seed " + seed + ": " + outcome);
    }

    private static List<Houses.Cell> cells(Grid grid, Role role) {
        return Houses.cells(grid, role);
    }

    private static boolean wet(Grid grid, Houses.Cell land) {
        return cells(grid, Role.WATER).stream().anyMatch(water -> Math.abs(water.x() - land.x()) <= FarmGenerator.REACH
                && Math.abs(water.z() - land.z()) <= FarmGenerator.REACH);
    }

    @Test
    void every_farm_is_sound_and_all_its_farmland_is_watered_and_sown() {
        for (int width = FarmGenerator.MIN_SIZE; width <= FarmGenerator.MAX_SIZE; width++) {
            for (int depth = FarmGenerator.MIN_SIZE; depth <= FarmGenerator.MAX_SIZE; depth++) {
                for (var palette : PALETTES) {
                    for (long seed = 0; seed < SEEDS; seed++) {
                        var plan = plan(FarmGenerator.TYPE, FarmGenerator.VERSION, width, depth, palette, seed);
                        var grid = plan.grid();
                        var what = width + "x" + depth + " " + palette + " seed " + seed;

                        assertThat(VoxelValidator.check(plan, EVERYONE)).as(what).isEmpty();
                        assertThat(grid.width()).as(what).isEqualTo(width);
                        assertThat(grid.depth()).as(what).isEqualTo(depth);
                        var farmland = cells(grid, Role.FARMLAND);
                        assertThat(farmland).as(what).isNotEmpty().allMatch(land -> wet(grid, land));
                        assertThat(cells(grid, Role.CROP)).as(what).hasSameSizeAs(farmland)
                                .allMatch(crop -> grid.role(crop.x(), 0, crop.z()) == Role.FARMLAND);
                        assertThat(cells(grid, Role.COMPOSTER)).as(what).hasSize(1);
                        // Playtest 2026-12-19: no strip of the field shuts in whoever stands in it.
                        assertThat(VoxelValidator.check(plan, List.of(AgentProfile.VILLAGER))).as(what)
                                .noneMatch(flaw -> flaw.kind() == Flaw.Kind.TRAPPED);
                        // A gap in the front and the back of the fence, over the curb and not into a channel.
                        for (int z : new int[] {0, depth - 1}) {
                            int side = z;
                            var gaps = java.util.stream.IntStream.range(1, width - 1)
                                    .filter(x -> grid.role(x, 1, side) == Role.CLEAR).boxed().toList();
                            assertThat(gaps).as(what + " gaps at z " + z).hasSize(1);
                            int inward = z == 0 ? 1 : depth - 2;
                            assertThat(grid.role(gaps.getFirst(), 0, inward)).as(what).isEqualTo(Role.FARMLAND);
                        }
                    }
                }
            }
        }
    }

    @Test
    void a_long_field_runs_its_channels_along_its_length() {
        var wide = plan(FarmGenerator.TYPE, FarmGenerator.VERSION, 15, 7, "oak", 1).grid();
        var deep = plan(FarmGenerator.TYPE, FarmGenerator.VERSION, 7, 15, "oak", 1).grid();

        assertThat(cells(wide, Role.WATER).stream().map(Houses.Cell::z).distinct()).hasSize(1);
        assertThat(cells(deep, Role.WATER).stream().map(Houses.Cell::x).distinct()).hasSize(1);
        // Fifteen across takes two channels to keep every furrow wet.
        var square = plan(FarmGenerator.TYPE, FarmGenerator.VERSION, 15, 15, "oak", 1).grid();
        assertThat(cells(square, Role.WATER).stream().map(Houses.Cell::x).distinct()).hasSize(2);
    }

    @Test
    void every_well_is_sound_with_water_inside_a_curb_under_a_roof_on_four_posts() {
        for (int width = WellGenerator.MIN_SIZE; width <= WellGenerator.MAX_SIZE; width++) {
            for (int depth = WellGenerator.MIN_SIZE; depth <= WellGenerator.MAX_SIZE; depth++) {
                for (var palette : PALETTES) {
                    var plan = plan(WellGenerator.TYPE, WellGenerator.VERSION, width, depth, palette, 7);
                    var grid = plan.grid();
                    var what = width + "x" + depth + " " + palette;
                    int shaft = Math.min(width, depth) >= WellGenerator.WIDE_FROM ? 3 : 1;

                    assertThat(VoxelValidator.check(plan, EVERYONE)).as(what).isEmpty();
                    assertThat(cells(grid, Role.WATER)).as(what).hasSize(shaft * shaft).allMatch(water -> water.y() == 0);
                    assertThat(cells(grid, Role.MASONRY)).as(what).hasSize((shaft + 2) * (shaft + 2) - shaft * shaft);
                    assertThat(cells(grid, Role.POST)).as(what).hasSize(4 * (WellGenerator.EAVES - 2));
                    assertThat(cells(grid, Role.LANTERN)).as(what).hasSize(4);
                    boolean flat = Palettes.find(palette).orElseThrow().flatRoofed();
                    assertThat(cells(grid, flat ? Role.MASONRY_SLAB : Role.ROOF)).as(what).isNotEmpty();
                    assertThat(cells(grid, Role.RIDGE)).as(what).hasSize(flat ? 0 : 1);
                }
            }
        }
    }

    @Test
    void every_market_is_sound_with_stalls_down_both_sides_and_its_middle_clear() {
        for (int width = MarketGenerator.MIN_SIZE; width <= MarketGenerator.MAX_SIZE; width++) {
            for (int depth = MarketGenerator.MIN_SIZE; depth <= MarketGenerator.MAX_SIZE; depth++) {
                for (var palette : PALETTES) {
                    for (long seed = 0; seed < SEEDS; seed++) {
                        var plan = plan(MarketGenerator.TYPE, MarketGenerator.VERSION, width, depth, palette, seed);
                        var grid = plan.grid();
                        var what = width + "x" + depth + " " + palette + " seed " + seed;
                        int stalls = 2 * ((depth + 1) / (MarketGenerator.STALL + 1));

                        assertThat(VoxelValidator.check(plan, EVERYONE)).as(what).isEmpty();
                        assertThat(cells(grid, Role.POST)).as(what).hasSize(stalls * 4 * (MarketGenerator.AWNING - 1) + 2);
                        assertThat(cells(grid, Role.CANOPY).size() + cells(grid, Role.STRIPE).size()).as(what)
                                .isEqualTo(stalls * MarketGenerator.STALL * MarketGenerator.REACH);
                        // Where the trading desk goes: the middle of the lot, open over the paving.
                        int x = width / 2;
                        int z = depth / 2;
                        assertThat(grid.role(x, 0, z)).as(what).isEqualTo(Role.PAVING);
                        assertThat(grid.role(x, 1, z)).as(what).isEqualTo(Role.CLEAR);
                        assertThat(grid.role(x, 2, z)).as(what).isEqualTo(Role.CLEAR);
                        // Open front and back, but for the lamp post.
                        assertThat(java.util.stream.IntStream.range(MarketGenerator.REACH, width - MarketGenerator.REACH)
                                .allMatch(open -> grid.role(open, 1, 0) == Role.CLEAR)).as(what).isTrue();
                    }
                }
            }
        }
    }

    @Test
    void the_same_recipe_gives_the_same_structure_and_the_seed_changes_a_market() {
        for (var type : List.of(FarmGenerator.TYPE, WellGenerator.TYPE, MarketGenerator.TYPE)) {
            int version = Structures.generator(type).orElseThrow().version();
            var first = plan(type, version, 11, 11, "oak_stone", 42).grid();
            var again = plan(type, version, 11, 11, "oak_stone", 42).grid();
            assertThat(again).as(type).isEqualTo(first);
        }
        long kinds = java.util.stream.LongStream.range(0, 8)
                .mapToObj(seed -> plan(MarketGenerator.TYPE, MarketGenerator.VERSION, 11, 11, "oak", seed).grid()).distinct().count();
        assertThat(kinds).isGreaterThan(1);
    }

    @Test
    void the_fields_and_the_stalls_are_made_of_what_they_should_be() {
        var oak = Palettes.find("oak").orElseThrow();
        var sand = Palettes.find("sandstone").orElseThrow();

        assertThat(oak.state(Role.FARMLAND, com.devscafe.citymustgrow.core.building.Facing.NORTH))
                .isEqualTo("minecraft:farmland[moisture=7]");
        assertThat(oak.block(Role.WATER).toString()).isEqualTo("minecraft:water");
        assertThat(oak.block(Role.CROP).toString()).isEqualTo("minecraft:wheat");
        assertThat(oak.block(Role.CANOPY)).isNotEqualTo(sand.block(Role.CANOPY));
        assertThat(Role.CROP.detail()).isTrue();
        assertThat(Role.WATER.solid()).isFalse();
    }

    @Test
    void a_recipe_of_another_size_or_kind_is_refused() {
        assertThat(Structures.generate(new StructureRecipe(FarmGenerator.TYPE, 1, 5, 9, 1, 0, "oak", 1)))
                .isInstanceOf(Outcome.Inviable.class);
        assertThat(Structures.generate(new StructureRecipe(WellGenerator.TYPE, 1, 12, 5, 1, 0, "oak", 1)))
                .isInstanceOf(Outcome.Inviable.class);
        assertThat(Structures.generate(new StructureRecipe(MarketGenerator.TYPE, MarketGenerator.VERSION + 1, 11, 11, 1, 0, "oak", 1)))
                .isInstanceOf(Outcome.Inviable.class);
        assertThat(Structures.generate(new StructureRecipe(MarketGenerator.TYPE, MarketGenerator.VERSION, 11, 11, 1, 0, "no_such_wood", 1)))
                .isInstanceOf(Outcome.Inviable.class);
    }
}
