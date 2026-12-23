package com.devscafe.citymustgrow.core.planning;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.planning.Terrain.Column;
import com.devscafe.citymustgrow.core.planning.Terrain.Surface;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/** The avenues a village grows along: lines out of its square, at bearings drawn from the seed and never the grid's. */
class AvenuesTest {

    private static final ResourceId HOUSE = ResourceId.parse("citymustgrow:house");
    private static final Position CENTER = new Position(100, 64, -40);
    /** Due east of the square: x grows along it, z stays. */
    private static final Avenues EAST = Avenues.at(CENTER, 0);
    /** South-east, across the grid. */
    private static final Avenues DIAGONAL = Avenues.at(CENTER, 45);

    private static List<Avenues> manyVillages() {
        var villages = new ArrayList<Avenues>();
        for (long seed = 1; seed <= 40; seed++) {
            for (int at = 0; at < 25; at++) {
                villages.add(Avenues.of(seed * 7_919, new Position(at * 331 - 4_000, 64, at * 173 - 2_000)));
            }
        }
        return villages;
    }

    private static int apart(int one, int other) {
        int turn = Math.floorMod(one - other, 360);
        return Math.min(turn, 360 - turn);
    }

    private static Lot lot(int x, int z, int width, int depth) {
        return new Lot(HOUSE, new Position(x, 64, z), width, depth);
    }

    @Test
    void a_village_has_three_or_four_avenues_none_along_the_grid_and_none_beside_another() {
        var counts = new TreeSet<Integer>();
        for (var avenues : manyVillages()) {
            counts.add(avenues.bearings().size());
            for (int bearing : avenues.bearings()) {
                assertThat(bearing).isBetween(0, 359);
                int fromAxis = Math.min(bearing % 90, 90 - bearing % 90);
                assertThat(fromAxis).as("degrees between the avenue at %d and the grid", bearing).isGreaterThanOrEqualTo(15);
            }
            for (int one = 0; one < avenues.bearings().size(); one++) {
                for (int other = one + 1; other < avenues.bearings().size(); other++) {
                    assertThat(apart(avenues.bearings().get(one), avenues.bearings().get(other)))
                            .as("degrees between two avenues of %s", avenues.bearings()).isGreaterThanOrEqualTo(36);
                }
            }
        }
        assertThat(counts).containsExactly(3, 4);
    }

    @Test
    void the_same_seed_and_square_give_the_same_avenues_and_another_square_or_seed_others() {
        var here = Avenues.of(20_261_220L, CENTER);

        assertThat(Avenues.of(20_261_220L, CENTER)).isEqualTo(here);
        assertThat(here.center()).isEqualTo(CENTER);

        var distinct = new TreeSet<String>();
        manyVillages().forEach(avenues -> distinct.add(avenues.bearings().toString()));
        assertThat(distinct.size()).as("different layouts among 1000 villages").isGreaterThan(900);
        assertThat(Avenues.of(20_261_221L, CENTER).bearings()).isNotEqualTo(here.bearings());
        assertThat(Avenues.of(20_261_220L, new Position(101, 64, -40)).bearings()).isNotEqualTo(here.bearings());
        assertThat(Avenues.of(20_261_220L, new Position(100, 64, -39)).bearings()).isNotEqualTo(here.bearings());
    }

    @Test
    void a_lot_keeps_clear_of_an_avenue_past_the_heart_of_the_village() {
        // The line runs along the columns z = -40; three columns to each side of them are kept clear too.
        assertThat(EAST.crosses(lot(130, -43, 6, 6))).as("a lot the line runs through").isTrue();
        assertThat(EAST.crosses(lot(130, -37, 6, 6))).as("its nearest column three south of the line's").isTrue();
        assertThat(EAST.crosses(lot(130, -36, 6, 6))).as("its nearest column four south of the line's").isFalse();
        assertThat(EAST.crosses(lot(130, -48, 6, 6))).as("its nearest column three north of the line's").isTrue();
        assertThat(EAST.crosses(lot(130, -49, 6, 6))).as("its nearest column four north of the line's").isFalse();
        assertThat(EAST.crosses(lot(60, -43, 6, 6))).as("a lot behind the square: an avenue runs one way only").isFalse();
        // The heart of the village is the square's: the avenues leave from its edge.
        assertThat(EAST.crosses(lot(103, -43, 6, 6))).as("a lot by the square, within the heart").isFalse();
        assertThat(EAST.crosses(lot(100 + Avenues.HEART, -43, 6, 6))).as("a lot at the edge of the heart").isTrue();

        assertThat(DIAGONAL.crosses(lot(128, -12, 5, 5))).as("a lot on the diagonal").isTrue();
        assertThat(DIAGONAL.crosses(lot(128, -30, 5, 5))).as("a lot well north of the diagonal").isFalse();
        assertThat(Avenues.NONE.crosses(lot(130, -43, 6, 6))).isFalse();
    }

    @Test
    void land_along_an_avenue_counts_as_nearer_the_square_than_land_between_two() {
        // Forty blocks out: on the avenue as far as it is; straight off it, twice as far.
        assertThat(EAST.reach(40, 0)).isEqualTo(40.0);
        assertThat(EAST.reach(0, 40)).isEqualTo(80.0);
        assertThat(EAST.reach(-40, 0)).as("behind the square, off the avenue by all its distance").isEqualTo(80.0);
        assertThat(EAST.reach(40, 10)).isCloseTo(Math.hypot(40, 10) + 10, org.assertj.core.data.Offset.offset(1e-9));
        assertThat(DIAGONAL.reach(30, 30)).isCloseTo(Math.hypot(30, 30), org.assertj.core.data.Offset.offset(1e-9));
        assertThat(Avenues.at(CENTER, 0, 90).reach(0, 40)).as("the nearest avenue counts")
                .isCloseTo(40.0, org.assertj.core.data.Offset.offset(1e-9));
        assertThat(Avenues.NONE.reach(30, 40)).as("with no avenue, the distance alone").isEqualTo(50.0);
    }

    private static final Terrain FLAT = (x, z) -> new Column(63, Surface.BUILDABLE);

    @Test
    void the_avenue_is_laid_three_wide_from_the_heart_out_to_the_end_of_the_lot_that_fronts_it() {
        // Its north side four columns south of the line's, its east side at x = 135.
        var house = lot(130, -36, 6, 6);

        var laid = EAST.towards(house, List.of(house), FLAT);

        assertThat(laid).extracting(Position::z).containsOnly(-41, -40, -39);
        assertThat(laid).extracting(Position::y).containsOnly(63);
        assertThat(laid).extracting(Position::x).contains(100 + Avenues.HEART, 136).allMatch(x -> x >= 100 + Avenues.HEART && x <= 136);
        assertThat(laid).hasSize(3 * (136 - 100 - Avenues.HEART + 1)).doesNotHaveDuplicates();
    }

    @Test
    void a_lot_that_fronts_no_avenue_has_none_laid_for_it() {
        assertThat(EAST.towards(lot(130, -20, 6, 6), List.of(), FLAT)).as("a lot well off the avenue").isEmpty();
        assertThat(EAST.towards(lot(60, -43, 6, 6), List.of(), FLAT)).as("a lot behind the square").isEmpty();
        assertThat(EAST.towards(lot(103, -36, 6, 6), List.of(), FLAT)).as("a lot within the heart").isEmpty();
        assertThat(Avenues.NONE.towards(lot(130, -36, 6, 6), List.of(), FLAT)).isEmpty();
    }

    @Test
    void an_avenue_across_the_grid_is_walked_side_to_side_all_its_way() {
        var house = lot(128, -24, 5, 5);

        var laid = DIAGONAL.towards(house, List.of(house), FLAT);

        var line = laid.stream().filter(at -> at.x() - 100 == at.z() + 40 || at.x() - 100 == at.z() + 40 + 1 || at.x() - 100 + 1 == at.z() + 40)
                .toList();
        assertThat(laid).isNotEmpty().allMatch(at -> laid.stream().anyMatch(other -> Math.abs(other.x() - at.x()) + Math.abs(other.z() - at.z()) == 1));
        assertThat(line).as("columns on the diagonal and beside it").hasSizeGreaterThan(40);
        assertThat(laid).allMatch(at -> Math.abs((at.x() - 100) - (at.z() + 40)) <= 2, "within two columns of the diagonal");
    }

    @Test
    void the_avenue_goes_round_a_lot_in_its_line_and_stops_at_water_and_at_a_step_too_high() {
        var house = lot(150, -36, 6, 6);
        var hall = lot(110, -46, 13, 11);
        Terrain pond = (x, z) -> x >= 130 && x <= 133 ? new Column(62, Surface.WATER) : FLAT.column(x, z);
        Terrain cliff = (x, z) -> new Column(x >= 130 ? 66 : 63, Surface.BUILDABLE);
        Terrain walked = (x, z) -> x <= 125 && z == -40 ? new Column(63, Surface.WAY) : FLAT.column(x, z);

        // As the game reads it: what is built is no ground to walk, and the ground under it is not looked at.
        Terrain withTheHall = (x, z) -> x >= 110 && x <= 122 && z >= -46 && z <= -36 ? new Column(70, Surface.BLOCKED) : FLAT.column(x, z);

        var past = EAST.towards(house, List.of(house, hall), withTheHall);
        assertThat(past).as("no column of the hall is laid").noneMatch(at -> at.x() >= 110 && at.x() <= 122 && at.z() >= -46 && at.z() <= -36);
        assertThat(past).extracting(Position::x).as("and the avenue goes on past it").contains(123, 156);

        assertThat(EAST.towards(house, List.of(house), pond)).extracting(Position::x).contains(129).allMatch(x -> x < 130);
        assertThat(EAST.towards(house, List.of(house), cliff)).extracting(Position::x).contains(129).allMatch(x -> x < 130);
        assertThat(EAST.towards(house, List.of(house), walked)).as("what is a way already is left as it is")
                .noneMatch(at -> at.x() <= 125 && at.z() == -40).anyMatch(at -> at.x() == 120 && at.z() == -41)
                .anyMatch(at -> at.x() == 140 && at.z() == -40);
    }
}
