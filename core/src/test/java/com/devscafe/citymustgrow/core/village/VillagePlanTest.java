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
}
