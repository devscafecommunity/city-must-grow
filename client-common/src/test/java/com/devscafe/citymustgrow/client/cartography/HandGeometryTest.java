package com.devscafe.citymustgrow.client.cartography;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.protocol.HandView;
import java.util.List;
import org.junit.jupiter.api.Test;

class HandGeometryTest {

    private static final HandView.LotLine HALL_GROUNDS = new HandView.LotLine("citymustgrow:town_hall", HandView.LotKind.PLOT,
            0, 64, 0, 20, 20, "", false, false);
    private static final HandView.LotLine HOUSE = new HandView.LotLine("citymustgrow:house", HandView.LotKind.BUILT,
            5, 64, 5, 7, 7, "citymustgrow:improved_house", true, false);
    private static final HandView.LotLine PROPOSED = new HandView.LotLine("citymustgrow:forge", HandView.LotKind.PROPOSED,
            4, 64, 4, 3, 3, "", false, false);

    private static HandView plan(List<HandView.Edge> edge, List<HandView.LotLine> lots) {
        return new HandView(false, true, "V", 10, 64, 10, edge, lots,
                List.of(new HandView.ZoneLine(HandView.ZoneKind.FARMLAND, 30, 30, 40, 40)), HandView.PinLine.NONE, List.of(), List.of(),
                List.of(), List.of(), "");
    }

    @Test
    void the_lot_under_a_column_is_the_smallest_there_and_never_the_proposal() {
        var plan = plan(List.of(), List.of(HALL_GROUNDS, HOUSE, PROPOSED));

        assertThat(HandGeometry.lotAt(plan, 6, 6)).contains(HOUSE);
        assertThat(HandGeometry.lotAt(plan, 4, 4)).contains(HALL_GROUNDS);
        assertThat(HandGeometry.lotAt(plan, 25, 25)).isEmpty();
        assertThat(HandGeometry.proposal(plan)).contains(PROPOSED);
        assertThat(HandGeometry.middle(PROPOSED)).containsExactly(5, 5);
        assertThat(HandGeometry.zoneAt(plan, 35, 40)).isPresent();
        assertThat(HandGeometry.zoneAt(plan, 35, 41)).isEmpty();
    }

    @Test
    void the_map_frames_the_land_else_the_lots_else_the_center() {
        var edged = plan(List.of(new HandView.Edge(-40, 0), new HandView.Edge(60, 20)), List.of(HOUSE));
        assertThat(HandGeometry.centre(HandGeometry.framed(edged))).containsExactly(10.0, 10.0);

        var lots = plan(List.of(), List.of(HOUSE));
        assertThat(HandGeometry.centre(HandGeometry.framed(lots))).containsExactly(8.5, 8.5);

        var bare = plan(List.of(), List.of());
        assertThat(HandGeometry.framed(bare)).singleElement().satisfies(point -> assertThat(point).containsExactly(10.0, 10.0));
    }

    @Test
    void the_scale_fits_the_land_in_the_box_within_the_map_s_steps_and_the_wheel_steps_within_them_too() {
        var edged = HandGeometry.framed(plan(List.of(new HandView.Edge(-40, 0), new HandView.Edge(60, 20)), List.of()));
        assertThat(HandGeometry.fit(edged, 216, 300)).isEqualTo(2.0); // 100 + 8 blocks in 216 pixels
        assertThat(HandGeometry.fit(edged, 10, 10)).isEqualTo(HandGeometry.MOST_FAR);
        assertThat(HandGeometry.fit(List.of(new double[] {0, 0}), 2000, 2000)).isEqualTo(HandGeometry.MOST_NEAR);
        assertThat(HandGeometry.zoomed(2, 2)).isEqualTo(4.0, org.assertj.core.data.Offset.offset(1e-9));
        assertThat(HandGeometry.zoomed(HandGeometry.MOST_NEAR, 1)).isEqualTo(HandGeometry.MOST_NEAR);
        assertThat(HandGeometry.zoomed(HandGeometry.MOST_FAR, -1)).isEqualTo(HandGeometry.MOST_FAR);
    }

    @Test
    void every_kind_has_its_own_colour() {
        var zones = java.util.Arrays.stream(HandView.ZoneKind.values()).mapToInt(HandPalette::zone).distinct().count();
        var lots = java.util.Arrays.stream(HandView.LotKind.values()).mapToInt(HandPalette::lot).distinct().count();
        assertThat(zones).isEqualTo(HandView.ZoneKind.values().length);
        assertThat(lots).isEqualTo(HandView.LotKind.values().length);
        assertThat(HandPalette.argb(0x80, 0x123456)).isEqualTo(0x80123456);
    }
}
