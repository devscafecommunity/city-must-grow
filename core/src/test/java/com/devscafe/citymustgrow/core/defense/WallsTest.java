package com.devscafe.citymustgrow.core.defense;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.defense.Walls.Style;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Stockpile;
import com.devscafe.citymustgrow.core.village.VillageTier;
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
    void walls_come_with_the_town_hall_and_grow_sturdier() {
        assertThat(Walls.styleFor(VillageTier.HAMLET)).isEmpty();
        assertThat(Walls.styleFor(VillageTier.VILLAGE)).contains(Style.PALISADE);
        assertThat(Walls.styleFor(VillageTier.TOWN)).contains(Style.STONE);
        assertThat(Walls.styleFor(VillageTier.CITY)).contains(Style.BRICK);
    }

    @Test
    void the_ring_goes_round_every_lot_and_the_plaza_with_a_margin() {
        var center = new Position(0, 64, 0);
        var house = new Lot(HOUSE, new Position(10, 64, -3), 5, 5);

        var ring = Walls.ring(List.of(house), center);

        int minX = -Walls.PLAZA - Walls.MARGIN;
        int maxX = 14 + Walls.MARGIN;
        int minZ = -Walls.PLAZA - Walls.MARGIN;
        int maxZ = Walls.PLAZA + Walls.MARGIN;
        assertThat(ring).allMatch(at -> at.x() == minX || at.x() == maxX || at.z() == minZ || at.z() == maxZ);
        assertThat(ring).allMatch(at -> at.x() >= minX && at.x() <= maxX && at.z() >= minZ && at.z() <= maxZ);
        assertThat(new HashSet<>(ring)).hasSameSizeAs(ring);
        int perimeter = 2 * (maxX - minX) + 2 * (maxZ - minZ);
        assertThat(ring).hasSize(perimeter - 4 * Walls.GATE_WIDTH);
        assertThat(ring).contains(new Position(minX, 0, minZ), new Position(maxX, 0, maxZ));
    }

    @Test
    void each_side_has_an_open_gateway_in_its_middle() {
        var ring = Walls.ring(List.of(), new Position(0, 64, 0));
        int edge = Walls.PLAZA + Walls.MARGIN;

        assertThat(ring).doesNotContain(new Position(0, 0, -edge), new Position(1, 0, -edge), new Position(-1, 0, -edge),
                new Position(edge, 0, 0), new Position(0, 0, edge), new Position(-edge, 0, 0));
        assertThat(ring).contains(new Position(2, 0, -edge), new Position(-2, 0, edge));
    }

    @Test
    void a_village_too_spread_out_is_not_walled() {
        var far = new Lot(HOUSE, new Position(300, 64, 0), 5, 5);

        assertThat(Walls.ring(List.of(far), new Position(0, 64, 0))).isEmpty();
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
}
