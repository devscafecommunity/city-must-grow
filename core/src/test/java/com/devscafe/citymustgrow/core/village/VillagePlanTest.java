package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.api.ResourceId;
import org.junit.jupiter.api.Test;

class VillagePlanTest {

    private static final ResourceId HOUSE = ResourceId.parse("citymustgrow:house");

    @Test
    void keeps_lots_in_order_and_refuses_overlapping_ones() {
        var plan = new VillagePlan();
        var first = new Lot(HOUSE, new Position(0, 64, 0), 5, 5);
        plan.add(first);

        assertThatThrownBy(() -> plan.add(new Lot(HOUSE, new Position(4, 64, 4), 5, 5)))
                .isInstanceOf(IllegalArgumentException.class);
        plan.add(new Lot(HOUSE, new Position(10, 64, 0), 5, 5));

        assertThat(plan.lots()).hasSize(2).first().isEqualTo(first);
    }

    @Test
    void a_lot_replaced_keeps_its_turn_among_the_lots() {
        var plan = new VillagePlan();
        var house = new Lot(ResourceId.parse("house"), new Position(0, 64, 0), 5, 5);
        var farm = new Lot(ResourceId.parse("farm"), new Position(20, 64, 0), 9, 9);
        plan.add(house);
        plan.add(farm);
        var better = new Lot(ResourceId.parse("improved_house"), new Position(-2, 64, 0), 7, 9);

        plan.replace(house, better);

        assertThat(plan.lots()).containsExactly(better, farm);
        assertThatThrownBy(() -> plan.replace(house, better)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> plan.replace(better, new Lot(ResourceId.parse("improved_house"), new Position(15, 64, 0), 7, 9)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(plan.lots()).containsExactly(better, farm);
    }
}
