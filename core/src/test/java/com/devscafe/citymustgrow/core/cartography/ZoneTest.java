package com.devscafe.citymustgrow.core.cartography;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class ZoneTest {

    @Test
    void land_of_a_kind_admits_buildings_of_its_kind_and_those_for_the_whole_village_and_land_kept_clear_none() {
        assertThat(ZoneKind.RESIDENTIAL.admits(Use.RESIDENTIAL)).isTrue();
        assertThat(ZoneKind.RESIDENTIAL.admits(Use.WORKSHOP)).isFalse();
        assertThat(ZoneKind.FARMLAND.admits(Use.FARMLAND)).isTrue();
        assertThat(ZoneKind.FARMLAND.admits(Use.RESIDENTIAL)).isFalse();
        assertThat(ZoneKind.WORKSHOP.admits(Use.WORKSHOP)).isTrue();
        assertThat(ZoneKind.WORKSHOP.admits(Use.CIVIC)).isTrue();
        for (var use : Use.values()) {
            assertThat(ZoneKind.KEEP_CLEAR.admits(use)).as(use.name()).isFalse();
        }
    }

    @Test
    void a_zone_is_a_box_of_columns_both_corners_inside() {
        var zone = Zone.between(ZoneKind.WORKSHOP, 4, 9, 0, 5);

        assertThat(zone.width()).isEqualTo(5);
        assertThat(zone.depth()).isEqualTo(5);
        assertThat(zone.contains(0, 5)).isTrue();
        assertThat(zone.contains(4, 9)).isTrue();
        assertThat(zone.contains(5, 9)).isFalse();
        assertThat(zone.overlaps(4, 9, 10, 10)).isTrue();
        assertThat(zone.overlaps(5, 0, 10, 10)).isFalse();
        assertThat(zone.overlaps(-3, 10, -1, 12)).isFalse();
        assertThatThrownBy(() -> new Zone(ZoneKind.WORKSHOP, 5, 0, 4, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Zone(null, 0, 0, 4, 4)).isInstanceOf(IllegalArgumentException.class);
    }
}
