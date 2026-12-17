package com.devscafe.citymustgrow.core.planning;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

class CrossingsTest {

    private static final Position CENTER = new Position(0, 64, 0);

    /** Flat ground at y 64; a river along x from {@code riverFrom} to {@code riverTo} (z), as wide as {@code riverZs}; paths where told. */
    private static final class River implements Footpaths.Ground {
        final Set<Long> paths = new TreeSet<>();
        int riverFromZ = 5;
        int riverToZ = 9;
        int riverMinX = -100;
        int riverMaxX = 100;

        boolean wet(int x, int z) {
            return z >= riverFromZ && z <= riverToZ && x >= riverMinX && x <= riverMaxX;
        }

        @Override
        public OptionalInt height(int x, int z) {
            return wet(x, z) ? OptionalInt.empty() : OptionalInt.of(64);
        }

        @Override
        public OptionalInt water(int x, int z) {
            return wet(x, z) ? OptionalInt.of(63) : OptionalInt.empty();
        }

        @Override
        public boolean isPath(int x, int z) {
            return paths.contains(Crossings.key(x, z));
        }

        /** A path along z, at {@code x}, from {@code fromZ} to {@code toZ}. */
        River path(int x, int fromZ, int toZ) {
            for (int z = Math.min(fromZ, toZ); z <= Math.max(fromZ, toZ); z++) {
                paths.add(Crossings.key(x, z));
            }
            return this;
        }
    }

    @Test
    void paths_stopping_at_a_river_on_both_banks_are_joined_by_a_bridge() {
        // The playtest: the village's path comes down to the river on one bank, another goes on from the other.
        var ground = new River().path(0, -10, 3).path(2, 11, 24);

        var crossings = Crossings.plan(CENTER, 40, List.of(), ground);

        assertThat(crossings).hasSize(1);
        var bridge = Footpaths.bridges(crossings.getFirst(), ground);
        assertThat(bridge).hasSize(5).allMatch(at -> at.z() >= 5 && at.z() <= 9 && at.y() == 63);
    }

    @Test
    void paths_joined_round_the_water_over_land_ask_for_no_bridge() {
        var ground = new River().path(0, -10, 3).path(2, 11, 24);
        ground.riverMinX = -3;
        ground.riverMaxX = 3;

        assertThat(Crossings.plan(CENTER, 40, List.of(), ground)).isEmpty();
    }

    @Test
    void a_patch_of_way_on_the_shore_is_no_way_to_bridge_to() {
        var ground = new River().path(0, -10, 3).path(2, 11, 13);

        assertThat(Crossings.plan(CENTER, 40, List.of(), ground)).isEmpty();
    }

    @Test
    void a_river_wider_than_a_footpath_bridge_is_left_as_it_is() {
        var ground = new River().path(0, -10, 3).path(2, 18, 30);
        ground.riverToZ = 17;

        assertThat(Crossings.plan(CENTER, 40, List.of(), ground)).isEmpty();
    }

    @Test
    void a_larger_way_too_far_off_does_not_hide_the_crossing() {
        // A long way far to the east, out of a walk's reach, is the largest piece.
        var ground = new River().path(0, -10, 3).path(2, 11, 24);
        for (int z = -30; z <= 30; z++) {
            ground.path(150, z, z);
        }

        var crossings = Crossings.plan(CENTER, 200, List.of(), ground);

        assertThat(crossings).hasSize(1);
        assertThat(Footpaths.bridges(crossings.getFirst(), ground)).hasSize(5);
    }

    @Test
    void one_village_of_one_way_needs_no_crossing() {
        assertThat(Crossings.plan(CENTER, 40, List.of(), new River().path(0, -10, 3))).isEmpty();
    }
}
