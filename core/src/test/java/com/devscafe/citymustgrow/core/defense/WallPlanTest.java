package com.devscafe.citymustgrow.core.defense;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.defense.WallPlan.Column;
import com.devscafe.citymustgrow.core.defense.WallPlan.Ground;
import com.devscafe.citymustgrow.core.defense.Walls.Style;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.IntFunction;
import org.junit.jupiter.api.Test;

class WallPlanTest {

    private static final int FLOOR = 64;

    private static Position at(int x, int z) {
        return new Position(x, 0, z);
    }

    /** A square ring from (0, 0) to (side, side), each column what {@code found} says of its place along the ring. */
    private static Map<Position, Column> square(int side, IntFunction<Column> found) {
        var ring = new LinkedHashMap<Position, Column>();
        int along = 0;
        for (int x = 0; x < side; x++) {
            ring.put(at(x, 0), found.apply(along++));
        }
        for (int z = 0; z < side; z++) {
            ring.put(at(side, z), found.apply(along++));
        }
        for (int x = side; x > 0; x--) {
            ring.put(at(x, side), found.apply(along++));
        }
        for (int z = side; z > 0; z--) {
            ring.put(at(0, z), found.apply(along++));
        }
        return ring;
    }

    private static Column land(int floor) {
        return new Column(floor, Ground.LAND);
    }

    @Test
    void on_dry_level_ground_the_whole_ring_is_walled_at_the_styles_height() {
        var ring = square(20, along -> land(FLOOR));

        var plan = WallPlan.of(ring, Style.STONE);

        assertThat(plan.columns()).containsExactlyInAnyOrderElementsOf(ring.keySet());
        assertThat(plan.columns()).allMatch(column -> plan.top(column).orElseThrow() == FLOOR + Walls.RAMPART);
        assertThat(plan.stretches()).hasSize(1);
        assertThat(plan.shutByNature()).isFalse();
        assertThat(WallPlan.of(ring, Style.PALISADE).top(at(5, 0))).hasValue(FLOOR + 2);
    }

    @Test
    void water_is_not_walled_the_wall_runs_on_the_land_side_from_water_to_water() {
        // The first side of the square, and half of the next, are sea.
        var ring = square(20, along -> along < 30 ? new Column(FLOOR - 1, Ground.WATER) : land(FLOOR));

        var plan = WallPlan.of(ring, Style.STONE);

        assertThat(plan.waterColumns()).isEqualTo(30);
        assertThat(plan.columns()).hasSize(50).noneMatch(column -> ring.get(column).ground() == Ground.WATER);
        assertThat(plan.top(at(5, 0))).isEmpty();
        assertThat(plan.stretches()).hasSize(1);
    }

    @Test
    void a_scrap_of_land_between_two_waters_is_left_alone() {
        // Sea all along, but for a spit of six columns and a shore of thirty.
        var ring = square(20, along -> (along >= 10 && along < 16) || (along >= 40 && along < 70) ? land(FLOOR)
                : new Column(FLOOR - 1, Ground.WATER));

        var plan = WallPlan.of(ring, Style.STONE);

        assertThat(plan.columns()).hasSize(30);
        assertThat(plan.top(at(12, 0))).as("the spit is not walled").isEmpty();
    }

    @Test
    void a_short_stretch_is_walled_where_no_water_is_about_and_where_the_world_is_not_all_seen() {
        // No water: gateways cut the ring in short pieces, all walled.
        var gated = WallPlan.of(square(20, along -> along % 10 < 3 ? new Column(FLOOR, Ground.WAY) : land(FLOOR)), Style.STONE);
        assertThat(gated.columns()).hasSize(80 - 8 * 3);
        assertThat(gated.stretches()).hasSize(8);

        // A short piece of land that goes on where the world is not loaded may be long: it is walled.
        var unsure = WallPlan.of(square(20, along -> along < 5 ? land(FLOOR) : along < 8 ? new Column(0, Ground.UNKNOWN)
                : new Column(FLOOR - 1, Ground.WATER)), Style.STONE);
        assertThat(unsure.columns()).hasSize(5);
        assertThat(unsure.shutByNature()).isFalse();
    }

    @Test
    void a_village_with_water_all_round_is_shut_by_nature() {
        var plan = WallPlan.of(square(20, along -> new Column(FLOOR - 1, Ground.WATER)), Style.STONE);

        assertThat(plan.columns()).isEmpty();
        assertThat(plan.shutByNature()).isTrue();
        // A ring not all seen is not known to be shut.
        assertThat(WallPlan.of(square(20, along -> new Column(0, Ground.UNKNOWN)), Style.STONE).shutByNature()).isFalse();
    }

    @Test
    void a_tree_in_the_way_is_no_column_but_counts_as_land() {
        var ring = square(20, along -> along == 45 ? new Column(FLOOR + 6, Ground.BLOCKED)
                : along < 30 ? new Column(FLOOR - 1, Ground.WATER) : land(FLOOR));

        var plan = WallPlan.of(ring, Style.STONE);

        assertThat(plan.columns()).hasSize(49);
        // The tree's height raises nobody.
        assertThat(plan.columns()).allMatch(column -> plan.top(column).orElseThrow() == FLOOR + Walls.RAMPART);
    }

    @Test
    void the_walk_of_a_block_wall_never_drops_more_than_a_block_between_two_columns() {
        // The ground rises three blocks at once half way along the first side.
        var ring = square(20, along -> land(along >= 10 && along < 20 ? FLOOR + 3 : FLOOR));

        var plan = WallPlan.of(ring, Style.STONE);

        assertThat(plan.top(at(10, 0))).hasValue(FLOOR + 3 + Walls.RAMPART);
        assertThat(plan.top(at(9, 0))).hasValue(FLOOR + 2 + Walls.RAMPART);
        assertThat(plan.top(at(8, 0))).hasValue(FLOOR + 1 + Walls.RAMPART);
        assertThat(plan.top(at(7, 0))).hasValue(FLOOR + Walls.RAMPART);
        for (var column : plan.columns()) {
            for (var next : new Position[] {at(column.x() + 1, column.z()), at(column.x(), column.z() + 1)}) {
                plan.top(next).ifPresent(top -> assertThat(Math.abs(top - plan.top(column).orElseThrow()))
                        .as("the walk between %s and %s", column, next).isLessThanOrEqualTo(1));
            }
        }
    }

    @Test
    void at_a_cliff_the_wall_is_raised_only_so_far_and_the_walk_breaks() {
        var ring = square(20, along -> land(along >= 10 && along < 20 ? FLOOR + 12 : FLOOR));

        var plan = WallPlan.of(ring, Style.BRICK);

        assertThat(plan.top(at(9, 0))).hasValue(FLOOR + Walls.RAMPART + WallPlan.MAX_RAISE);
        assertThat(plan.columns()).allMatch(column -> plan.top(column).orElseThrow() - ring.get(column).floor()
                <= Walls.RAMPART + WallPlan.MAX_RAISE);
    }

    @Test
    void a_palisade_only_stands_as_high_as_its_neighbour_up_a_step() {
        var ring = square(20, along -> land(along >= 10 && along < 20 ? FLOOR + 1 : FLOOR));

        var plan = WallPlan.of(ring, Style.PALISADE);

        assertThat(plan.top(at(9, 0))).hasValue(FLOOR + 3);
        assertThat(plan.top(at(8, 0))).as("the raise does not run on down the fence").hasValue(FLOOR + 2);
        assertThat(plan.top(at(10, 0))).hasValue(FLOOR + 3);
    }

    @Test
    void each_stretch_of_a_block_wall_has_stairs_going_in_from_by_its_ends() {
        // A gateway in the middle of the first side: one stretch, two ends.
        var ring = square(20, along -> along >= 9 && along <= 11 ? new Column(FLOOR, Ground.WAY) : land(FLOOR));
        var plan = WallPlan.of(ring, Style.STONE);
        var inside = Walls.interior(ring.keySet());

        var stairs = plan.stairs(inside, (x, z) -> FLOOR);

        assertThat(stairs).hasSize(2);
        assertThat(stairs).extracting(WallPlan.Stair::wall).containsExactlyInAnyOrder(at(8, 0), at(12, 0));
        for (var stair : stairs) {
            assertThat(stair.steps()).isEqualTo(Walls.RAMPART);
            assertThat(stair.dx()).isZero();
            assertThat(stair.dz()).as("the steps go in, not out").isEqualTo(1);
            assertThat(stair.cells()).hasSize(Walls.RAMPART).allMatch(cell -> inside.test(cell.x(), cell.z()));
            assertThat(stair.cell(1)).isEqualTo(at(stair.wall().x(), 1));
        }
        assertThat(WallPlan.of(ring, Style.PALISADE).stairs(inside, (x, z) -> FLOOR)).isEmpty();
    }

    @Test
    void a_walked_wall_has_battlements_hung_all_along_its_outer_side_and_round_its_corners() {
        var ring = square(20, along -> land(FLOOR));
        var plan = WallPlan.of(ring, Style.BRICK);
        var inside = Walls.interior(ring.keySet());

        var battlements = plan.battlements(inside);

        assertThat(battlements).allMatch(piece -> !inside.test(piece.cell().x(), piece.cell().z())
                && !ring.containsKey(piece.cell()) && piece.top() == FLOOR + Walls.RAMPART);
        // The north side runs along z -1, its corbels turned south, to the wall; merlons every other cell.
        var north = battlements.stream().filter(piece -> piece.cell().z() == -1 && piece.cell().x() >= 1
                && piece.cell().x() <= 19).toList();
        assertThat(north).hasSize(19).allMatch(piece -> piece.dx() == 0 && piece.dz() == 1 && !piece.corner());
        assertThat(north.stream().filter(WallPlan.Battlement::merlon)).hasSizeBetween(9, 10);
        assertThat(north).allMatch(piece -> piece.merlon() != north.stream().filter(other ->
                other.cell().x() == piece.cell().x() + 1).findFirst().map(WallPlan.Battlement::merlon).orElse(!piece.merlon()));
        // Each outer corner of the square is closed by a corner piece.
        assertThat(battlements.stream().filter(WallPlan.Battlement::corner).map(WallPlan.Battlement::cell))
                .containsExactlyInAnyOrder(at(-1, -1), at(21, -1), at(21, 21), at(-1, 21));
        assertThat(battlements.getFirst().bottom()).isEqualTo(FLOOR + Walls.RAMPART - 1);
        assertThat(WallPlan.of(ring, Style.PALISADE).battlements(inside)).isEmpty();
    }

    @Test
    void no_battlement_hangs_over_a_gateway_or_the_water() {
        var ring = square(20, along -> along >= 9 && along <= 11 ? new Column(FLOOR, Ground.WAY)
                : along >= 40 && along < 60 ? new Column(FLOOR, Ground.WATER) : land(FLOOR));
        var plan = WallPlan.of(ring, Style.STONE);

        var cells = plan.battlements(Walls.interior(ring.keySet())).stream().map(WallPlan.Battlement::cell).toList();

        assertThat(cells).doesNotContain(at(9, -1), at(10, -1), at(11, -1)).contains(at(8, -1), at(12, -1));
        assertThat(cells).doesNotContain(at(10, 21), at(5, 21));
    }

    @Test
    void a_short_stretch_has_no_stairs_a_middling_one_a_flight_and_no_two_flights_share_a_step() {
        // Gateways every ten columns: stretches of seven, too short for a walk.
        var pieces = WallPlan.of(square(20, along -> along % 10 < 3 ? new Column(FLOOR, Ground.WAY) : land(FLOOR)), Style.STONE);
        assertThat(pieces.stairs(Walls.interior(square(20, along -> land(FLOOR)).keySet()), (x, z) -> FLOOR)).isEmpty();

        // One gateway and the sea: a stretch of 27 columns, one flight.
        var shore = square(20, along -> along < 3 ? new Column(FLOOR, Ground.WAY) : along < 30 ? land(FLOOR)
                : new Column(FLOOR - 1, Ground.WATER));
        var middling = WallPlan.of(shore, Style.STONE);
        assertThat(middling.stairs(Walls.interior(shore.keySet()), (x, z) -> FLOOR)).hasSize(1);

        // A small ring cut by two gateways at a corner: the flights from either side would cross; they do not.
        var corner = square(40, along -> along < 3 || (along >= 37 && along < 40) ? new Column(FLOOR, Ground.WAY) : land(FLOOR));
        var flights = WallPlan.of(corner, Style.STONE).stairs(Walls.interior(corner.keySet()), (x, z) -> FLOOR);
        var steps = flights.stream().flatMap(stair -> stair.cells().stream()).toList();
        assertThat(flights).isNotEmpty();
        assertThat(steps).doesNotHaveDuplicates();
    }

    @Test
    void stairs_go_where_there_is_ground_for_every_step() {
        var ring = square(20, along -> along >= 9 && along <= 11 ? new Column(FLOOR, Ground.WAY) : land(FLOOR));
        var plan = WallPlan.of(ring, Style.STONE);
        var inside = Walls.interior(ring.keySet());

        // A pond inside, by the gate's west end: the stairs are further along the wall.
        var stairs = plan.stairs(inside, (x, z) -> x >= 5 && x <= 8 && z <= 6 ? Integer.MIN_VALUE : FLOOR);

        assertThat(stairs).extracting(WallPlan.Stair::wall).contains(at(12, 0)).doesNotContain(at(8, 0));
        assertThat(stairs).hasSize(2).allMatch(stair -> stair.cells().stream()
                .noneMatch(cell -> cell.x() >= 5 && cell.x() <= 8 && cell.z() <= 6));
        // Nowhere to stand at all: no stairs, and no harm.
        assertThat(plan.stairs(inside, (x, z) -> Integer.MIN_VALUE)).isEmpty();
    }

    @Test
    void the_inside_of_a_ring_is_what_it_goes_round() {
        var inside = Walls.interior(square(20, along -> land(FLOOR)).keySet());

        assertThat(inside.test(10, 10)).isTrue();
        assertThat(inside.test(1, 1)).isTrue();
        assertThat(inside.test(0, 5)).as("the ring itself").isFalse();
        assertThat(inside.test(-1, 5)).isFalse();
        assertThat(inside.test(25, 25)).isFalse();
    }
}
