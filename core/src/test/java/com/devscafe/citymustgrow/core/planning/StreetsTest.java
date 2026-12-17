package com.devscafe.citymustgrow.core.planning;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Stockpile;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

class StreetsTest {

    private static final Position CENTER = new Position(0, 64, 0);
    private static final int PLAZA = 4;
    private static final ResourceId GRAVEL = ResourceId.parse("gravel");
    private static final ResourceId COBBLESTONE = ResourceId.parse("cobblestone");

    /** Flat ground at y 64 with ways, water and a step up where told. */
    private static final class Flat implements Footpaths.Ground {
        final TreeSet<Position> ways = new TreeSet<>();
        final TreeSet<Position> water = new TreeSet<>();
        int cliffFromZ = Integer.MAX_VALUE;

        @Override
        public OptionalInt height(int x, int z) {
            return water.contains(new Position(x, 0, z)) ? OptionalInt.empty() : OptionalInt.of(z >= cliffFromZ ? 66 : 64);
        }

        @Override
        public boolean isPath(int x, int z) {
            return ways.contains(new Position(x, 0, z));
        }

        void way(int x, int z) {
            ways.add(new Position(x, 0, z));
        }
    }

    private static List<Position> plan(Position gate, List<Lot> lots, List<Position> closed, Flat ground) {
        return Streets.plan(CENTER, PLAZA, List.of(gate), lots, closed, ground);
    }

    @Test
    void a_town_lays_gravel_and_a_city_cobbles() {
        assertThat(Streets.pavingFor(1)).isEmpty();
        assertThat(Streets.pavingFor(2)).isEmpty();
        assertThat(Streets.pavingFor(3)).contains(Streets.Paving.GRAVEL);
        assertThat(Streets.pavingFor(4)).contains(Streets.Paving.GRAVEL);
        assertThat(Streets.pavingFor(5)).contains(Streets.Paving.COBBLED);
        assertThat(Streets.pavingFor(6)).contains(Streets.Paving.COBBLED);
    }

    @Test
    void the_open_columns_of_the_ring_that_touch_are_one_gateway() {
        var gates = Streets.gates(List.of(new Position(10, 0, -1), new Position(10, 0, 0), new Position(10, 0, 1),
                new Position(-10, 0, 5), new Position(-11, 0, 6)));

        assertThat(gates).hasSize(2).contains(new Position(10, 0, 0));
        assertThat(gates).anyMatch(gate -> gate.x() <= -10);
        assertThat(Streets.gates(List.of())).isEmpty();
    }

    @Test
    void over_open_ground_the_street_runs_straight_from_the_plaza_to_the_gate_three_wide() {
        var street = plan(new Position(0, 0, 20), List.of(), List.of(), new Flat());

        assertThat(street).hasSize(16 * 3)
                .contains(new Position(0, 64, 5), new Position(0, 64, 20), new Position(1, 64, 12), new Position(-1, 64, 12));
        assertThat(street).allMatch(at -> Math.abs(at.x()) <= 1 && at.z() >= 5 && at.z() <= 20);
        // The plaza itself is no street.
        assertThat(street).noneMatch(at -> at.x() * at.x() + at.z() * at.z() <= PLAZA * PLAZA);
    }

    @Test
    void it_follows_the_ways_the_village_has() {
        var ground = new Flat();
        for (int z = 5; z <= 20; z++) {
            ground.way(0, z);
        }
        for (int x = 0; x <= 10; x++) {
            ground.way(x, 20);
        }

        var street = plan(new Position(10, 0, 20), List.of(), List.of(), ground);

        assertThat(street).contains(new Position(5, 64, 20), new Position(0, 64, 12));
        assertThat(street).doesNotContain(new Position(5, 64, 12), new Position(6, 64, 14));
    }

    @Test
    void a_way_already_three_wide_is_not_widened() {
        var ground = new Flat();
        for (int z = 5; z <= 20; z++) {
            for (int x = -1; x <= 1; x++) {
                ground.way(x, z);
            }
        }

        var street = plan(new Position(1, 0, 20), List.of(), List.of(), ground);

        assertThat(street).isNotEmpty().allMatch(at -> Math.abs(at.x()) <= 1);
    }

    @Test
    void it_goes_round_the_lots_and_never_over_the_wall() {
        var house = new Lot(ResourceId.parse("house"), new Position(-3, 64, 10), 7, 3);
        var wall = new ArrayList<Position>();
        for (int x = -8; x <= 8; x++) {
            if (x != 0) {
                wall.add(new Position(x, 0, 20));
            }
        }

        var street = plan(new Position(0, 0, 20), List.of(house), wall, new Flat());

        assertThat(street).contains(new Position(0, 64, 20));
        assertThat(street).noneMatch(at -> at.x() >= -3 && at.x() <= 3 && at.z() >= 10 && at.z() <= 12);
        assertThat(street).noneMatch(at -> at.z() == 20 && at.x() != 0);
    }

    @Test
    void a_gate_nobody_can_walk_to_gets_no_street() {
        var moat = new Flat();
        for (int x = -8; x <= 8; x++) {
            moat.water.add(new Position(x, 0, 10));
        }
        var cliff = new Flat();
        cliff.cliffFromZ = 12;

        assertThat(plan(new Position(0, 0, 20), List.of(), List.of(), moat)).isEmpty();
        assertThat(plan(new Position(0, 0, 20), List.of(), List.of(), cliff)).isEmpty();
        assertThat(Streets.plan(CENTER, PLAZA, List.of(), List.of(), List.of(), new Flat())).isEmpty();
    }

    @Test
    void every_gate_gets_its_branch() {
        var street = Streets.plan(CENTER, PLAZA, List.of(new Position(0, 0, 20), new Position(-20, 0, 0)), List.of(), List.of(),
                new Flat());

        assertThat(street).contains(new Position(0, 64, 20), new Position(-20, 64, 0), new Position(-12, 64, 1));
    }

    @Test
    void every_branch_has_a_centreline_and_none_is_given_twice() {
        var gates = List.of(new Position(0, 0, 20), new Position(2, 0, 20), new Position(-20, 0, 0));
        var planned = Streets.planned(CENTER, PLAZA, gates, List.of(), List.of(), new Flat());

        assertThat(planned.columns()).isEqualTo(Streets.plan(CENTER, PLAZA, gates, List.of(), List.of(), new Flat()));
        assertThat(planned.branches()).isNotEmpty().hasSizeLessThanOrEqualTo(gates.size());
        var seen = new TreeSet<Position>();
        for (var branch : planned.branches()) {
            assertThat(planned.columns()).containsAll(branch);
            for (int i = 1; i < branch.size(); i++) {
                assertThat(Math.abs(branch.get(i).x() - branch.get(i - 1).x()) + Math.abs(branch.get(i).z() - branch.get(i - 1).z()))
                        .isEqualTo(1);
            }
            // Only the column where a branch joins one before it is shared.
            assertThat(branch.subList(0, branch.size() - 1)).noneMatch(seen::contains);
            seen.addAll(branch);
        }
        assertThat(planned.branches().getFirst().getFirst()).isIn(new Position(0, 64, 20), new Position(2, 64, 20),
                new Position(-20, 64, 0));
        assertThat(Streets.planned(CENTER, PLAZA, List.of(), List.of(), List.of(), new Flat())).isEqualTo(Streets.Planned.NONE);
    }

    @Test
    void gravel_is_paid_in_gravel_or_stone_and_cobbles_in_stone() {
        var stock = new Stockpile();
        assertThat(Streets.pay(Streets.Paving.GRAVEL, stock)).isFalse();

        stock.deposit(COBBLESTONE, 2);
        stock.deposit(GRAVEL, 1);
        assertThat(Streets.pay(Streets.Paving.GRAVEL, stock)).isTrue();
        assertThat(stock.amount(GRAVEL)).isZero();
        assertThat(Streets.pay(Streets.Paving.GRAVEL, stock)).isTrue();
        assertThat(Streets.pay(Streets.Paving.COBBLED, stock)).isTrue();
        assertThat(stock.amount(COBBLESTONE)).isZero();
        assertThat(Streets.cost(Streets.Paving.COBBLED, stock)).isEmpty();
    }

    private static final ResourceId HOUSE = ResourceId.parse("house");
    private static final ResourceId BARN = ResourceId.parse("barn");
    private static final Position SOUTH_GATE = new Position(0, 0, 30);

    @Test
    void a_house_alone_between_the_square_and_a_gate_out_of_reach_is_in_the_way() {
        var west = new Lot(BARN, new Position(-8, 64, 10), 5, 3);
        var house = new Lot(HOUSE, new Position(-3, 64, 10), 7, 3);
        var east = new Lot(BARN, new Position(4, 64, 10), 5, 3);
        var lots = List.of(west, house, east);

        assertThat(plan(SOUTH_GATE, lots, List.of(), new Flat())).isEmpty();
        assertThat(Streets.inTheWay(CENTER, PLAZA, List.of(SOUTH_GATE), lots, List.of(house), List.of(), new Flat())).contains(house);
        // With the barns the village's to take down too, the street still asks for one building only: the one it crosses.
        assertThat(Streets.inTheWay(CENTER, PLAZA, List.of(SOUTH_GATE), lots, lots, List.of(), new Flat())).contains(house);
        // Whoever asks says what may come down: were it only a barn, the street would go through the barn.
        assertThat(Streets.inTheWay(CENTER, PLAZA, List.of(SOUTH_GATE), lots, List.of(west), List.of(), new Flat())).contains(west);
        assertThat(Streets.inTheWay(CENTER, PLAZA, List.of(SOUTH_GATE), lots, List.of(), List.of(), new Flat())).isEmpty();
        // Once it is down, the street runs where it stood.
        assertThat(plan(SOUTH_GATE, List.of(west, east), List.of(), new Flat())).contains(new Position(0, 64, 11));
    }

    @Test
    void a_house_the_street_goes_far_round_is_in_the_way_and_one_it_steps_round_is_not() {
        var house = new Lot(HOUSE, new Position(-3, 64, 10), 7, 3);
        var west = new Lot(BARN, new Position(-8, 64, 10), 5, 3);
        var terrace = new Lot(BARN, new Position(4, 64, 10), 27, 3);
        // A second gate to the east widens the land the street may look for a way over.
        var gates = List.of(SOUTH_GATE, new Position(40, 0, 0));

        assertThat(Streets.inTheWay(CENTER, PLAZA, gates, List.of(house), List.of(house), List.of(), new Flat())).isEmpty();
        var lots = List.of(west, house, terrace);
        assertThat(Streets.plan(CENTER, PLAZA, gates, lots, List.of(), new Flat())).contains(new Position(0, 64, 30));
        assertThat(Streets.inTheWay(CENTER, PLAZA, gates, lots, List.of(house), List.of(), new Flat())).contains(house);
    }

    @Test
    void two_houses_in_the_way_are_both_left_standing() {
        var first = new Lot(HOUSE, new Position(-8, 64, 10), 17, 3);
        var second = new Lot(HOUSE, new Position(-8, 64, 16), 17, 3);
        var lots = List.of(first, second);

        assertThat(Streets.inTheWay(CENTER, PLAZA, List.of(SOUTH_GATE), lots, lots, List.of(), new Flat())).isEmpty();
        assertThat(Streets.inTheWay(CENTER, PLAZA, List.of(SOUTH_GATE), lots, List.of(), List.of(), new Flat())).isEmpty();
    }
}
