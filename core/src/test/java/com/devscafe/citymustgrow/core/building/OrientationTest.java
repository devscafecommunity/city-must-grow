package com.devscafe.citymustgrow.core.building;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.HashSet;
import org.junit.jupiter.api.Test;

class OrientationTest {

    private static final Position CENTER = new Position(0, 64, 0);

    private static Lot lotAt(int x, int z, Blueprint blueprint) {
        return new Lot(blueprint.id(), new Position(x, 63, z), blueprint.width(), blueprint.depth());
    }

    @Test
    void the_front_turns_towards_the_village_center() {
        var square = Blueprints.hut(7, 4, 7, Facing.WEST);

        assertThat(Orientation.facingCenter(square, lotAt(10, -3, square), CENTER)).isZero();   // east of center
        assertThat(Orientation.facingCenter(square, lotAt(-17, -3, square), CENTER)).isEqualTo(2); // west
        assertThat(Orientation.facingCenter(square, lotAt(-3, 10, square), CENTER)).isEqualTo(1);  // south: face north
        assertThat(Orientation.facingCenter(square, lotAt(-3, -17, square), CENTER)).isEqualTo(3); // north: face south
    }

    @Test
    void oblong_blueprints_only_turn_half_way_so_they_keep_fitting_their_lot() {
        var oblong = Blueprints.hut(9, 4, 5, Facing.WEST);

        assertThat(Orientation.facingCenter(oblong, lotAt(-4, 10, oblong), CENTER)).isIn(0, 2);
        assertThat(Orientation.facingCenter(oblong, lotAt(-20, -2, oblong), CENTER)).isEqualTo(2);
    }

    @Test
    void every_rotation_maps_the_blueprint_onto_its_lot_one_to_one() {
        var square = Blueprints.hut(5, 1, 5, Facing.WEST);
        var oblong = Blueprints.hut(6, 1, 3, Facing.WEST);
        for (var blueprint : new Blueprint[] {square, oblong}) {
            var lot = lotAt(100, 200, blueprint);
            for (int rotation : blueprint.width() == blueprint.depth() ? new int[] {0, 1, 2, 3} : new int[] {0, 2}) {
                var seen = new HashSet<Position>();
                for (var placement : blueprint.placements()) {
                    var at = Orientation.place(lot, blueprint, rotation, placement);
                    assertThat(at.x()).isBetween(lot.origin().x(), lot.maxX());
                    assertThat(at.z()).isBetween(lot.origin().z(), lot.maxZ());
                    assertThat(at.y()).isEqualTo(lot.origin().y() + placement.y());
                    assertThat(seen.add(at)).isTrue();
                }
            }
        }
    }

    @Test
    void a_quarter_turn_is_clockwise_seen_from_above() {
        var square = Blueprints.hut(3, 1, 3, Facing.WEST);
        var lot = lotAt(0, 0, square);
        var northWestCorner = new Placement(0, 0, 0, 1, Placement.Kind.SOLID);

        assertThat(Orientation.place(lot, square, 1, northWestCorner)).isEqualTo(new Position(2, 63, 0)); // to north-east
        assertThat(Facing.WEST.rotated(1)).isEqualTo(Facing.NORTH);
    }

    @Test
    void local_is_place_backwards() {
        var square = Blueprints.hut(5, 2, 5, Facing.WEST);
        var oblong = Blueprints.hut(6, 2, 3, Facing.WEST);
        var sideways = new Lot(oblong.id(), new Position(100, 63, 200), 3, 6);
        for (int rotation = 0; rotation < 4; rotation++) {
            for (var placement : square.placements()) {
                var at = Orientation.place(lotAt(100, 200, square), square, rotation, placement);
                assertThat(Orientation.local(lotAt(100, 200, square), square, rotation, at))
                        .isEqualTo(new Position(placement.x(), placement.y(), placement.z()));
            }
            var lot = rotation % 2 == 0 ? lotAt(100, 200, oblong) : sideways;
            for (var placement : oblong.placements()) {
                var at = Orientation.place(lot, oblong, rotation, placement);
                assertThat(at.x()).isBetween(lot.origin().x(), lot.maxX());
                assertThat(at.z()).isBetween(lot.origin().z(), lot.maxZ());
                assertThat(Orientation.local(lot, oblong, rotation, at))
                        .isEqualTo(new Position(placement.x(), placement.y(), placement.z()));
            }
        }
    }

    @Test
    void an_oblong_blueprint_lies_along_a_lot_the_other_way_round() {
        var oblong = Blueprints.hut(9, 4, 5, Facing.WEST);
        var sideways = new Lot(oblong.id(), new Position(-3, 63, 10), 5, 9);

        // South of the center, lying north to south: a quarter turn, its front to the north.
        assertThat(Orientation.facingCenter(oblong, sideways, CENTER)).isEqualTo(1);
        assertThat(Orientation.facingCenter(oblong, new Lot(oblong.id(), new Position(-3, 63, -30), 5, 9), CENTER)).isEqualTo(3);
    }
}
