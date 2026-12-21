package com.devscafe.citymustgrow.client.map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.devscafe.citymustgrow.protocol.KingdomMap;
import com.devscafe.citymustgrow.protocol.Spoken;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class MapPiecesTest {

    @Test
    void every_icon_is_square_and_drawn_of_known_strokes() {
        for (var icon : MarkerIcon.values()) {
            int side = icon.rows().size();
            assertThat(icon.rows()).as(icon.name()).allMatch(row -> row.length() == side && row.matches("[#owk.]+"));
            assertThat(side).as(icon.name()).isEqualTo(icon.token() ? 5 : 7);
        }
    }

    @Test
    void an_icon_is_drawn_centred_and_a_token_on_its_seal() {
        var pixels = new ArrayList<int[]>();
        MarkerIcon.QUEST.draw((x, y, width, height, argb) -> pixels.add(new int[] {x, y, argb}), 50, 60, 0xFFAA0000);

        assertThat(pixels).allMatch(p -> Math.abs(p[0] - 50) <= 4 && Math.abs(p[1] - 60) <= 4);
        assertThat(pixels).anyMatch(p -> p[2] == 0xFFAA0000).anyMatch(p -> p[2] == 0xFFFFFFFF).anyMatch(p -> p[2] == 0xFF000000);
        assertThat(pixels).as("the glyph is white in the seal's middle").anyMatch(p -> p[0] == 50 && p[1] == 60 - 2 && p[2] == 0xFFFFFFFF);

        pixels.clear();
        MarkerIcon.VILLAGE.draw((x, y, width, height, argb) -> pixels.add(new int[] {x, y, argb}), 10, 10, 0xFF00FF00);
        assertThat(pixels).allMatch(p -> p[0] >= 7 && p[0] <= 13 && p[1] >= 7 && p[1] <= 13);
        assertThat(pixels).as("the roof in the marker's colour").anyMatch(p -> p[0] == 10 && p[1] == 8 && p[2] == 0xFF00FF00);
        assertThat(MarkerIcon.VILLAGE.side()).isEqualTo(7);
        assertThat(MarkerIcon.QUEST.side()).isEqualTo(MarkerIcon.TOKEN);
    }

    @Test
    void the_zoom_goes_by_steps_within_bounds_and_says_its_level() {
        assertThat(MapZoom.by(1, 1)).isEqualTo(2);
        assertThat(MapZoom.by(1.1, -1)).as("snapped to the nearest step first").isEqualTo(0.5);
        assertThat(MapZoom.by(8, 3)).isEqualTo(8);
        assertThat(MapZoom.by(1.0 / 16, -2)).isEqualTo(1.0 / 16);
        assertThat(MapZoom.label(1)).isEqualTo("100%");
        assertThat(MapZoom.label(0.25)).isEqualTo("25%");
        assertThat(MapZoom.label(1.0 / 16)).isEqualTo("6.3%");
        assertThat(MapZoom.closest(8)).isTrue();
        assertThat(MapZoom.farthest(1.0 / 16)).isTrue();
        assertThat(MapZoom.closest(4)).isFalse();
        assertThat(MapZoom.fitting(100, 200, 8)).isEqualTo(2);
        assertThat(MapZoom.fitting(0, 200, 2)).as("never closer than asked").isEqualTo(2);
        assertThat(MapZoom.fitting(1_000_000, 200, 8)).isEqualTo(1.0 / 16);
    }

    @Test
    void framing_shows_every_point_with_a_margin() {
        var frame = MapFraming.fit(List.of(new double[] {0, 0}, new double[] {400, 100}), 300, 200);

        assertThat(frame.centerX()).isEqualTo(200);
        assertThat(frame.centerZ()).isEqualTo(50);
        assertThat(frame.scale()).isEqualTo(0.5);
        assertThat(400 * frame.scale()).isLessThanOrEqualTo(300 - MapFraming.MARGIN * 2);
        assertThat(MapFraming.fit(List.of(new double[] {0, 0}, new double[] {140, 0}), 300, 200).scale())
                .as("140 blocks at 2 pixels a block would leave no margin in 300").isEqualTo(1);
        assertThat(MapFraming.fit(List.of(new double[] {7, 9}), 300, 200)).isEqualTo(new MapFraming.Frame(7, 9, MapFraming.CLOSEST));
        assertThat(MapFraming.fit(List.of(), 300, 200)).isEqualTo(new MapFraming.Frame(0, 0, 1));
    }

    @Test
    void name_plates_never_pile_up_and_the_weightier_win() {
        var village = new PlateLayout.Plate(0, 0, 40, 10, 40, 0);
        var capital = new PlateLayout.Plate(20, 5, 40, 10, 42, 1);
        var apart = new PlateLayout.Plate(100, 0, 40, 10, 10, 2);
        var touching = new PlateLayout.Plate(60, 5, 40, 10, 40, 3);

        var placed = PlateLayout.place(List.of(village, capital, apart, touching));

        assertThat(placed).containsExactly(capital, touching, apart);
    }

    @Test
    void an_arrow_on_the_rim_points_at_what_lies_beyond() {
        assertThat(EdgeArrow.towards(50, 50, 0, 0, 100, 100, 5)).isEmpty();
        var right = EdgeArrow.towards(300, 50, 0, 0, 100, 100, 5).orElseThrow();
        assertThat(right.x()).isEqualTo(95);
        assertThat(right.y()).isEqualTo(50);
        assertThat(right.angle()).isEqualTo(0);
        var corner = EdgeArrow.towards(-100, -100, 0, 0, 100, 100, 5).orElseThrow();
        assertThat(corner.x()).isCloseTo(5, within(1e-9));
        assertThat(corner.y()).isCloseTo(5, within(1e-9));
        var below = EdgeArrow.towards(60, 400, 0, 0, 100, 100, 5).orElseThrow();
        assertThat(below.y()).isEqualTo(95);
        assertThat(below.angle()).isCloseTo(Math.atan2(350, 10), within(1e-9));
    }

    @Test
    void a_march_to_a_mission_follows_it_and_ends_with_it() {
        var state = new KingdomMapState();
        var pin = new KingdomMap.QuestPin(7, "rivals", "rivals:x", new Spoken("t", "", List.of()), "V", "Ana", new KingdomMap.Point(0, 0),
                List.of(new KingdomMap.Target(false, "Rui", new KingdomMap.Point(30, 40), true)), 3);
        state.received(KingdomMap.EMPTY.with(List.of(pin), List.of()));
        state.marchTo(new KingdomMapState.Destination(30, 40, "t", "quest:7"));
        state.track(Optional.of("quest:7"));
        assertThat(state.tracked()).contains(pin);

        var moved = new KingdomMap.QuestPin(7, "rivals", "rivals:x", pin.title(), "V", "Ana", pin.giverAt(),
                List.of(new KingdomMap.Target(false, "Rui", new KingdomMap.Point(35, 41), true)), 3);
        state.received(KingdomMap.EMPTY.with(List.of(moved), List.of()));
        assertThat(state.destination()).contains(new KingdomMapState.Destination(35, 41, "t", "quest:7"));

        state.received(KingdomMap.EMPTY);
        assertThat(state.destination()).as("the mission is over: so is the march").isEmpty();
        assertThat(state.tracked()).isEmpty();
    }

    @Test
    void a_march_to_a_place_is_not_moved_by_the_map() {
        var state = new KingdomMapState();
        state.marchTo(new KingdomMapState.Destination(3, 4, "Pedra Alta"));
        state.received(KingdomMap.EMPTY);
        assertThat(state.destination()).contains(new KingdomMapState.Destination(3, 4, "Pedra Alta", ""));
    }

    @Test
    void the_layers_shown_are_kept_by_their_names() throws IOException {
        var file = Files.createTempDirectory("cmg-map").resolve("map.json");
        var settings = new MapSettings();
        settings.show(MapLayer.QUESTS, false);
        settings.show(MapLayer.BED_AND_DEATH, false);
        settings.save(file);

        var read = new MapSettings().read(file);

        assertThat(read.shows(MapLayer.QUESTS)).isFalse();
        assertThat(read.shows(MapLayer.BED_AND_DEATH)).isFalse();
        assertThat(read.shows(MapLayer.ROADS)).isTrue();
        Files.writeString(file, "{\"roads\": false, \"size\": 9}");
        var old = new MapSettings().read(file);
        assertThat(old.shows(MapLayer.ROADS)).as("a file of before reads").isFalse();
        assertThat(old.shows(MapLayer.QUESTS)).as("a layer it never heard of shows").isTrue();
        assertThat(old.size).isEqualTo(MapSettings.SIZES.length - 1);
        Files.writeString(file, "not json");
        assertThat(new MapSettings().read(file).shows(MapLayer.ROADS)).isTrue();
    }

    @Test
    void every_layer_sits_in_a_group_with_an_icon() {
        assertThat(List.of(MapLayer.Group.values()).stream().flatMap(group -> MapLayer.of(group).stream()).toList())
                .containsExactlyInAnyOrder(MapLayer.values());
        assertThat(MapLayer.BED_AND_DEATH.key()).isEqualTo("bed_and_death");
    }
}
