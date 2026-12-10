package com.devscafe.citymustgrow.core.structure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.IntBinaryOperator;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

class RoadDresserTest {

    private static final Path GOLDEN = Path.of("src/test/resources/structure/golden");
    private static final List<Role> POSTS = List.of(Role.RAIL, Role.PARAPET, Role.POST, Role.LANTERN);

    /** The columns of a line on the grid from (ax, az) to (bx, bz), at the land's height. */
    static List<RoadColumn> line(int ax, int az, int bx, int bz, IntBinaryOperator land) {
        var columns = new ArrayList<RoadColumn>();
        int dx = Math.abs(bx - ax);
        int dz = -Math.abs(bz - az);
        int sx = Integer.signum(bx - ax);
        int sz = Integer.signum(bz - az);
        int error = dx + dz;
        int x = ax;
        int z = az;
        columns.add(RoadColumn.land(x, z, land.applyAsInt(x, z)));
        while (x != bx || z != bz) {
            int doubled = 2 * error;
            if (doubled >= dz) {
                error += dz;
                x += sx;
            }
            if (doubled <= dx) {
                error += dx;
                z += sz;
            }
            columns.add(RoadColumn.land(x, z, land.applyAsInt(x, z)));
        }
        return columns;
    }

    static List<RoadColumn> straight(int length) {
        return line(0, 0, length - 1, 0, (x, z) -> 64);
    }

    /** A hill along x: a steep rise of a block a column, a plateau, then a slow way down. */
    static List<RoadColumn> hill() {
        return line(0, 0, 30, 0, (x, z) -> 64 + Math.min(4, Math.max(0, x - 8)) - Math.max(0, (x - 18) / 3));
    }

    static List<RoadColumn> curve() {
        var columns = new ArrayList<>(line(0, 0, 10, 3, (x, z) -> 64));
        columns.addAll(line(10, 3, 17, 10, (x, z) -> 64).subList(1, 8));
        columns.addAll(line(17, 10, 20, 22, (x, z) -> 64 + z / 4).subList(1, 13));
        return columns;
    }

    /** A straight road across a river at columns 10 to 14. */
    static List<RoadColumn> river() {
        return straight(25).stream()
                .map(column -> column.x() >= 10 && column.x() <= 14 ? RoadColumn.water(column.x(), column.z(), 62) : column)
                .toList();
    }

    /** Rough land: a step of up to three blocks between any two columns. */
    static List<RoadColumn> rough(long seed) {
        var random = SimRandom.seeded(seed);
        var heights = new int[40];
        heights[0] = 64;
        for (int i = 1; i < heights.length; i++) {
            heights[i] = heights[i - 1] + random.nextInt(7) - 3;
        }
        var turns = new ArrayList<RoadColumn>();
        int x = 0;
        int z = 0;
        for (int i = 0; i < heights.length; i++) {
            turns.add(RoadColumn.land(x, z, heights[i]));
            int move = random.nextInt(3);
            x += 1;
            z += move == 0 ? 0 : move == 1 ? 1 : -1;
        }
        return turns;
    }

    static Stream<Arguments> everyRoad() {
        var out = new ArrayList<Arguments>();
        for (var grade : RoadGrade.values()) {
            for (int width : new int[] {3, 5, 7}) {
                out.add(Arguments.of(grade, width));
            }
        }
        return out.stream();
    }

    private static RoadDressing dress(List<RoadColumn> centreline, RoadGrade grade, int width) {
        return RoadDresser.dress(centreline, RoadDresser.Settings.of(width, grade, 7L));
    }

    /** The cells of the dressing by column, bottom up. */
    private static Map<Long, TreeMap<Integer, Role>> columns(RoadDressing dressing) {
        var columns = new TreeMap<Long, TreeMap<Integer, Role>>();
        for (var cell : dressing.cells()) {
            columns.computeIfAbsent((long) cell.x() << 32 | (cell.z() & 0xFFFFFFFFL), key -> new TreeMap<>())
                    .put(cell.y(), cell.role());
        }
        return columns;
    }

    /** The top of what is walked on in a column, in half blocks; lamps not counted. */
    private static int surface(TreeMap<Integer, Role> column) {
        int top = Integer.MIN_VALUE;
        for (var entry : column.entrySet()) {
            var role = entry.getValue();
            if (role == Role.CLEAR || POSTS.contains(role)) {
                continue;
            }
            top = Math.max(top, 2 * entry.getKey() + (role == Role.MASONRY_SLAB ? 1 : 2));
        }
        return top;
    }

    private static boolean way(TreeMap<Integer, Role> column) {
        return column.containsValue(Role.PAVING) || column.containsValue(Role.TRACK)
                || column.containsValue(Role.MASONRY_SLAB) && !column.containsValue(Role.MASONRY)
                && !column.containsValue(Role.DRESSED);
    }

    @ParameterizedTest
    @MethodSource("everyRoad")
    void the_same_road_is_dressed_the_same(RoadGrade grade, int width) {
        for (var centreline : List.of(straight(30), hill(), curve(), river(), rough(3))) {
            assertThat(dress(centreline, grade, width)).isEqualTo(dress(centreline, grade, width));
        }
    }

    @Test
    void the_seed_only_wears_a_tracks_edges() {
        var settings = RoadDresser.Settings.of(5, RoadGrade.COBBLED, 1L);
        assertThat(RoadDresser.dress(curve(), settings))
                .isEqualTo(RoadDresser.dress(curve(), new RoadDresser.Settings(5, RoadGrade.COBBLED, 16, 4, 2L)));
        var one = RoadDresser.dress(curve(), RoadDresser.Settings.of(5, RoadGrade.TRACK, 1L));
        var two = RoadDresser.dress(curve(), RoadDresser.Settings.of(5, RoadGrade.TRACK, 2L));
        assertThat(one).isNotEqualTo(two);
        assertThat(one.cells().stream().filter(cell -> cell.role() == Role.TRACK).count())
                .isGreaterThan(0);
    }

    @Test
    void a_track_made_longer_keeps_the_edges_it_had() {
        var shorter = dress(straight(20), RoadGrade.TRACK, 3);
        var longer = dress(straight(40), RoadGrade.TRACK, 3);
        // Away from the shorter road's rounded end, every cell is the same.
        var kept = shorter.cells().stream().filter(cell -> cell.x() < 15).toList();
        assertThat(longer.cells()).containsAll(kept);
    }

    @ParameterizedTest
    @EnumSource(RoadGrade.class)
    void a_straight_road_is_as_wide_as_asked_and_edged_by_its_grade(RoadGrade grade) {
        for (int width : new int[] {3, 5, 7}) {
            var road = dress(straight(21), grade, width);
            int half = width / 2;
            // Across the middle of the road, x = 10, at the land's height.
            for (int z = -half; z <= half; z++) {
                assertThat(road.at(10, 64, z)).as("way at z=%d", z)
                        .contains(grade == RoadGrade.TRACK ? Role.TRACK : Role.PAVING);
            }
            for (int side : new int[] {-1, 1}) {
                int edge = side * (half + 1);
                switch (grade) {
                    case TRACK -> assertThat(road.at(10, 64, edge).orElseThrow()).isIn(Role.TRACK, Role.GROUND);
                    case COBBLED -> {
                        assertThat(road.at(10, 64, edge)).contains(Role.MASONRY);
                        assertThat(road.at(10, 65, edge)).contains(Role.MASONRY_SLAB);
                        assertThat(road.at(10, 64, edge + side)).isEmpty();
                    }
                    case AVENUE -> {
                        assertThat(road.at(10, 63, edge)).contains(Role.MASONRY);
                        assertThat(road.at(10, 64, edge)).contains(Role.MASONRY_SLAB);
                        assertThat(road.at(10, 64, edge + side)).contains(Role.DRESSED);
                        assertThat(road.at(10, 64, edge + 2 * side)).isEmpty();
                    }
                }
            }
        }
    }

    @ParameterizedTest
    @MethodSource("everyRoad")
    void a_paved_way_is_edged_all_round_bends_included(RoadGrade grade, int width) {
        if (grade == RoadGrade.TRACK) {
            return;
        }
        for (var centreline : List.of(curve(), rough(5), line(0, 0, 9, 25, (x, z) -> 64))) {
            var columns = columns(dress(centreline, grade, width));
            columns.forEach((key, column) -> {
                if (!column.containsValue(Role.PAVING)) {
                    return;
                }
                int x = (int) (key >> 32);
                int z = (int) (long) key;
                for (int[] side : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    assertThat(columns).as("edge beside %d %d", x, z)
                            .containsKey((long) (x + side[0]) << 32 | (z + side[1] & 0xFFFFFFFFL));
                }
            });
        }
    }

    @Test
    void a_tracks_edge_is_grass_worn_to_the_path_here_and_there() {
        var road = dress(straight(60), RoadGrade.TRACK, 3);
        long worn = 0;
        long grass = 0;
        for (int x = 5; x < 55; x++) {
            for (int z : new int[] {-2, 2}) {
                var role = road.at(x, 64, z).orElseThrow();
                worn += role == Role.TRACK ? 1 : 0;
                grass += role == Role.GROUND ? 1 : 0;
            }
        }
        assertThat(worn + grass).isEqualTo(100);
        assertThat(worn).isBetween(15L, 55L);
    }

    @ParameterizedTest
    @MethodSource("everyRoad")
    void a_cart_never_meets_a_whole_block_step(RoadGrade grade, int width) {
        for (var centreline : List.of(hill(), curve(), rough(1), rough(2), rough(3))) {
            var columns = columns(dress(centreline, grade, width));
            columns.forEach((key, column) -> {
                if (!way(column)) {
                    return;
                }
                int x = (int) (key >> 32);
                int z = (int) (long) key;
                for (int[] side : new int[][] {{1, 0}, {0, 1}}) {
                    var next = columns.get((long) (x + side[0]) << 32 | (z + side[1] & 0xFFFFFFFFL));
                    if (next != null && way(next)) {
                        assertThat(Math.abs(surface(column) - surface(next))).as("step at %d %d", x, z).isLessThanOrEqualTo(1);
                    }
                }
            });
        }
    }

    @Test
    void a_rise_of_a_block_is_taken_in_two_half_steps() {
        var road = dress(hill(), RoadGrade.COBBLED, 3);
        var slabs = road.cells(Role.MASONRY_SLAB).stream().filter(cell -> cell.z() == 0).toList();
        assertThat(slabs).isNotEmpty();
        // The surface along the centreline climbs from 64 to 68 and back down, never by a whole block.
        var columns = columns(road);
        var profile = new ArrayList<Integer>();
        for (int x = 0; x <= 30; x++) {
            profile.add(surface(columns.get((long) x << 32)));
        }
        for (int i = 1; i < profile.size(); i++) {
            assertThat(Math.abs(profile.get(i) - profile.get(i - 1))).isLessThanOrEqualTo(1);
        }
        assertThat(profile.stream().mapToInt(Integer::intValue).max().orElseThrow()).isGreaterThanOrEqualTo(2 * 67 + 2);
    }

    @ParameterizedTest
    @MethodSource("everyRoad")
    void the_way_is_kept_free_overhead(RoadGrade grade, int width) {
        var settings = RoadDresser.Settings.of(width, grade, 7L);
        for (var centreline : List.of(straight(30), hill(), rough(4))) {
            var road = RoadDresser.dress(centreline, settings);
            columns(road).forEach((key, column) -> {
                int top = surface(column);
                int base = Math.floorDiv(top - 2, 2);
                for (int y = (top + 1) / 2; y <= base + settings.headroom(); y++) {
                    assertThat(column.get(y)).as("headroom at %s y=%d", key, y).isIn(Role.CLEAR, Role.RAIL, Role.PARAPET,
                            Role.LANTERN);
                }
            });
        }
    }

    @Test
    void a_road_cut_into_a_bank_clears_the_bank_away() {
        // A cliff of six blocks: the way climbs it half a block a column, cutting into the top.
        var centreline = line(0, 0, 30, 0, (x, z) -> x < 15 ? 64 : 70);
        var road = dress(centreline, RoadGrade.COBBLED, 3);
        var columns = columns(road);
        var cut = columns.get(15L << 32);
        assertThat(surface(cut)).isLessThan(2 * 70 + 2);
        for (int y = (surface(cut) + 1) / 2; y <= 70; y++) {
            assertThat(cut.get(y)).isEqualTo(Role.CLEAR);
        }
        var fill = columns.get(14L << 32);
        assertThat(surface(fill)).isGreaterThan(2 * 64 + 2);
        assertThat(fill.get(65)).isIn(Role.GROUND, Role.PAVING);
    }

    @Test
    void lamps_stand_at_a_beat_one_side_then_the_other() {
        var road = RoadDresser.dress(straight(60), RoadDresser.Settings.of(5, RoadGrade.AVENUE, 7L).withLampEvery(10));
        var lanterns = road.cells(Role.LANTERN).stream().sorted(java.util.Comparator.comparingInt(RoadDressing.Cell::x)).toList();
        assertThat(lanterns).extracting(RoadDressing.Cell::x).containsExactly(5, 15, 25, 35, 45, 55);
        assertThat(lanterns).extracting(RoadDressing.Cell::z).containsExactly(4, -4, 4, -4, 4, -4);
        for (var lantern : lanterns) {
            // On two posts of stone over the curb.
            assertThat(road.at(lantern.x(), 64, lantern.z())).contains(Role.DRESSED);
            assertThat(road.at(lantern.x(), 65, lantern.z())).contains(Role.PARAPET);
            assertThat(road.at(lantern.x(), 66, lantern.z())).contains(Role.PARAPET);
            assertThat(lantern.y()).isEqualTo(67);
        }
        assertThat(dress(straight(60), RoadGrade.TRACK, 5).cells(Role.LANTERN)).isEmpty();
        var cobbled = dress(straight(60), RoadGrade.COBBLED, 3);
        assertThat(cobbled.cells(Role.LANTERN)).hasSize(4);
        // A cobbled road's post takes the place of the curb's slab.
        cobbled.cells(Role.LANTERN).forEach(lantern -> {
            assertThat(cobbled.at(lantern.x(), 65, lantern.z())).contains(Role.RAIL);
        });
    }

    @Test
    void water_is_left_for_a_bridge_and_reported() {
        var road = dress(river(), RoadGrade.COBBLED, 5);
        assertThat(road.bridges()).containsExactly(new RoadDressing.Bridge(10, 14, 64, 64));
        assertThat(road.bridges().getFirst().length()).isEqualTo(5);
        // Nothing laid over the water's middle, the way and its curbs up to the banks.
        for (int x = 11; x <= 13; x++) {
            int at = x;
            assertThat(road.cells()).noneMatch(cell -> cell.x() == at);
        }
        assertThat(road.at(9, 64, 0)).contains(Role.PAVING);
        assertThat(road.at(15, 64, 0)).contains(Role.PAVING);
        // Lamps keep off the water.
        assertThat(road.cells(Role.LANTERN)).allMatch(cell -> cell.x() < 10 || cell.x() > 14);
    }

    @Test
    void water_at_a_roads_end_has_no_bank_there() {
        var centreline = straight(10).stream()
                .map(column -> column.x() >= 7 ? RoadColumn.water(column.x(), column.z(), 62) : column)
                .toList();
        assertThat(dress(centreline, RoadGrade.TRACK, 3).bridges()).containsExactly(new RoadDressing.Bridge(7, 9, 64, 62));
    }

    @Test
    void land_not_surveyed_is_left_bare_and_reported() {
        var centreline = straight(20).stream()
                .map(column -> column.x() >= 5 && column.x() <= 8
                        ? new RoadColumn(column.x(), column.z(), 0, RoadColumn.Ground.UNKNOWN) : column)
                .toList();
        var road = dress(centreline, RoadGrade.TRACK, 3);
        assertThat(road.unsurveyed()).containsExactly(new RoadDressing.Stretch(5, 8));
        assertThat(road.bridges()).isEmpty();
        assertThat(road.cells()).noneMatch(cell -> cell.y() < 60);
        assertThat(road.cells()).noneMatch(cell -> cell.x() == 6 || cell.x() == 7);
    }

    @Test
    void a_centreline_must_run_column_to_column_and_a_width_have_a_middle() {
        var gap = List.of(RoadColumn.land(0, 0, 64), RoadColumn.land(2, 0, 64));
        assertThatThrownBy(() -> dress(gap, RoadGrade.TRACK, 3)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> dress(List.of(), RoadGrade.TRACK, 3)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RoadDresser.Settings.of(4, RoadGrade.TRACK, 0L)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RoadDresser.Settings.of(11, RoadGrade.TRACK, 0L)).isInstanceOf(IllegalArgumentException.class);
        assertThat(dress(List.of(RoadColumn.land(3, 3, 64)), RoadGrade.AVENUE, 3).cells()).isNotEmpty();
    }

    @Test
    void every_palette_makes_every_road_and_a_grade_follows_the_tier() {
        assertThat(List.of(Palettes.Tier.values()).stream().map(RoadGrade::of))
                .containsExactly(RoadGrade.TRACK, RoadGrade.COBBLED, RoadGrade.AVENUE);
        for (var key : List.of("oak", "spruce_stone", "dark_oak_brick", "sandstone", "sandstone_brick")) {
            var palette = Palettes.find(key).orElseThrow();
            assertThat(palette.block(Role.TRACK)).isEqualTo(ResourceId.parse("dirt_path"));
            for (var grade : RoadGrade.values()) {
                var road = dress(hill(), grade, 5);
                assertThat(road.placed(palette)).hasSize(road.cells().size());
                assertThat(road.bill(palette)).isNotEmpty();
            }
        }
        var stone = Palettes.find("oak_stone").orElseThrow();
        var bill = dress(straight(30), RoadGrade.COBBLED, 3).bill(stone);
        assertThat(bill).containsKeys(ResourceId.parse("cobblestone"), ResourceId.parse("stone_bricks"),
                ResourceId.parse("stone_brick_slab"), ResourceId.parse("lantern"), ResourceId.parse("oak_fence"));
        assertThat(bill).doesNotContainKey(ResourceId.parse("gravel"));
    }

    static Stream<Arguments> goldens() {
        return Stream.of(
                Arguments.of("road_straight_track_3", straight(12), RoadGrade.TRACK, 3),
                Arguments.of("road_hill_cobbled_3", hill(), RoadGrade.COBBLED, 3),
                Arguments.of("road_curve_avenue_5", curve(), RoadGrade.AVENUE, 5),
                Arguments.of("road_river_cobbled_5", river(), RoadGrade.COBBLED, 5));
    }

    @ParameterizedTest
    @MethodSource("goldens")
    void a_road_is_dressed_as_it_always_was(String name, List<RoadColumn> centreline, RoadGrade grade, int width)
            throws IOException {
        var road = dress(centreline, grade, width);
        var drawn = road.draw();
        var text = name + "\nat " + drawn.x() + " " + drawn.y() + " " + drawn.z() + "\nbridges " + road.bridges() + "\n"
                + drawn.grid().render();
        var file = GOLDEN.resolve(name + ".txt");
        if (System.getenv("GOLDEN_UPDATE") != null) {
            Files.createDirectories(GOLDEN);
            Files.writeString(file, text, StandardCharsets.UTF_8);
        }
        assertThat(file).exists();
        assertThat(text).isEqualTo(Files.readString(file, StandardCharsets.UTF_8));
    }
}
