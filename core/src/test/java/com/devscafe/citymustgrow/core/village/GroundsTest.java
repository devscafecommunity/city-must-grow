package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import org.junit.jupiter.api.Test;

class GroundsTest {

    private static final ResourceId HALL = VillageLevel.TOWN_HALL;

    @Test
    void the_grounds_go_round_the_lot_in_strips_that_overlap_nothing() {
        var plan = new VillagePlan();
        var area = new Lot(HALL, new Position(0, 64, 0), 27, 27);
        var hall = new Lot(HALL, new Position(6, 64, 7), 15, 13);
        plan.add(hall);

        Grounds.setAside(plan, hall, area);

        var strips = plan.lots().stream().filter(Grounds::isGrounds).toList();
        assertThat(strips).hasSize(4).allSatisfy(strip -> {
            assertThat(Plots.isPlot(strip)).isTrue();
            assertThat(strip.building()).isEqualTo(Grounds.of(HALL));
            assertThat(Grounds.holds(area, strip)).isTrue();
        });
        // Every column of the area is the hall's or one strip's, and only one.
        int covered = strips.stream().mapToInt(strip -> strip.width() * strip.depth()).sum() + hall.width() * hall.depth();
        assertThat(covered).isEqualTo(27 * 27);
        assertThat(Grounds.area(plan, hall)).contains(area);
        assertThat(Plots.plotFor(plan, HALL)).isEmpty();
    }

    @Test
    void a_lot_on_the_edge_of_its_grounds_has_fewer_strips() {
        var plan = new VillagePlan();
        var hall = new Lot(HALL, new Position(0, 64, 0), 15, 13);
        plan.add(hall);

        Grounds.setAside(plan, hall, new Lot(HALL, new Position(0, 64, 0), 21, 13));

        assertThat(plan.lots()).filteredOn(Grounds::isGrounds).singleElement()
                .satisfies(strip -> assertThat(strip.origin()).isEqualTo(new Position(15, 64, 0)));
    }

    @Test
    void grounds_that_do_not_hold_the_lot_are_not_set_aside() {
        var plan = new VillagePlan();
        var hall = new Lot(HALL, new Position(0, 64, 0), 15, 13);
        plan.add(hall);

        Grounds.setAside(plan, hall, new Lot(HALL, new Position(2, 64, 0), 21, 21));

        assertThat(plan.lots()).containsExactly(hall);
        assertThat(Grounds.area(plan, hall)).isEmpty();
    }

    @Test
    void released_grounds_free_their_land_and_say_what_they_covered() {
        var plan = new VillagePlan();
        var area = new Lot(HALL, new Position(-5, 64, -5), 25, 25);
        var hall = new Lot(HALL, new Position(0, 64, 0), 15, 13);
        plan.add(hall);
        Grounds.setAside(plan, hall, area);

        assertThat(Grounds.release(plan, hall)).contains(area);

        assertThat(plan.lots()).containsExactly(hall);
        assertThat(Grounds.release(plan, hall)).isEmpty();
    }

    @Test
    void the_grounds_are_of_the_building_on_the_lot_and_follow_it_when_it_grows() {
        var plan = new VillagePlan();
        var area = new Lot(HALL, new Position(0, 64, 0), 27, 27);
        var hall = new Lot(HALL, new Position(6, 64, 7), 15, 13);
        plan.add(hall);
        Grounds.setAside(plan, hall, area);
        var manor = new Lot(VillageLevel.MANOR, new Position(4, 64, 6), 19, 15);

        Grounds.release(plan, hall);
        plan.replace(hall, manor);
        Grounds.setAside(plan, manor, area);

        assertThat(Grounds.area(plan, manor)).contains(new Lot(VillageLevel.MANOR, area.origin(), 27, 27));
        assertThat(plan.lots()).filteredOn(Grounds::isGrounds)
                .allSatisfy(strip -> assertThat(strip.building()).isEqualTo(Grounds.of(VillageLevel.MANOR)));
        assertThat(Grounds.isGrounds(new Lot(Plots.of(HALL), Position.ORIGIN, 3, 3))).isFalse();
    }
}
