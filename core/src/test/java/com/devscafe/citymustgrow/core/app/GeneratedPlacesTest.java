package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.Look;
import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.structure.Anchor;
import com.devscafe.citymustgrow.core.structure.GarrisonGenerator;
import com.devscafe.citymustgrow.core.structure.Palettes;
import com.devscafe.citymustgrow.core.structure.StorehouseGenerator;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.structure.WatchtowerGenerator;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import org.junit.jupiter.api.Test;

class GeneratedPlacesTest {

    private static final ResourceId STOREHOUSE = ResourceId.parse("citymustgrow:storehouse");
    private static final StructureRecipe STORE = new StructureRecipe(StorehouseGenerator.TYPE, StorehouseGenerator.VERSION,
            9, 13, 1, 0, Palettes.DEFAULT, 7L);

    @Test
    void a_generated_storehouse_marks_its_stores_and_its_door_where_they_are_built() {
        var shape = Structures.emit(STORE).orElseThrow().blueprint();
        var lot = new Lot(STOREHOUSE, new Position(100, 64, -40), shape.width(), shape.depth());

        var places = GeneratedPlaces.of(lot, STORE.id(), 0);
        var stores = GeneratedPlaces.of(lot, STORE.id(), 0, Anchor.Kind.STORAGE);

        assertThat(stores).isNotEmpty();
        assertThat(places).extracting(GeneratedPlaces.Place::kind).contains(Anchor.Kind.ENTRANCE, Anchor.Kind.STORAGE);
        // Unturned, a place is its cell moved to the lot: the very cell the builder puts its barrel in.
        for (var store : stores) {
            var cell = shape.placements().stream()
                    .filter(placement -> lot.origin().x() + placement.x() == store.at().x()
                            && lot.origin().y() + placement.y() == store.at().y()
                            && lot.origin().z() + placement.z() == store.at().z())
                    .findFirst().orElseThrow();
            assertThat(shape.items().get(cell.state())).isEqualTo(ResourceId.parse("note_block"));
        }
    }

    @Test
    void a_turned_building_turns_its_places_with_it() {
        var shape = Structures.emit(STORE).orElseThrow().blueprint();
        // A long building only turns by halves on a lot as long as it is.
        var lot = new Lot(STOREHOUSE, new Position(0, 70, 0), shape.width(), shape.depth());
        var anchors = Structures.anchors(STORE);

        var turned = GeneratedPlaces.of(lot, STORE.id(), 2);

        assertThat(turned).hasSameSizeAs(anchors);
        for (int i = 0; i < anchors.size(); i++) {
            var anchor = anchors.get(i);
            var expected = Orientation.place(lot, shape, 2,
                    new Placement(anchor.x(), anchor.y(), anchor.z(), Placement.NO_STATE, Placement.Kind.AIR));
            assertThat(turned.get(i).at()).isEqualTo(expected);
            assertThat(turned.get(i).facing()).isEqualTo(anchor.facing().rotated(2));
        }
    }

    @Test
    void a_building_dressed_in_the_villages_look_marks_the_same_places() {
        var tower = new StructureRecipe(WatchtowerGenerator.TYPE, WatchtowerGenerator.VERSION, 7, 7, 1, 0, Palettes.DEFAULT, 3L);
        var lot = new Lot(ResourceId.parse("citymustgrow:watchtower"), Position.ORIGIN, 7, 7);
        var dressed = new Look(Look.NO_STYLE, "red").on(tower.id());

        assertThat(GeneratedPlaces.of(lot, dressed, 1)).isEqualTo(GeneratedPlaces.of(lot, tower.id(), 1));
        assertThat(GeneratedPlaces.of(lot, dressed, 1, Anchor.Kind.LOOKOUT)).singleElement()
                .satisfies(lookout -> assertThat(lookout.at().y()).isGreaterThan(lot.origin().y() + 6));
    }

    @Test
    void a_building_from_a_template_marks_nothing() {
        var lot = new Lot(STOREHOUSE, Position.ORIGIN, 9, 9);

        assertThat(GeneratedPlaces.of(lot, ResourceId.parse("minecraft:village/plains/houses/plains_masons_house_1"), 0))
                .isEmpty();
    }

    @Test
    void the_inside_of_a_generated_building_is_where_it_is_built_and_a_template_has_none() {
        var shape = Structures.emit(STORE).orElseThrow().blueprint();
        var lot = new Lot(STOREHOUSE, new Position(100, 64, -40), shape.width(), shape.depth());
        var door = GeneratedPlaces.of(lot, STORE.id(), 2, Anchor.Kind.ENTRANCE).getFirst();

        var inside = GeneratedPlaces.indoors(lot, STORE.id(), 2);

        assertThat(inside).hasSameSizeAs(Structures.indoors(STORE));
        assertThat(inside).allMatch(cell -> cell.x() > lot.origin().x() && cell.x() < lot.maxX()
                && cell.z() > lot.origin().z() && cell.z() < lot.maxZ());
        // Turned with the building: the step in from its door is inside, the door and the step out are not.
        var in = new Position(door.at().x() - door.facing().dx(), door.at().y(), door.at().z() - door.facing().dz());
        var out = new Position(door.at().x() + door.facing().dx(), door.at().y(), door.at().z() + door.facing().dz());
        assertThat(inside).contains(in).doesNotContain(door.at(), out);
        assertThat(GeneratedPlaces.indoors(lot, ResourceId.parse("minecraft:village/plains/houses/plains_temple_3"), 0)).isEmpty();
    }

    @Test
    void a_generated_garrison_marks_its_bunks_its_muster_point_and_its_lookout_on_its_lot() {
        var garrison = new StructureRecipe(GarrisonGenerator.TYPE, GarrisonGenerator.VERSION, 13, 13, 1, 4, Palettes.DEFAULT, 5L);
        var shape = Structures.emit(garrison).orElseThrow().blueprint();
        var lot = new Lot(ResourceId.parse("citymustgrow:garrison"), new Position(-30, 64, 50), shape.width(), shape.depth());

        for (int rotation = 0; rotation < 4; rotation += 2) {
            var places = GeneratedPlaces.of(lot, garrison.id(), rotation);

            assertThat(places).filteredOn(place -> place.kind() == Anchor.Kind.BED).hasSize(4);
            assertThat(places).extracting(GeneratedPlaces.Place::kind)
                    .contains(Anchor.Kind.ENTRANCE, Anchor.Kind.MUSTER, Anchor.Kind.LOOKOUT);
            assertThat(places).allSatisfy(place -> {
                assertThat(place.at().x()).as(place.toString()).isBetween(lot.origin().x(), lot.maxX());
                assertThat(place.at().z()).as(place.toString()).isBetween(lot.origin().z(), lot.maxZ());
            });
            assertThat(GeneratedPlaces.of(lot, garrison.id(), rotation, Anchor.Kind.LOOKOUT)).singleElement()
                    .satisfies(lookout -> assertThat(lookout.at().y()).isGreaterThan(lot.origin().y() + 4));
        }
    }
}
