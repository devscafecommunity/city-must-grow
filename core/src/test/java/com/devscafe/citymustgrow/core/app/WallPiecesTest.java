package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.defense.WallPlan;
import com.devscafe.citymustgrow.core.defense.WallPlan.Column;
import com.devscafe.citymustgrow.core.defense.WallPlan.Ground;
import com.devscafe.citymustgrow.core.defense.Walls;
import com.devscafe.citymustgrow.core.defense.Walls.Style;
import com.devscafe.citymustgrow.core.structure.Anchor;
import com.devscafe.citymustgrow.core.structure.GatehouseGenerator;
import com.devscafe.citymustgrow.core.structure.Outcome;
import com.devscafe.citymustgrow.core.structure.Role;
import com.devscafe.citymustgrow.core.structure.StructurePlan;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.structure.WallTowerGenerator;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.IntFunction;
import java.util.function.ToIntBiFunction;
import org.junit.jupiter.api.Test;

class WallPiecesTest {

    private static final int FLOOR = 64;
    private static final int SIDE = 60;
    private static final long SEED = 42L;

    private static Position at(int x, int z) {
        return new Position(x, 0, z);
    }

    /** A square ring from (0, 0) to (side, side), in the order the wall runs, each column what {@code found} says. */
    private static LinkedHashMap<Position, Column> square(int side, IntFunction<Column> found) {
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

    /** Gateways three wide at the middle of each side of the square, as the cardinal lines cut them. */
    private static IntFunction<Column> gatedAtTheMiddles(int side) {
        return along -> Math.abs(along % side - side / 2) <= Walls.GATE_WIDTH / 2 ? new Column(FLOOR, Ground.WAY)
                : new Column(FLOOR, Ground.LAND);
    }

    private static WallPieces.Ring ring(LinkedHashMap<Position, Column> found, ToIntBiFunction<Integer, Integer> groundAt,
                                        BiPredicate<Integer, Integer> taken) {
        return new WallPieces.Ring(new ArrayList<>(found.keySet()), found, Walls.interior(found.keySet()), groundAt, taken);
    }

    private static WallPieces.Ring level(LinkedHashMap<Position, Column> found) {
        return ring(found, (x, z) -> FLOOR, (x, z) -> false);
    }

    private static StructurePlan drawn(WallPiece piece) {
        return ((Outcome.Built) Structures.generate(piece.recipe())).plan();
    }

    private static int along(List<Position> order, Position a, Position b) {
        int d = Math.abs(order.indexOf(a) - order.indexOf(b));
        return Math.min(d, order.size() - d);
    }

    @Test
    void a_palisade_has_no_towers_nor_gatehouses() {
        var found = square(SIDE, gatedAtTheMiddles(SIDE));

        assertThat(WallPieces.plan(level(found), Style.PALISADE, Landscape.PLAINS, SEED, List.of())).isEmpty();
    }

    @Test
    void every_gateway_gets_a_gatehouse_its_passage_over_the_gap_and_turned_to_the_village() {
        var found = square(SIDE, gatedAtTheMiddles(SIDE));

        var pieces = WallPieces.plan(level(found), Style.STONE, Landscape.PLAINS, SEED, List.of());

        var gates = pieces.stream().filter(piece -> piece.kind() == WallPiece.Kind.GATEHOUSE).toList();
        var gaps = found.entrySet().stream().filter(entry -> entry.getValue().ground() == Ground.WAY).map(Map.Entry::getKey).toList();
        assertThat(gates).hasSize(4);
        assertThat(gates.stream().flatMap(gate -> gate.passage().stream()).toList()).containsAll(gaps);
        assertThat(gates).extracting(WallPiece::center)
                .containsExactlyInAnyOrder(at(SIDE / 2, 0), at(SIDE, SIDE / 2), at(SIDE - SIDE / 2, SIDE), at(0, SIDE - SIDE / 2));
        for (var gate : gates) {
            var inward = gate.inward();
            assertThat(Walls.interior(found.keySet()).test(gate.center().x() + inward.x(), gate.center().z() + inward.z()))
                    .as("the village is on the gate's inner side: " + gate).isTrue();
            assertThat(gate.recipe().palette()).isEqualTo(WallPieces.palette(Landscape.PLAINS, Style.STONE)).endsWith("_stone");
        }
    }

    @Test
    void towers_stand_at_the_turns_and_along_the_wall_never_near_a_gate_nor_on_one_another() {
        int side = 100;
        var found = square(side, gatedAtTheMiddles(side));
        var order = new ArrayList<>(found.keySet());

        var pieces = WallPieces.plan(level(found), Style.STONE, Landscape.PLAINS, SEED, List.of());

        var towers = pieces.stream().filter(piece -> piece.kind() == WallPiece.Kind.TOWER).toList();
        var gates = pieces.stream().filter(piece -> piece.kind() == WallPiece.Kind.GATEHOUSE).toList();
        // A tower by each of the four corners, its end against the turn.
        for (var corner : List.of(at(side, 0), at(side, side), at(0, side), at(0, 0))) {
            assertThat(towers).as("a tower by the corner " + corner)
                    .anyMatch(tower -> along(order, tower.center(), corner) == tower.halfAlong() + 1);
        }
        // And more along the sides: no stretch of a hundred goes without one between its corner and its gate.
        assertThat(towers.size()).isGreaterThan(8);
        for (var tower : towers) {
            for (var gate : gates) {
                assertThat(along(order, tower.center(), gate.center()) - tower.halfAlong() - gate.halfAlong() - 1)
                        .as(tower + " from " + gate).isGreaterThanOrEqualTo(WallPieces.GATE_CLEARANCE);
            }
            for (var other : towers) {
                if (other != tower) {
                    assertThat(along(order, tower.center(), other.center())).isGreaterThanOrEqualTo(WallPieces.APART);
                }
            }
        }
        for (var piece : pieces) {
            for (var other : pieces) {
                if (other != piece) {
                    assertThat(piece.lot().overlaps(other.lot(), 0)).as(piece + " and " + other).isFalse();
                }
            }
            // The wall's line runs through it, and no other column of the ring is under it.
            var line = Set.copyOf(piece.line());
            assertThat(found.keySet()).containsAll(line);
            assertThat(piece.footprint()).filteredOn(cell -> !line.contains(cell)).noneMatch(found::containsKey);
        }
    }

    @Test
    void the_same_ring_always_gets_the_same_pieces() {
        var found = square(SIDE, gatedAtTheMiddles(SIDE));

        var once = WallPieces.plan(level(found), Style.BRICK, Landscape.DESERT, SEED, List.of());
        var again = WallPieces.plan(level(found), Style.BRICK, Landscape.DESERT, SEED, List.of());

        assertThat(once).isNotEmpty().isEqualTo(again);
        assertThat(once).allMatch(piece -> piece.recipe().palette().equals("sandstone_brick"));
    }

    @Test
    void a_city_builds_them_bigger_and_taller() {
        var found = square(SIDE, gatedAtTheMiddles(SIDE));

        var town = WallPieces.plan(level(found), Style.STONE, Landscape.PLAINS, SEED, List.of());
        var city = WallPieces.plan(level(found), Style.BRICK, Landscape.PLAINS, SEED, List.of());

        assertThat(town).allMatch(piece -> piece.recipe().width() == 7);
        assertThat(city).filteredOn(piece -> piece.kind() == WallPiece.Kind.TOWER)
                .isNotEmpty().allMatch(tower -> tower.recipe().width() == 9 && tower.recipe().floors() == 2);
        assertThat(city).filteredOn(piece -> piece.kind() == WallPiece.Kind.GATEHOUSE)
                .hasSize(4).allMatch(gate -> gate.recipe().width() == 9 && gate.recipe().depth() == 19);
    }

    @Test
    void nothing_stands_on_a_lot_nor_on_rough_ground_nor_where_the_wall_would_not_meet_its_walk() {
        var found = square(SIDE, gatedAtTheMiddles(SIDE));
        var plain = WallPieces.plan(level(found), Style.STONE, Landscape.PLAINS, SEED, List.of());
        var gateNorth = plain.stream().filter(piece -> piece.center().equals(at(SIDE / 2, 0))).findFirst().orElseThrow();
        var lot = gateNorth.lot();

        // A lot reaching under the north gatehouse: that gate stays a plain gateway.
        var lotted = WallPieces.plan(ring(found, (x, z) -> FLOOR, (x, z) -> x == lot.maxX() && z == lot.maxZ()), Style.STONE,
                Landscape.PLAINS, SEED, List.of());
        assertThat(lotted).noneMatch(piece -> piece.center().equals(gateNorth.center()));
        assertThat(lotted).allMatch(piece -> !piece.covers(lot.maxX(), lot.maxZ()));

        // A pit beside the wall, three deep: nothing stands over it.
        var pitted = WallPieces.plan(ring(found, (x, z) -> x == lot.maxX() && z == lot.maxZ() ? FLOOR - 3 : FLOOR,
                (x, z) -> false), Style.STONE, Landscape.PLAINS, SEED, List.of());
        assertThat(pitted).allMatch(piece -> !piece.covers(lot.maxX(), lot.maxZ()));

        // The whole north side two blocks up from its gate on: the wall would not meet the gatehouse's walk.
        var stepped = square(SIDE, along -> {
            var column = gatedAtTheMiddles(SIDE).apply(along);
            return along < SIDE && along >= SIDE / 2 + 8 ? new Column(FLOOR + 2, column.ground()) : column;
        });
        var onSlope = WallPieces.plan(ring(stepped, (x, z) -> FLOOR, (x, z) -> false), Style.STONE, Landscape.PLAINS, SEED,
                List.of());
        assertThat(onSlope).noneMatch(piece -> piece.center().equals(gateNorth.center()));
    }

    @Test
    void pieces_standing_are_kept_while_the_ring_runs_through_them_in_the_same_style() {
        var found = square(SIDE, gatedAtTheMiddles(SIDE));
        var first = WallPieces.plan(level(found), Style.STONE, Landscape.PLAINS, SEED, List.of());
        var started = first.getFirst();
        // Raised: its columns of the ring are its own now, and the ground under it is its.
        var raised = new LinkedHashMap<Position, Column>();
        found.forEach((column, was) -> raised.put(column, started.line().contains(column)
                ? new Column(started.floor(), Ground.TOWER) : was));

        var again = WallPieces.plan(level(raised), Style.STONE, Landscape.PLAINS, SEED, List.of(started));
        assertThat(again).contains(started);

        // In stone bricks, the town's stone tower is not the city's: it is not kept.
        var city = WallPieces.plan(level(raised), Style.BRICK, Landscape.PLAINS, SEED, List.of(started));
        assertThat(city).doesNotContain(started);

        // A ring that moved away from it: not kept either.
        var moved = new LinkedHashMap<Position, Column>();
        found.forEach((column, was) -> moved.put(at(column.x(), column.z() + 5), was));
        assertThat(WallPieces.plan(level(moved), Style.STONE, Landscape.PLAINS, SEED, List.of(started)))
                .doesNotContain(started);
    }

    @Test
    void a_raised_piece_takes_its_columns_out_of_the_walls_plan_and_the_stretches_end_against_it() {
        var found = square(SIDE, along -> new Column(FLOOR, Ground.LAND));
        var tower = WallPieces.plan(level(found), Style.STONE, Landscape.PLAINS, SEED, List.of()).getFirst();
        var raised = new LinkedHashMap<Position, Column>();
        found.forEach((column, was) -> raised.put(column, tower.line().contains(column) ? new Column(FLOOR, Ground.TOWER) : was));

        var plan = WallPlan.of(raised, Style.STONE);

        assertThat(plan.columns()).doesNotContainAnyElementsOf(tower.line()).hasSize(found.size() - tower.line().size());
        assertThat(plan.stretches()).hasSize(1);
        // The cartographer keeps the stairs off the pieces' ground.
        var interior = Walls.interior(found.keySet());
        assertThat(plan.stairs((x, z) -> interior.test(x, z) && !tower.covers(x, z), (x, z) -> FLOOR)).isNotEmpty()
                .allMatch(stair -> stair.cells().stream().noneMatch(cell -> tower.covers(cell.x(), cell.z())));
    }

    /**
     * The contract with the generators: the wall's line through the middle column of the grid,
     * the doors onto the walk on it a storey up, the passage across the middle of a gatehouse;
     * turned onto the ring, the line lands on the ring's columns and the door at the foot faces the village.
     */
    @Test
    void the_generators_draw_the_wall_through_the_middle_of_the_grid_and_it_lands_on_the_ring_however_turned() {
        var found = square(SIDE, gatedAtTheMiddles(SIDE));
        var pieces = new ArrayList<WallPiece>();
        pieces.addAll(WallPieces.plan(level(found), Style.STONE, Landscape.PLAINS, SEED, List.of()));
        pieces.addAll(WallPieces.plan(level(found), Style.BRICK, Landscape.TAIGA, SEED, List.of()));
        var rotations = new HashSet<Integer>();
        for (var piece : pieces) {
            var plan = drawn(piece);
            var grid = plan.grid();
            int mid = piece.halfAcross();
            assertThat(WallTowerGenerator.walkDoors(plan)).as("doors onto the walk of " + piece.recipe().id())
                    .hasSize(2).allMatch(door -> door.x() == mid && door.y() == Walls.RAMPART + 1);
            for (int z : new int[] {0, grid.depth() - 1}) {
                for (int y = 1; y <= Walls.RAMPART; y++) {
                    assertThat(grid.role(mid, y, z).solid()).as("the stub at z " + z + " y " + y).isTrue();
                }
            }
            if (piece.kind() == WallPiece.Kind.GATEHOUSE) {
                int middle = piece.halfAlong();
                for (int x = 0; x < grid.width(); x++) {
                    for (int z = middle - 1; z <= middle + 1; z++) {
                        assertThat(grid.role(x, 1, z)).as("the passage at x " + x + " z " + z).isEqualTo(Role.CLEAR);
                        assertThat(grid.role(x, 2, z)).isEqualTo(Role.CLEAR);
                    }
                }
            }
            // Turned onto the ring.
            var blueprint = Structures.emit(piece.recipe()).orElseThrow().blueprint();
            var line = Set.copyOf(piece.line());
            for (int z = 0; z < grid.depth(); z++) {
                var put = Orientation.place(piece.lot(), blueprint, piece.rotation(), new Placement(mid, 0, z, 0, Placement.Kind.SOLID));
                assertThat(line).contains(new Position(put.x(), 0, put.z()));
                assertThat(put.y()).isEqualTo(piece.floor() - 1);
            }
            var foot = plan.anchors(Anchor.Kind.ENTRANCE).stream().filter(door -> door.y() == 1).findFirst().orElseThrow();
            var outside = Orientation.place(piece.lot(), blueprint, piece.rotation(),
                    new Placement(foot.x() + foot.facing().dx(), 0, foot.z() + foot.facing().dz(), 0, Placement.Kind.SOLID));
            var inward = piece.inward();
            if (piece.kind() == WallPiece.Kind.TOWER) {
                assertThat((outside.x() - piece.center().x()) * inward.x() + (outside.z() - piece.center().z()) * inward.z())
                        .as("the door at the foot of " + piece + " opens to the village").isPositive();
            }
            rotations.add(piece.rotation());
        }
        assertThat(rotations).containsExactlyInAnyOrder(0, 1, 2, 3);
        assertThat(pieces.stream().map(WallPiece::kind).distinct()).contains(WallPiece.Kind.TOWER, WallPiece.Kind.GATEHOUSE);
        assertThat(GatehouseGenerator.GATE_WIDTH).isEqualTo(Walls.GATE_WIDTH);
    }

    @Test
    void a_piece_is_read_back_from_its_recipe() {
        var found = square(SIDE, gatedAtTheMiddles(SIDE));
        var piece = WallPieces.plan(level(found), Style.STONE, Landscape.PLAINS, SEED, List.of()).getFirst();

        assertThat(WallPiece.of(piece.recipe(), piece.center(), piece.rotation(), piece.floor())).contains(piece);
        assertThat(WallPiece.of(new StructureRecipe("house", 1, 7, 7, "oak", 1L), piece.center(), 0, FLOOR))
                .as("a house is no piece of the wall").isEmpty();
        assertThat(piece.foot()).satisfies(foot -> assertThat(piece.covers(foot.x(), foot.z())).isFalse());
        assertThat(piece.foot()).satisfies(foot -> assertThat(piece.covers(foot.x(), foot.z(), 1)).isTrue());
    }
}
