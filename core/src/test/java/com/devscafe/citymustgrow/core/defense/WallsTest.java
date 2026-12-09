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
    void walls_come_when_the_village_is_a_town_and_grow_sturdier() {
        assertThat(Walls.styleFor(VillageLevel.HAMLET)).isEmpty();
        assertThat(Walls.styleFor(VillageLevel.VILLAGE)).isEmpty();
        assertThat(Walls.styleFor(VillageLevel.TOWN)).contains(Style.PALISADE);
        assertThat(Walls.styleFor(VillageLevel.WALLED_TOWN)).contains(Style.STONE);
        assertThat(Walls.styleFor(VillageLevel.CITY)).contains(Style.BRICK);
        assertThat(Walls.styleFor(VillageLevel.CAPITAL)).contains(Style.BRICK);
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
        assertThat(Walls.cost(Style.PALISADE, stock)).contains(Map.of(OAK, 1L));
        assertThat(Walls.cost(Style.STONE, stock)).isEmpty();

        stock.deposit(COBBLE, 1);
        assertThat(Walls.cost(Style.STONE, stock)).contains(Map.of(COBBLE, 1L));
        assertThat(Walls.cost(Style.BRICK, stock)).isEmpty();

        stock.deposit(STONE, 2);
        assertThat(Walls.pay(Style.BRICK, stock)).isTrue();
        assertThat(stock.amount(STONE)).isZero();
        assertThat(stock.amount(COBBLE)).isEqualTo(1);
        assertThat(Walls.pay(Style.BRICK, stock)).isFalse();
        assertThat(stock.amount(COBBLE)).isEqualTo(1);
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
            assertThat(wall).allMatch(at -> distance(at, point) >= Walls.MARGIN - 1.5);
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
        for (int x = 0; x <= 300; x += 10) {
            huge.add(new Position(x, 64, 0));
            huge.add(new Position(x, 64, 300));
            huge.add(new Position(0, 64, x));
            huge.add(new Position(300, 64, x));
        }
        assertThat(Walls.outline(huge, new Position(150, 64, 150))).isEmpty();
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
}
