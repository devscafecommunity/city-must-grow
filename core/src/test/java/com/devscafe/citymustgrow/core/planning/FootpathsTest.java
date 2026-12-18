package com.devscafe.citymustgrow.core.planning;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import org.junit.jupiter.api.Test;

class FootpathsTest {

    private static final ResourceId HOUSE = ResourceId.parse("house");

    /** Flat ground at y 64, with water and paths where told. */
    private static class Flat implements Footpaths.Ground {
        final Set<Long> water = new HashSet<>();
        final Set<Long> paths = new HashSet<>();
        final Set<Long> bridgeable = new HashSet<>();
        int height = 64;

        @Override
        public OptionalInt height(int x, int z) {
            return water.contains(key(x, z)) ? OptionalInt.empty() : OptionalInt.of(x > 100 ? height + x - 100 : height);
        }

        @Override
        public boolean isPath(int x, int z) {
            return paths.contains(key(x, z));
        }

        @Override
        public OptionalInt water(int x, int z) {
            return bridgeable.contains(key(x, z)) ? OptionalInt.of(height) : OptionalInt.empty();
        }

        static long key(int x, int z) {
            return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
        }
    }

    @Test
    void the_path_walks_straight_to_the_plaza() {
        var ground = new Flat();
        var center = new Position(0, 64, 0);

        var path = Footpaths.plan(new Position(0, 64, 12), center, 5, List.of(), ground);

        assertThat(path).hasSize(7).first().isEqualTo(new Position(0, 64, 12));
        assertThat(path.getLast()).isEqualTo(new Position(0, 64, 6));
    }

    @Test
    void it_joins_the_nearest_path_rather_than_walking_to_the_center() {
        var ground = new Flat();
        ground.paths.add(Flat.key(3, 20));

        var path = Footpaths.plan(new Position(0, 64, 20), new Position(0, 64, -40), 5, List.of(), ground);

        assertThat(path).containsExactly(new Position(0, 64, 20), new Position(1, 64, 20), new Position(2, 64, 20));
    }

    @Test
    void it_goes_round_other_buildings_and_water() {
        var ground = new Flat();
        for (int x = -6; x <= 6; x++) {
            ground.water.add(Flat.key(x, 8));
        }
        var shed = new Lot(HOUSE, new Position(-2, 64, 3), 5, 3);

        var path = Footpaths.plan(new Position(0, 64, 12), new Position(0, 64, 0), 2, List.of(shed), ground);

        assertThat(path).isNotEmpty();
        assertThat(path).noneMatch(at -> at.z() == 8 && Math.abs(at.x()) <= 6);
        assertThat(path).noneMatch(at -> at.x() >= -2 && at.x() <= 2 && at.z() >= 3 && at.z() <= 5);
    }

    @Test
    void a_door_already_on_the_plaza_or_a_path_needs_no_footpath() {
        var ground = new Flat();
        ground.paths.add(Flat.key(10, 10));

        assertThat(Footpaths.plan(new Position(1, 64, 1), Position.ORIGIN, 5, List.of(), ground)).isEmpty();
        assertThat(Footpaths.plan(new Position(10, 64, 10), new Position(0, 64, -40), 5, List.of(), ground)).isEmpty();
    }

    @Test
    void a_door_with_no_way_within_reach_gets_no_footpath() {
        var ground = new Flat();
        for (int i = -3; i <= 3; i++) {
            ground.water.add(Flat.key(i, -3));
            ground.water.add(Flat.key(i, 3));
            ground.water.add(Flat.key(-3, i));
            ground.water.add(Flat.key(3, i));
        }

        assertThat(Footpaths.plan(Position.ORIGIN, new Position(200, 64, 0), 5, List.of(), ground)).isEmpty();
    }

    @Test
    void it_climbs_no_more_than_a_block_per_step() {
        var ground = new Flat();

        var path = Footpaths.plan(new Position(100, 64, 0), new Position(110, 74, 0), 2, List.of(), ground);

        assertThat(path).isNotEmpty();
        for (int i = 1; i < path.size(); i++) {
            assertThat(Math.abs(path.get(i).y() - path.get(i - 1).y())).isLessThanOrEqualTo(1);
        }
    }

    @Test
    void the_door_opens_outside_the_lot_by_the_door_block_or_the_front() {
        var lot = new Lot(HOUSE, new Position(10, 64, 20), 7, 5);

        assertThat(Footpaths.outside(lot, Optional.of(new Position(12, 65, 24)), 0, -1)).isEqualTo(new Position(12, 65, 25));
        assertThat(Footpaths.outside(lot, Optional.of(new Position(10, 65, 22)), 0, -1)).isEqualTo(new Position(9, 65, 22));
        assertThat(Footpaths.outside(lot, Optional.empty(), 0, -1)).isEqualTo(new Position(13, 64, 19));
        assertThat(Footpaths.outside(lot, Optional.empty(), 1, 0)).isEqualTo(new Position(17, 64, 22));
    }

    @Test
    void water_with_no_way_round_is_crossed_by_a_short_bridge() {
        var ground = new Flat();
        for (int x = -60; x <= 60; x++) {
            for (int z = 6; z <= 8; z++) {
                ground.water.add(Flat.key(x, z));
                ground.bridgeable.add(Flat.key(x, z));
            }
        }

        var path = Footpaths.plan(new Position(3, 64, 12), new Position(0, 64, 0), 2, List.of(), ground);

        var bridge = Footpaths.bridges(path, ground);
        assertThat(bridge).hasSize(3).allMatch(at -> at.z() >= 6 && at.z() <= 8 && at.y() == 64);
        assertThat(path).isNotEmpty();
    }

    @Test
    void a_way_round_the_water_is_walked_rather_than_bridged() {
        var ground = new Flat();
        for (int x = -6; x <= 6; x++) {
            ground.water.add(Flat.key(x, 8));
            ground.bridgeable.add(Flat.key(x, 8));
        }

        var path = Footpaths.plan(new Position(0, 64, 12), new Position(0, 64, 0), 2, List.of(), ground);

        assertThat(path).isNotEmpty();
        assertThat(Footpaths.bridges(path, ground)).isEmpty();
    }

    @Test
    void water_wider_than_the_longest_bridge_is_not_crossed() {
        var ground = new Flat();
        for (int x = -60; x <= 60; x++) {
            for (int z = -20; z <= 20; z++) {
                if (z != 0 || Math.abs(x) > 2) {
                    ground.water.add(Flat.key(x, z));
                    ground.bridgeable.add(Flat.key(x, z));
                }
            }
        }

        var path = Footpaths.plan(new Position(0, 64, 22), new Position(0, 64, 0), 2, List.of(), ground);

        assertThat(path).isEmpty();
    }

    @Test
    void a_dip_in_the_path_is_filled() {
        var path = List.of(new Position(0, 64, 0), new Position(1, 63, 0), new Position(2, 64, 0),
                new Position(3, 63, 0), new Position(4, 62, 0));

        var smoothed = Footpaths.smooth(path);

        assertThat(smoothed).containsExactly(new Position(0, 64, 0), new Position(1, 64, 0), new Position(2, 64, 0),
                new Position(3, 63, 0), new Position(4, 62, 0));
    }

    @Test
    void a_drop_beside_the_path_gets_a_railing_but_the_path_and_lots_do_not() {
        var ground = new Flat() {
            @Override
            public OptionalInt height(int x, int z) {
                return z == 1 ? OptionalInt.of(60) : super.height(x, z);
            }
        };
        var path = List.of(new Position(0, 64, 0), new Position(1, 64, 0), new Position(1, 64, 1));
        var shed = new Lot(HOUSE, new Position(-1, 64, 1), 1, 1);

        var rails = Footpaths.railings(path, List.of(shed), ground);

        assertThat(rails).contains(new Position(0, 65, 1), new Position(2, 65, 1))
                .doesNotContain(new Position(1, 65, 1), new Position(-1, 65, 1))
                .allMatch(at -> at.z() == 1 || at.z() == 2);
    }

    @Test
    void the_path_keeps_away_from_an_edge_when_it_can() {
        var ground = new Flat() {
            @Override
            public OptionalInt height(int x, int z) {
                return x == -1 && z > 2 && z < 12 ? OptionalInt.of(60) : super.height(x, z);
            }
        };

        var path = Footpaths.plan(new Position(0, 64, 12), new Position(0, 64, 0), 2, List.of(), ground);

        assertThat(path).isNotEmpty();
        assertThat(path.stream().filter(at -> at.x() == 0 && at.z() > 3 && at.z() < 11)).isEmpty();
    }

    /**
     * Natural ground the builder may dig and make up: flat at 64 save where told, with wild trees
     * where told (a trunk is no ground to walk on, but the builder fells it).
     */
    private static class Wild extends Flat {
        final Map<Long, Integer> heights = new HashMap<>();
        final Set<Long> trees = new HashSet<>();

        @Override
        public OptionalInt height(int x, int z) {
            if (trees.contains(key(x, z)) || water.contains(key(x, z))) {
                return OptionalInt.empty();
            }
            return OptionalInt.of(heights.getOrDefault(key(x, z), height));
        }

        @Override
        public OptionalInt felled(int x, int z) {
            return trees.contains(key(x, z)) ? OptionalInt.of(heights.getOrDefault(key(x, z), height)) : OptionalInt.empty();
        }

        @Override
        public boolean diggable(int x, int z) {
            return !paths.contains(key(x, z)) && !water.contains(key(x, z));
        }
    }

    /** Playtest 2026-12-17: a house in the woods had no path, its door shut in by trunks. */
    @Test
    void a_wood_with_no_way_round_is_felled_through() {
        var ground = new Wild();
        for (int x = -60; x <= 60; x++) {
            ground.trees.add(Flat.key(x, 8));
        }

        var path = Footpaths.plan(new Position(0, 64, 12), new Position(0, 64, 0), 2, List.of(), ground);

        assertThat(path).isNotEmpty().anyMatch(at -> at.z() == 8 && at.y() == 64);
        assertThat(Footpaths.felled(path, ground)).hasSize(1).allMatch(at -> at.z() == 8);
    }

    @Test
    void a_tree_in_the_doorway_is_felled_for_the_path() {
        var ground = new Wild();
        ground.trees.add(Flat.key(0, 12));

        var path = Footpaths.plan(new Position(0, 64, 12), new Position(0, 64, 0), 2, List.of(), ground);

        assertThat(path).isNotEmpty().first().isEqualTo(new Position(0, 64, 12));
    }

    @Test
    void a_tree_is_walked_round_when_the_way_round_is_short() {
        var ground = new Wild();
        ground.trees.add(Flat.key(0, 8));

        var path = Footpaths.plan(new Position(0, 64, 12), new Position(0, 64, 0), 2, List.of(), ground);

        assertThat(Footpaths.felled(path, ground)).isEmpty();
    }

    /** Playtest 2026-12-17: a house stood at the bottom of a pit nobody could climb out of. */
    @Test
    void a_bank_too_high_to_climb_is_dug_into_a_ramp() {
        var ground = new Wild();
        for (int x = -60; x <= 60; x++) {
            for (int z = -60; z <= 8; z++) {
                ground.heights.put(Flat.key(x, z), 68);
            }
        }

        var path = Footpaths.plan(new Position(0, 64, 12), new Position(0, 68, 0), 2, List.of(), ground);

        assertThat(path).isNotEmpty().first().isEqualTo(new Position(0, 64, 12));
        for (int i = 1; i < path.size(); i++) {
            assertThat(Math.abs(path.get(i).y() - path.get(i - 1).y())).as("a step of the ramp").isLessThanOrEqualTo(1);
        }
        assertThat(path).allSatisfy(at -> {
            int natural = ground.height(at.x(), at.z()).orElseThrow();
            assertThat(at.y()).isBetween(natural - Footpaths.CUT, natural + Footpaths.FILL);
        });
        assertThat(path.getLast().y()).isEqualTo(68);
    }

    @Test
    void ground_nobody_may_dig_is_never_graded() {
        var ground = new Flat() {
            @Override
            public OptionalInt height(int x, int z) {
                return OptionalInt.of(z <= 8 ? 68 : 64);
            }
        };

        assertThat(Footpaths.plan(new Position(0, 64, 12), new Position(0, 68, 0), 2, List.of(), ground)).isEmpty();
    }

    @Test
    void a_path_never_digs_the_way_it_joins() {
        // Natural ground even where it is a way (a gravel lane is both): the way is still never dug.
        var ground = new Wild() {
            @Override
            public boolean diggable(int x, int z) {
                return true;
            }
        };
        for (int x = -60; x <= 60; x++) {
            ground.heights.put(Flat.key(x, 8), 66);
            ground.paths.add(Flat.key(x, 8));
        }

        var path = Footpaths.plan(new Position(0, 64, 12), new Position(0, 64, -40), 2, List.of(), ground);

        assertThat(path).isNotEmpty();
        // The way at 66 is joined from 65 at least: the path climbs to it, the way stays as it is.
        assertThat(path.getLast().y()).isGreaterThanOrEqualTo(65);
    }

    @Test
    void the_path_leaves_the_door_at_the_floor_of_the_building() {
        var ground = new Wild();
        ground.heights.put(Flat.key(0, 12), 66);

        var path = Footpaths.plan(new Position(0, 64, 12), 64, new Position(0, 64, 0), 2, List.of(), ground);

        assertThat(path).isNotEmpty().first().isEqualTo(new Position(0, 64, 12));
    }

    /**
     * Out of a dead end only by going back and forth over the door's column at two heights: a
     * column has one surface, so there is no path to lay.
     */
    @Test
    void a_walk_that_crosses_a_column_twice_is_no_path() {
        var ground = new Wild() {
            @Override
            public OptionalInt height(int x, int z) {
                if (x == 0 && z == 12 || x == 1 && z == 12) {
                    return OptionalInt.of(64);
                }
                return x == 0 && z <= 11 ? OptionalInt.of(68) : OptionalInt.empty();
            }
        };

        assertThat(Footpaths.plan(new Position(0, 64, 12), 64, new Position(0, 68, 0), 2, List.of(), ground)).isEmpty();
    }

    /** What the lot planner asks: whether a path could be made, by the same rules, without making it. */
    @Test
    void reachable_answers_as_the_path_would() {
        var bank = new Wild();
        var wood = new Wild();
        for (int x = -60; x <= 60; x++) {
            for (int z = -60; z <= 8; z++) {
                bank.heights.put(Flat.key(x, z), 68);
            }
            wood.trees.add(Flat.key(x, 8));
        }
        var cliff = new Flat() {
            @Override
            public OptionalInt height(int x, int z) {
                return OptionalInt.of(z <= 8 ? 68 : 64);
            }
        };
        var door = new Position(0, 64, 12);
        var center = new Position(0, 64, 0);

        assertThat(Footpaths.reachable(door, 64, center, 2, List.of(), bank)).as("a ramp is dug").isTrue();
        assertThat(Footpaths.reachable(door, 64, center, 2, List.of(), wood)).as("the wood is felled").isTrue();
        assertThat(Footpaths.reachable(door, 64, center, 2, List.of(), cliff)).as("nobody may dig the cliff").isFalse();
        assertThat(Footpaths.reachable(new Position(0, 64, 60), 64, center, 2, List.of(), new Wild()))
                .as("the plaza is past the longest walk").isFalse();
    }

    @Test
    void reachable_crosses_no_more_water_than_the_longest_bridge() {
        var river = new Flat();
        var lake = new Flat();
        for (int x = -60; x <= 60; x++) {
            for (int z = 6; z <= 8; z++) {
                river.water.add(Flat.key(x, z));
                river.bridgeable.add(Flat.key(x, z));
            }
            for (int z = -14; z <= 8; z++) {
                lake.water.add(Flat.key(x, z));
                lake.bridgeable.add(Flat.key(x, z));
            }
        }
        var center = new Position(0, 64, -20);

        assertThat(Footpaths.reachable(new Position(0, 64, 12), 64, new Position(0, 64, 0), 2, List.of(), river)).isTrue();
        assertThat(Footpaths.reachable(new Position(0, 64, 12), 64, center, 2, List.of(), lake)).isFalse();
    }

    @Test
    void reachable_never_walks_through_a_lot() {
        var pond = new Wild();
        for (int i = -3; i <= 3; i++) {
            for (var at : new int[][] {{i, 9}, {i, 15}, {-3, 9 + i + 3}, {3, 9 + i + 3}}) {
                if (!(at[0] == 0 && at[1] == 9)) {
                    pond.water.add(Flat.key(at[0], at[1]));
                }
            }
        }
        var door = new Position(0, 64, 12);
        var center = new Position(0, 64, 0);
        var shed = new Lot(HOUSE, new Position(-1, 64, 8), 3, 2);

        assertThat(Footpaths.reachable(door, 64, center, 2, List.of(), pond)).as("out by the gap").isTrue();
        assertThat(Footpaths.reachable(door, 64, center, 2, List.of(shed), pond)).as("the shed stands in the gap").isFalse();
    }
}
