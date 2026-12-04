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
}
