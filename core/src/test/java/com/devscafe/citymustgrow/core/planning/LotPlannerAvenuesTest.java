package com.devscafe.citymustgrow.core.planning;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.planning.Terrain.Column;
import com.devscafe.citymustgrow.core.planning.Terrain.Surface;
import com.devscafe.citymustgrow.core.village.Land;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Placement;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.village.VillagePlan;
import java.util.List;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/** A village grows along its avenues: no lot across one, and out in arms rather than round its square. */
class LotPlannerAvenuesTest {

    private static final ResourceId HOUSE = ResourceId.parse("citymustgrow:house");
    private static final ResourceId WATCHTOWER = ResourceId.parse("citymustgrow:watchtower");
    private static final Position CENTER = new Position(0, 64, 0);
    private static final Terrain FLAT = (x, z) -> new Column(63, Surface.BUILDABLE);
    private static final Land LAND = Land.around(CENTER, 96);
    /** One avenue, to the east-south-east; and the three of a village, none along the grid. */
    private static final Avenues ONE = Avenues.at(CENTER, 20);
    private static final Avenues THREE = Avenues.at(CENTER, 20, 140, 260);
    private static final int HOUSES = 40;

    private static LotPlanner along(Avenues avenues) {
        return new LotPlanner(LotPlanner.Settings.defaults(), center -> avenues);
    }

    /** A village of {@link #HOUSES} houses of mixed sizes, planned one after another. */
    private static VillagePlan village(LotPlanner planner) {
        var plan = new VillagePlan();
        for (int house = 0; house < HOUSES; house++) {
            plan.add(planner.plan(HOUSE, 6 + house % 3, 6 + house % 2, LAND, plan, FLAT, Placement.CENTER).orElseThrow());
        }
        return plan;
    }

    /** How far the village reaches from its square in the direction of {@code bearing}: the furthest lot's middle along it. */
    private static double reach(VillagePlan plan, int bearing) {
        double east = Math.cos(Math.toRadians(bearing));
        double south = Math.sin(Math.toRadians(bearing));
        return plan.lots().stream()
                .mapToDouble(lot -> (lot.origin().x() + lot.width() / 2.0) * east + (lot.origin().z() + lot.depth() / 2.0) * south)
                .max().orElseThrow();
    }

    @Test
    void no_lot_is_planned_across_an_avenue_and_without_them_lots_stand_where_they_run() {
        var grown = village(along(THREE));

        assertThat(grown.lots()).hasSize(HOUSES).noneMatch(THREE::crosses);
        assertThat(village(new LotPlanner(LotPlanner.Settings.defaults())).lots()).as("the same village with no avenues")
                .filteredOn(THREE::crosses).hasSizeGreaterThan(5);
    }

    @Test
    void the_village_grows_out_along_its_avenue_further_than_away_from_it() {
        var grown = village(along(ONE));
        var round = village(new LotPlanner(LotPlanner.Settings.defaults()));

        assertThat(reach(grown, 20)).as("along the avenue, against %s behind the square and %s across it",
                        reach(grown, 200), reach(grown, 110))
                .isGreaterThan(1.3 * reach(grown, 200))
                .isGreaterThan(1.3 * reach(grown, 110));
        assertThat(reach(round, 20)).as("with no avenue the village is as deep every way")
                .isLessThan(1.15 * reach(round, 200));
    }

    @Test
    void houses_line_both_sides_of_an_avenue() {
        var grown = village(along(ONE));
        double east = Math.cos(Math.toRadians(20));
        double south = Math.sin(Math.toRadians(20));
        Function<Lot, Double> side = lot -> (lot.origin().x() + lot.width() / 2.0) * south - (lot.origin().z() + lot.depth() / 2.0) * east;
        Function<Lot, Double> out = lot -> (lot.origin().x() + lot.width() / 2.0) * east + (lot.origin().z() + lot.depth() / 2.0) * south;
        var beside = grown.lots().stream().filter(lot -> out.apply(lot) > Avenues.HEART && Math.abs(side.apply(lot)) < 12).toList();

        assertThat(beside).as("houses within twelve blocks of the avenue, past the heart").hasSizeGreaterThanOrEqualTo(6);
        assertThat(beside).filteredOn(lot -> side.apply(lot) > 0).hasSizeGreaterThanOrEqualTo(3);
        assertThat(beside).filteredOn(lot -> side.apply(lot) < 0).hasSizeGreaterThanOrEqualTo(3);
    }

    @Test
    void a_building_for_the_edge_goes_past_the_end_of_an_arm_or_the_side_of_the_village_never_inside_it() {
        var planner = along(THREE);
        var grown = village(planner);
        double furthest = grown.lots().stream()
                .mapToDouble(lot -> THREE.reach(lot.origin().x() + lot.width() / 2, lot.origin().z() + lot.depth() / 2)).max().orElseThrow();

        var tower = planner.plan(WATCHTOWER, 5, 5, LAND, grown, FLAT, Placement.EDGE).orElseThrow();

        assertThat(THREE.crosses(tower)).isFalse();
        assertThat(THREE.reach(tower.origin().x() + 2, tower.origin().z() + 2)).as("how far out the tower counts, the village reaching %s", furthest)
                .isGreaterThan(furthest - 4);
    }

    @Test
    void the_town_halls_plot_stands_at_the_square_whatever_avenue_leaves_it_there() {
        var four = Avenues.at(CENTER, 20, 110, 200, 290);
        var plot = Plots.of(VillageLevel.TOWN_HALL);

        var set = along(four).plan(plot, 19, 19, LAND, new VillagePlan(), FLAT, Placement.CENTER).orElseThrow();

        var plain = new LotPlanner(LotPlanner.Settings.defaults()).plan(plot, 19, 19, LAND, new VillagePlan(), FLAT, Placement.CENTER).orElseThrow();
        assertThat(set.distanceSquaredTo(CENTER)).as("as near the square as a village with no avenues sets it: at the plaza's edge")
                .isEqualTo(plain.distanceSquaredTo(CENTER)).isEqualTo(25L);
        assertThat(four.crosses(set)).as("an avenue leaves the square where the hall will stand").isTrue();
        assertThat(along(four).plan(HOUSE, 19, 19, LAND, new VillagePlan(), FLAT, Placement.CENTER).orElseThrow())
                .as("a house as large keeps off them").isNotEqualTo(new Lot(HOUSE, set.origin(), 19, 19)).matches(lot -> !four.crosses(lot));
    }

    @Test
    void a_village_told_it_has_no_room_is_told_of_the_avenues() {
        var planner = along(THREE);

        assertThat(planner.whyNoRoom(HOUSE, 6, 6, LAND, new VillagePlan(), FLAT)).containsKey("avenue").containsKey("fits");
        assertThat(new LotPlanner(LotPlanner.Settings.defaults()).whyNoRoom(HOUSE, 6, 6, LAND, new VillagePlan(), FLAT))
                .doesNotContainKey("avenue");
    }

    @Test
    void a_house_beside_an_avenue_does_not_grow_into_it() {
        var east = Avenues.at(CENTER, 0);
        // Its north side four columns south of the line's, as near as a lot may stand; a neighbour a path's width to its south.
        var house = new Lot(HOUSE, new Position(30, 63, 4), 6, 6);
        var neighbour = new Lot(HOUSE, new Position(30, 63, 12), 6, 6);
        var plan = new VillagePlan();
        plan.add(house);
        plan.add(neighbour);
        assertThat(east.crosses(house)).isFalse();

        assertThat(new LotPlanner(LotPlanner.Settings.defaults()).enlarge(house, HOUSE, 8, 8, CENTER, plan, FLAT)).as("with no avenue")
                .hasValueSatisfying(grown -> assertThat(grown.origin().z()).as("it grows north, away from its neighbour").isEqualTo(2));
        assertThat(along(east).enlarge(house, HOUSE, 8, 8, CENTER, plan, FLAT)).as("beside the avenue, where north is the avenue's").isEmpty();
        assertThat(along(east).enlarge(house, HOUSE, 8, 6, CENTER, plan, FLAT)).as("it still grows along the avenue")
                .hasValueSatisfying(grown -> assertThat(east.crosses(grown)).isFalse());
    }
}
