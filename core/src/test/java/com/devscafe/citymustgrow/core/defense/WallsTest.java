package com.devscafe.citymustgrow.core.defense;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.defense.Walls.Style;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Stockpile;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class WallsTest {

    private static final ResourceId HOUSE = ResourceId.parse("house");
    private static final ResourceId OAK = ResourceId.parse("oak_log");
    private static final ResourceId COBBLE = ResourceId.parse("cobblestone");
    private static final ResourceId STONE = ResourceId.parse("stone");

    @Test
    void a_stone_wall_weathers_between_its_foot_and_its_walk_and_always_the_same_way() {
        var seen = new java.util.EnumMap<Walls.Weathering, Integer>(Walls.Weathering.class);
        for (int x = 0; x < 200; x++) {
            for (int course = 0; course < Walls.RAMPART; course++) {
                var weathered = Walls.weathering(Style.BRICK, x, 64 + course, 7, course, Walls.RAMPART);
                assertThat(weathered).isEqualTo(Walls.weathering(Style.BRICK, x, 64 + course, 7, course, Walls.RAMPART));
                if (course == 0 || course == Walls.RAMPART - 1) {
                    assertThat(weathered).as("the foot and the walk stay whole").isEqualTo(Walls.Weathering.NONE);
                }
                seen.merge(weathered, 1, Integer::sum);
            }
        }
        // 400 middle blocks: about 50 mossy and 50 cracked.
        assertThat(seen.getOrDefault(Walls.Weathering.MOSSY, 0)).isBetween(25, 90);
        assertThat(seen.getOrDefault(Walls.Weathering.CRACKED, 0)).isBetween(25, 90);
        assertThat(java.util.stream.IntStream.range(0, 200).mapToObj(x -> Walls.weathering(Style.STONE, x, 65, 0, 1, 4)))
                .doesNotContain(Walls.Weathering.CRACKED).contains(Walls.Weathering.MOSSY);
        assertThat(Walls.weathering(Style.PALISADE, 3, 65, 3, 1, 4)).isEqualTo(Walls.Weathering.NONE);
        assertThat(Walls.stake(0, 0)).isNotEqualTo(Walls.stake(1, 0));
    }

    @Test
    void a_town_has_a_palisade_and_from_a_walled_town_on_the_wall_is_of_whole_blocks() {
        assertThat(Walls.styleFor(VillageLevel.HAMLET)).isEmpty();
        assertThat(Walls.styleFor(VillageLevel.VILLAGE)).isEmpty();
        assertThat(Walls.styleFor(VillageLevel.TOWN)).contains(Style.PALISADE);
        assertThat(Walls.styleFor(VillageLevel.WALLED_TOWN)).contains(Style.STONE);
        assertThat(Walls.styleFor(VillageLevel.CITY)).contains(Style.BRICK);
        assertThat(Walls.styleFor(VillageLevel.CAPITAL)).contains(Style.BRICK);

        assertThat(Style.PALISADE.walkable()).isFalse();
        assertThat(Style.PALISADE.height()).isEqualTo(2);
        for (var blocks : List.of(Style.STONE, Style.BRICK)) {
            assertThat(blocks.walkable()).isTrue();
            assertThat(blocks.height()).isGreaterThanOrEqualTo(4);
        }
    }

    @Test
    void the_ring_goes_round_every_lot_and_the_plaza_with_a_margin() {
        var center = new Position(0, 64, 0);
        var house = new Lot(HOUSE, new Position(10, 64, -3), 5, 5);

        var ring = Walls.legacyRing(List.of(house), center);

        int minX = -Walls.PLAZA - Walls.LEGACY_MARGIN;
        int maxX = 14 + Walls.LEGACY_MARGIN;
        int minZ = -Walls.PLAZA - Walls.LEGACY_MARGIN;
        int maxZ = Walls.PLAZA + Walls.LEGACY_MARGIN;
        assertThat(ring).allMatch(at -> at.x() == minX || at.x() == maxX || at.z() == minZ || at.z() == maxZ);
        assertThat(ring).allMatch(at -> at.x() >= minX && at.x() <= maxX && at.z() >= minZ && at.z() <= maxZ);
        assertThat(new HashSet<>(ring)).hasSameSizeAs(ring);
        int perimeter = 2 * (maxX - minX) + 2 * (maxZ - minZ);
        assertThat(ring).hasSize(perimeter - 4 * Walls.GATE_WIDTH);
        assertThat(ring).contains(new Position(minX, 0, minZ), new Position(maxX, 0, maxZ));
    }

    @Test
    void each_side_has_an_open_gateway_in_its_middle() {
        var ring = Walls.legacyRing(List.of(), new Position(0, 64, 0));
        int edge = Walls.PLAZA + Walls.LEGACY_MARGIN;

        assertThat(ring).doesNotContain(new Position(0, 0, -edge), new Position(1, 0, -edge), new Position(-1, 0, -edge),
                new Position(edge, 0, 0), new Position(0, 0, edge), new Position(-edge, 0, 0));
        assertThat(ring).contains(new Position(2, 0, -edge), new Position(-2, 0, edge));
    }

    @Test
    void a_village_too_spread_out_is_not_walled() {
        var far = new Lot(HOUSE, new Position(300, 64, 0), 5, 5);

        assertThat(Walls.legacyRing(List.of(far), new Position(0, 64, 0))).isEmpty();
    }

    @Test
    void each_style_has_its_material_and_the_village_waits_for_it() {
        var stock = new Stockpile();
        stock.deposit(OAK, 3);
        assertThat(Walls.cost(Style.PALISADE, stock)).as("two logs a column").contains(Map.of(OAK, 2L));
        assertThat(Walls.cost(Style.STONE, stock)).isEmpty();

        // A block, an item: a column of whole blocks costs its height.
        stock.deposit(COBBLE, 3);
        assertThat(Walls.cost(Style.STONE, stock)).isEmpty();
        stock.deposit(COBBLE, 1);
        assertThat(Walls.cost(Style.STONE, stock)).contains(Map.of(COBBLE, 4L));
        assertThat(Walls.cost(Style.STONE, stock, 6)).isEmpty();

        // Bricks are paid in stone bricks, then stone, then cobblestone, one kind used up before the next.
        stock.deposit(STONE, 3);
        assertThat(Walls.cost(Style.BRICK, stock)).contains(Map.of(STONE, 3L, COBBLE, 1L));
        assertThat(Walls.pay(Style.BRICK, stock, 4)).isTrue();
        assertThat(stock.amount(STONE)).isZero();
        assertThat(stock.amount(COBBLE)).isEqualTo(3);
        assertThat(Walls.pay(Style.BRICK, stock, 4)).isFalse();
        assertThat(stock.amount(COBBLE)).isEqualTo(3);
    }

    @Test
    void the_cartographer_works_in_daylight() {
        assertThat(Walls.isWorkingHours(500)).isFalse();
        assertThat(Walls.isWorkingHours(6_000)).isTrue();
        assertThat(Walls.isWorkingHours(24_000 + 6_000)).isTrue();
        assertThat(Walls.isWorkingHours(13_000)).isFalse();
    }

    @Test
    void the_wall_hugs_the_whole_village_a_margin_out_from_its_buildings() {
        var center = new Position(0, 64, 0);
        // An L-shaped village: houses along x, then up along z.
        var points = List.of(center, new Position(20, 64, 0), new Position(40, 64, 0), new Position(40, 64, 20),
                new Position(40, 64, 40));

        var wall = Walls.outline(points, center);

        assertThat(wall).isNotEmpty();
        for (var point : points) {
            assertThat(wall).allMatch(at -> distance(at, point) >= Walls.MARGIN - 1.5 - WallTrace.TOLERANCE);
        }
        assertThat(wall).allMatch(at -> points.stream().anyMatch(point -> distance(at, point) <= Walls.MARGIN + Walls.CLOSING));
        // It does not box in the empty corner of the L.
        assertThat(wall).anyMatch(at -> at.x() > 0 && at.x() < 28 && at.z() > 10 && at.z() < 30);
    }

    @Test
    void the_wall_is_closed_side_by_side_but_open_at_the_four_gateways() {
        var center = new Position(0, 64, 0);
        var wall = new HashSet<>(Walls.outline(List.of(center, new Position(8, 64, 8)), center));

        assertThat(wall).noneMatch(at -> Math.abs(at.x()) <= 1 || Math.abs(at.z()) <= 1);
        // Every column has a side neighbour or a gateway beside it: no gaps at the corners.
        assertThat(wall).allMatch(at -> wall.contains(new Position(at.x() + 1, 0, at.z()))
                || wall.contains(new Position(at.x() - 1, 0, at.z())) || wall.contains(new Position(at.x(), 0, at.z() + 1))
                || wall.contains(new Position(at.x(), 0, at.z() - 1)));
    }

    @Test
    void houses_close_together_share_one_wall_and_nothing_inside_is_walled() {
        var center = new Position(0, 64, 0);
        var points = List.of(center, new Position(30, 64, 0), new Position(15, 64, 3));

        var wall = Walls.outline(points, center);

        assertThat(wall).noneMatch(at -> at.x() > 2 && at.x() < 28 && Math.abs(at.z()) < 4);
    }

    @Test
    void a_village_too_large_or_empty_is_not_walled() {
        assertThat(Walls.outline(List.of(), new Position(0, 64, 0))).isEmpty();
        var huge = new java.util.ArrayList<Position>();
        for (int x = 0; x <= 380; x += 10) {
            huge.add(new Position(x, 64, 0));
            huge.add(new Position(x, 64, 380));
            huge.add(new Position(0, 64, x));
            huge.add(new Position(380, 64, x));
        }
        assertThat(Walls.outline(huge, new Position(190, 64, 190))).isEmpty();
    }

    @Test
    void the_wall_runs_in_order_each_column_beside_the_next_in_few_straight_stretches() {
        var center = new Position(0, 64, 0);
        // A village of houses scattered unevenly: the raw edge of its shape wobbles with each.
        var points = List.of(center, new Position(14, 64, 3), new Position(23, 64, -6), new Position(31, 64, 9),
                new Position(9, 64, 17), new Position(-11, 64, 8), new Position(-4, 64, -13), new Position(18, 64, 22));

        var ring = Walls.outline(points, center, false);
        draw(ring, points);

        assertThat(ring).doesNotHaveDuplicates();
        int turns = 0;
        for (int i = 0; i < ring.size(); i++) {
            var a = ring.get(i);
            var b = ring.get((i + 1) % ring.size());
            var c = ring.get((i + 2) % ring.size());
            assertThat(Math.abs(a.x() - b.x()) + Math.abs(a.z() - b.z())).as("columns %s and %s", a, b).isEqualTo(1);
            if (b.x() - a.x() != c.x() - b.x() || b.z() - a.z() != c.z() - b.z()) {
                turns++;
            }
        }
        // No wobble: the wall doubles back (a step one way, then the other, within a few columns)
        // only at its few sharp corners.
        int wobbles = 0;
        for (int i = 0; i < ring.size(); i++) {
            var steps = new java.util.HashSet<String>();
            for (int k = 0; k < 5; k++) {
                var a = ring.get((i + k) % ring.size());
                var b = ring.get((i + k + 1) % ring.size());
                steps.add((b.x() - a.x()) + "," + (b.z() - a.z()));
            }
            if (steps.contains("1,0") && steps.contains("-1,0") || steps.contains("0,1") && steps.contains("0,-1")) {
                wobbles++;
            }
        }
        assertThat(wobbles).isLessThanOrEqualTo(ring.size() / 10);
        assertThat(turns).isLessThan(ring.size());
        // Every house is inside.
        var inside = Walls.interior(ring);
        assertThat(points).allMatch(point -> inside.test(point.x(), point.z()));
    }

    /** The ring, drawn in text for whoever wants to look at it: {@code core/build/reports/walls/ring.txt}. */
    private static void draw(List<Position> ring, List<Position> points) {
        int minX = ring.stream().mapToInt(Position::x).min().orElseThrow();
        int maxX = ring.stream().mapToInt(Position::x).max().orElseThrow();
        int minZ = ring.stream().mapToInt(Position::z).min().orElseThrow();
        int maxZ = ring.stream().mapToInt(Position::z).max().orElseThrow();
        var wall = new HashSet<>(ring);
        var houses = new HashSet<String>();
        points.forEach(point -> houses.add(point.x() + "," + point.z()));
        var text = new StringBuilder();
        for (int z = minZ; z <= maxZ; z++) {
            for (int x = minX; x <= maxX; x++) {
                text.append(wall.contains(new Position(x, 0, z)) ? '#' : houses.contains(x + "," + z) ? 'o' : '.');
            }
            text.append('\n');
        }
        try {
            var file = java.nio.file.Path.of("build", "reports", "walls", "ring.txt");
            java.nio.file.Files.createDirectories(file.getParent());
            java.nio.file.Files.writeString(file, text);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static double distance(Position a, Position b) {
        return Math.sqrt(Math.pow(a.x() - b.x(), 2) + Math.pow(a.z() - b.z(), 2));
    }

    /** RP.6: with its gates where its ways cross, the ring is whole on the axes too. */
    @Test
    void without_axis_gates_the_ring_is_whole_and_contains_the_axis_columns() {
        var center = new Position(0, 64, 0);
        var points = List.of(center, new Position(12, 64, 12), new Position(-12, 64, -12));

        var gated = Walls.outline(points, center);
        var whole = Walls.outline(points, center, false);

        assertThat(whole).containsAll(gated);
        assertThat(whole.size()).isGreaterThan(gated.size());
        assertThat(whole).anyMatch(at -> at.x() == center.x() || at.z() == center.z());
        assertThat(gated).noneMatch(at -> at.x() == center.x() || at.z() == center.z());
    }

    /** A village short of guards to watch its gateways opens fewer of them: never more than its guards allow. */
    @Test
    void the_number_of_gateways_is_proportional_to_the_guards_that_watch_them() {
        assertThat(Walls.gatesAllowed(-3)).as("a village with no guards still has a way in").isEqualTo(Walls.MIN_GATES);
        assertThat(Walls.gatesAllowed(0)).isEqualTo(Walls.MIN_GATES);
        assertThat(Walls.gatesAllowed(1)).isEqualTo(1);
        assertThat(Walls.gatesAllowed(2)).isEqualTo(2);
        assertThat(Walls.gatesAllowed(3)).isEqualTo(3);
        assertThat(Walls.gatesAllowed(4)).isEqualTo(Walls.MAX_AXIS_GATES);
        assertThat(Walls.gatesAllowed(99)).as("never more than the four cardinal gateways").isEqualTo(Walls.MAX_AXIS_GATES);

        var center = new Position(0, 64, 0);
        var points = List.of(center, new Position(12, 64, 12), new Position(-12, 64, -12));
        var whole = Walls.outline(points, center, false);

        var oneGuard = Walls.outline(points, center, Walls.gatesAllowed(1));
        var twoGuards = Walls.outline(points, center, Walls.gatesAllowed(2));
        var fourGuards = Walls.outline(points, center, Walls.gatesAllowed(4));
        var plainA = Walls.outline(points, center);

        assertThat(fourGuards).as("all four gateways open is the same as the plain, unlimited outline").isEqualTo(plainA);
        assertThat(oneGuard.size()).as("fewer guards leave more of the wall standing (fewer gateways open)")
                .isGreaterThan(twoGuards.size());
        assertThat(twoGuards.size()).isGreaterThan(fourGuards.size());
        assertThat(fourGuards.size()).isLessThan(whole.size());
        assertThat(oneGuard.size()).isLessThan(whole.size());
        // Opening more gateways never closes one that was already open: fewer columns stand each time, all of them the smaller garrison's too.
        assertThat(oneGuard).containsAll(twoGuards);
        assertThat(twoGuards).containsAll(fourGuards);
        assertThat(fourGuards).allMatch(whole::contains);
        // No gateways open at all (every column closed) is the same as never cutting any on the axes.
        assertThat(Walls.outline(points, center, 0)).isEqualTo(whole);
    }
}
