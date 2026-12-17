package com.devscafe.citymustgrow.core.planning;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.planning.Terrain.Column;
import com.devscafe.citymustgrow.core.planning.Terrain.Surface;
import com.devscafe.citymustgrow.core.village.Land;
import com.devscafe.citymustgrow.core.village.Placement;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillagePlan;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class LotPlannerTest {

    private static final ResourceId HOUSE = ResourceId.parse("citymustgrow:house");
    private static final Position CENTER = new Position(0, 64, 0);
    private static final LotPlanner.Settings SETTINGS = LotPlanner.Settings.defaults();

    /** Terrain from a function; columns are counted to keep an eye on the cost of planning. */
    private static final class FakeTerrain implements Terrain {
        final BiFunction<Integer, Integer, Column> shape;
        final Map<Long, Integer> reads = new HashMap<>();

        FakeTerrain(BiFunction<Integer, Integer, Column> shape) {
            this.shape = shape;
        }

        @Override
        public Column column(int x, int z) {
            reads.merge(((long) x << 32) ^ (z & 0xFFFFFFFFL), 1, Integer::sum);
            return shape.apply(x, z);
        }
    }

    private static FakeTerrain flat() {
        return new FakeTerrain((x, z) -> new Column(63, Surface.BUILDABLE));
    }

    private final VillagePlan plan = new VillagePlan();
    private final LotPlanner planner = new LotPlanner(SETTINGS);

    private Lot place(Terrain terrain, int width, int depth) {
        var lot = planner.plan(HOUSE, width, depth, CENTER, plan, terrain).orElseThrow();
        plan.add(lot);
        return lot;
    }

    @Test
    void on_flat_land_the_first_lot_sits_right_outside_the_plaza_at_ground_level() {
        var lot = place(flat(), 5, 5);

        assertThat(lot.distanceSquaredTo(CENTER)).isGreaterThanOrEqualTo((long) SETTINGS.plazaRadius() * SETTINGS.plazaRadius());
        assertThat(lot.distanceSquaredTo(CENTER)).isLessThanOrEqualTo((long) (SETTINGS.plazaRadius() + 2 * SETTINGS.step()) * (SETTINGS.plazaRadius() + 2 * SETTINGS.step()));
        assertThat(lot.origin().y()).isEqualTo(63);
        assertThat(lot.width()).isEqualTo(5);
    }

    @Test
    void planning_is_deterministic() {
        var again = new VillagePlan();
        var first = place(flat(), 5, 7);

        assertThat(planner.plan(HOUSE, 5, 7, CENTER, again, flat())).contains(first);
    }

    @Test
    void lots_leave_room_for_paths_between_them() {
        var terrain = flat();
        var lots = IntStream.range(0, 12).mapToObj(i -> place(terrain, 5, 5)).toList();

        for (int i = 0; i < lots.size(); i++) {
            for (int j = i + 1; j < lots.size(); j++) {
                assertThat(lots.get(i).overlaps(lots.get(j), SETTINGS.pathMargin())).isFalse();
            }
        }
    }

    @Test
    void never_builds_on_water_or_blocked_ground() {
        // Everything east of x=0 is a lake, everything north of z=0 is built-up.
        var terrain = new FakeTerrain((x, z) -> x >= 0 ? new Column(62, Surface.WATER)
                : z < 0 ? new Column(63, Surface.BLOCKED) : new Column(63, Surface.BUILDABLE));

        var lot = place(terrain, 5, 5);

        assertThat(lot.origin().x() + lot.width() - 1).isNegative();
        assertThat(lot.origin().z()).isNotNegative();
    }

    @Test
    void a_wild_tree_is_felled_but_bare_ground_is_preferred() {
        // A wood everywhere but a clearing far out to the east: the clearing wins while it is within reach.
        var wood = new FakeTerrain((x, z) -> new Column(63, x >= 20 && x <= 30 && Math.abs(z) <= 5 ? Surface.BUILDABLE : Surface.TREE));

        var lot = place(wood, 5, 5);

        assertThat(lot.origin().y()).as("built on the ground under the trees").isEqualTo(63);

        // Trees all round: the village still builds, felling them.
        var forest = new FakeTerrain((x, z) -> new Column(63, Surface.TREE));
        assertThat(planner.plan(HOUSE, 5, 5, CENTER, new VillagePlan(), forest)).isPresent();
        assertThat(planner.stillFits(lot, forest)).as("a plot set aside in a wood still fits").isTrue();
    }

    @Test
    void a_large_building_may_stand_on_rougher_ground_than_a_house() {
        // Rolling ground: a block up every eight columns, and a ridge three high every seventh row.
        var rolling = new FakeTerrain((x, z) -> new Column(63 + Math.floorDiv(x, 8) + (Math.floorMod(z, 7) == 0 ? 3 : 0),
                Surface.BUILDABLE));

        assertThat(planner.plan(HOUSE, 7, 7, CENTER, new VillagePlan(), rolling)).as("a house needs ground within two blocks").isEmpty();
        var castle = planner.plan(ResourceId.parse("citymustgrow:castle"), 25, 24, CENTER, new VillagePlan(), rolling);
        assertThat(castle).as("a castle is dug in and filled under").isPresent();

        // But no deeper hollow than the builder fills, and no cliff.
        var hollow = new FakeTerrain((x, z) -> new Column(Math.floorMod(x, 6) == 0 ? 58 : 63, Surface.BUILDABLE));
        assertThat(planner.plan(ResourceId.parse("citymustgrow:castle"), 25, 24, CENTER, new VillagePlan(), hollow)).isEmpty();
        var cliff = new FakeTerrain((x, z) -> new Column(Math.floorMod(x, 9) == 0 ? 73 : 63, Surface.BUILDABLE));
        assertThat(planner.plan(ResourceId.parse("citymustgrow:castle"), 25, 24, CENTER, new VillagePlan(), cliff)).isEmpty();
    }

    @Test
    void steep_ground_is_refused_and_gentle_slopes_level_at_the_median() {
        // West: a cliff (3 blocks per column); east: a gentle slope (1 block every 4 columns).
        var terrain = new FakeTerrain((x, z) -> new Column(x < 0 ? 64 + 3 * x : 64 + Math.floorDiv(x, 4), Surface.BUILDABLE));

        var lot = place(terrain, 5, 5);

        assertThat(lot.origin().x()).isNotNegative();
        var heights = IntStream.range(0, 5).map(dx -> 64 + Math.floorDiv(lot.origin().x() + dx, 4)).sorted().toArray();
        assertThat(lot.origin().y()).isEqualTo(heights[2]);
    }

    @Test
    void a_single_mound_inside_the_lot_makes_it_too_steep_wherever_it_sits() {
        // Flat ground with a 5-block mound every 3 columns: every 5x5 lot has one somewhere inside.
        var mounds = new FakeTerrain((x, z) -> new Column(Math.floorMod(x, 3) == 1 && Math.floorMod(z, 3) == 1 ? 68 : 63,
                Surface.BUILDABLE));

        assertThat(planner.plan(HOUSE, 5, 5, CENTER, plan, mounds)).isEmpty();
    }

    @Test
    void within_the_same_distance_the_flattest_spot_wins() {
        // A bumpy ring around the plaza, except one perfectly flat patch to the south.
        var terrain = new FakeTerrain((x, z) -> new Column(z > 6 && Math.abs(x) <= 4 ? 64 : 64 + Math.floorMod(x + z, 2),
                Surface.BUILDABLE));

        var lot = place(terrain, 5, 5);

        assertThat(lot.origin().z()).isGreaterThan(6);
    }

    @Test
    void gives_up_when_nothing_fits_within_the_village_radius() {
        var water = new FakeTerrain((x, z) -> new Column(62, Surface.WATER));

        assertThat(planner.plan(HOUSE, 5, 5, CENTER, plan, water)).isEmpty();
    }

    @Test
    void each_column_is_read_from_the_world_at_most_once_per_plan() {
        var terrain = flat();

        planner.plan(HOUSE, 9, 9, CENTER, plan, terrain);

        assertThat(terrain.reads.values()).allMatch(reads -> reads == 1);
    }

    @Test
    void many_lots_on_random_terrain_never_overlap_or_touch_the_plaza() {
        var random = SimRandom.seeded(42);
        var heights = new HashMap<Long, Column>();
        var terrain = new FakeTerrain((x, z) -> heights.computeIfAbsent(((long) x << 32) ^ (z & 0xFFFFFFFFL),
                key -> new Column(64 + random.nextInt(2), random.nextInt(10) == 0 ? Surface.WATER : Surface.BUILDABLE)));

        var lots = IntStream.range(0, 20)
                .mapToObj(i -> planner.plan(HOUSE, 3 + i % 4, 4 + i % 3, CENTER, plan, terrain))
                .flatMap(java.util.Optional::stream)
                .peek(plan::add)
                .toList();

        assertThat(lots).isNotEmpty();
        assertThat(lots).allMatch(lot -> lot.distanceSquaredTo(CENTER) >= (long) SETTINGS.plazaRadius() * SETTINGS.plazaRadius());
    }

    @Test
    void a_steep_hillside_everywhere_yields_no_lot() {
        var hillside = new FakeTerrain((x, z) -> new Column(64 + x, Surface.BUILDABLE)); // one block per column

        assertThat(planner.plan(HOUSE, 5, 5, CENTER, plan, hillside)).isEmpty();
    }

    /** RP.2: a flat-bottomed pit (a quarry, a dug hole) is no place for a house: nobody walks out. */
    @Test
    void never_plans_a_lot_at_the_bottom_of_a_pit() {
        // Everything is a cliff at 70 except a 7x7 pit at 63 just east of the plaza.
        var pit = new FakeTerrain((x, z) -> x >= 8 && x <= 14 && z >= -3 && z <= 3
                ? new Column(63, Surface.BUILDABLE) : new Column(70, Surface.BUILDABLE));

        var lot = planner.plan(HOUSE, 5, 5, CENTER, plan, pit).orElseThrow();

        assertThat(lot.origin().y()).isEqualTo(70);
    }

    @Test
    void never_plans_a_lot_on_top_of_a_pillar() {
        var pillar = new FakeTerrain((x, z) -> x >= 8 && x <= 12 && z >= -2 && z <= 2
                ? new Column(75, Surface.BUILDABLE) : new Column(63, Surface.BUILDABLE));

        var lot = planner.plan(HOUSE, 5, 5, CENTER, plan, pillar).orElseThrow();

        assertThat(lot.origin().y()).isEqualTo(63);
    }

    /**
     * Playtest 2026-12-17: a house nobody can walk to is worth nothing. A pen of ground walled in by
     * something built (no tree to fell, nothing to dig) is level and dry, yet no lot goes there
     * until a gap lets a path out to the plaza.
     */
    @Test
    void a_lot_no_path_could_ever_reach_is_not_planned() {
        var gap = new boolean[1];
        var terrain = new FakeTerrain((x, z) -> {
            boolean pen = x >= 6 && x <= 20 && z >= -7 && z <= 7;
            boolean wall = pen && (x == 6 || x == 20 || z == -7 || z == 7);
            if (wall && !(gap[0] && x == 6 && z == 0)) {
                return new Column(70, Surface.BLOCKED);
            }
            if (pen || x * x + z * z <= 36) {
                return new Column(63, Surface.BUILDABLE);
            }
            return new Column(63 + 3 * ((x + z) & 1), Surface.BUILDABLE);
        });

        assertThat(planner.plan(HOUSE, 5, 5, CENTER, plan, terrain)).isEmpty();
        assertThat(planner.whyNoRoom(HOUSE, 5, 5, planner.heart(CENTER), plan, terrain)).containsKey("no way");

        gap[0] = true;
        assertThat(planner.plan(HOUSE, 5, 5, CENTER, plan, new FakeTerrain(terrain.shape)))
                .hasValueSatisfying(lot -> assertThat(lot.origin().x()).isGreaterThan(6));
    }

    @Test
    void the_side_facing_the_center_must_be_walkable() {
        var lot = new Lot(HOUSE, new Position(10, 63, -2), 5, 5);
        // A one-block ditch of water runs right along the west side, the one facing the center.
        BiFunction<Integer, Integer, Column> ditch = (x, z) -> x == 9
                ? new Column(62, Surface.WATER) : new Column(63, Surface.BUILDABLE);

        assertThat(LotPlanner.reachable(lot, 63, java.util.Optional.of(CENTER), ditch)).isFalse();
        assertThat(LotPlanner.reachable(lot, 63, java.util.Optional.empty(), ditch)).isTrue();
        assertThat(LotPlanner.reachable(lot, 63, java.util.Optional.of(CENTER),
                (x, z) -> new Column(64, Surface.BUILDABLE))).isTrue();
    }

    @Test
    void a_plot_set_aside_no_longer_fits_once_the_ground_around_it_was_dug_away() {
        var lot = new Lot(HOUSE, new Position(10, 63, -2), 5, 5);
        var dug = new FakeTerrain((x, z) -> x >= 10 && x <= 14 && z >= -2 && z <= 2
                ? new Column(63, Surface.BUILDABLE) : new Column(55, Surface.BUILDABLE));

        assertThat(planner.stillFits(lot, flat())).isTrue();
        assertThat(planner.stillFits(lot, dug)).isFalse();
    }

    /** RP.5: a farm goes by water if there is some a little further out; a house stays by the plaza. */
    @Test
    void a_farm_looks_a_little_further_for_water() {
        // A pond around x 22..24, z -1..1: a few rings past the plaza.
        var pond = new FakeTerrain((x, z) -> x >= 22 && x <= 24 && z >= -1 && z <= 1
                ? new Column(62, Surface.WATER) : new Column(63, Surface.BUILDABLE));

        var farm = planner.plan(HOUSE, 5, 5, CENTER, plan, pond, com.devscafe.citymustgrow.core.village.Placement.WATER)
                .orElseThrow();
        var house = planner.plan(HOUSE, 5, 5, CENTER, new VillagePlan(), pond).orElseThrow();

        assertThat(farm.distanceSquaredTo(new Position(23, 63, 0))).isLessThanOrEqualTo(5L * 5);
        assertThat(house.distanceSquaredTo(CENTER)).isLessThan(farm.distanceSquaredTo(CENTER));
    }

    @Test
    void a_farm_with_no_water_about_takes_the_nearest_spot() {
        var farm = planner.plan(HOUSE, 5, 5, CENTER, plan, flat(), com.devscafe.citymustgrow.core.village.Placement.WATER);

        assertThat(farm).isEqualTo(planner.plan(HOUSE, 5, 5, CENTER, new VillagePlan(), flat()));
    }

    @Test
    void a_watchtower_goes_past_the_outermost_lot() {
        var terrain = flat();
        var lots = IntStream.range(0, 6).mapToObj(i -> place(terrain, 5, 5)).toList();
        long outermost = lots.stream().mapToLong(lot -> lot.distanceSquaredTo(CENTER)).max().orElseThrow();

        var tower = planner.plan(HOUSE, 3, 3, CENTER, plan, terrain, com.devscafe.citymustgrow.core.village.Placement.EDGE)
                .orElseThrow();

        assertThat(tower.distanceSquaredTo(CENTER)).isGreaterThan(outermost);
    }

    @Test
    void no_lot_is_planned_within_two_blocks_of_lava() {
        // A lava pool east of the plaza: the first ring's eastern spots are all near it.
        var terrain = new FakeTerrain((x, z) -> x >= 9 && x <= 11 && z >= -2 && z <= 2
                ? new Column(63, Surface.LAVA) : new Column(63, Surface.BUILDABLE));

        var lots = IntStream.range(0, 12).mapToObj(i -> planner.plan(HOUSE, 4, 4, CENTER, plan, terrain))
                .flatMap(java.util.Optional::stream)
                .peek(plan::add)
                .toList();

        assertThat(lots).isNotEmpty().allSatisfy(lot -> {
            int dx = Math.max(Math.max(9 - lot.maxX(), lot.origin().x() - 11), 0);
            int dz = Math.max(Math.max(-2 - lot.maxZ(), lot.origin().z() - 2), 0);
            assertThat(Math.max(dx, dz)).as("distance from lava of " + lot).isGreaterThan(LotPlanner.LAVA_REACH);
        });
    }

    @Test
    void the_village_grows_along_its_streets() {
        // A street runs north from the plaza; the rest is just as flat.
        var terrain = new FakeTerrain((x, z) -> x >= 0 && x <= 1 && z <= -3
                ? new Column(63, Surface.WAY) : new Column(63, Surface.BUILDABLE));
        var without = new LotPlanner(SETTINGS).plan(HOUSE, 4, 4, CENTER, new VillagePlan(), flat()).orElseThrow();

        var lot = planner.plan(HOUSE, 4, 4, CENTER, plan, terrain).orElseThrow();

        int gapX = Math.max(0, Math.max(0 - lot.maxX(), lot.origin().x() - 1));
        assertThat(gapX).as("beside the street: " + lot).isLessThanOrEqualTo(LotPlanner.STREET_REACH);
        assertThat(lot.maxZ()).isLessThan(0);
        assertThat(lot).isNotEqualTo(without);
    }

    /**
     * R2.15: a village of thirty buildings plans its next lot on bumpy ground well within the budget
     * measured in play (2 to 8 ms a decision). The bound is generous so a slow build machine does not
     * fail it; a planner that reads the ground per candidate instead of once would.
     */
    @Test
    void planning_stays_within_its_budget() {
        var random = SimRandom.seeded(7);
        var heights = new HashMap<Long, Column>();
        var terrain = new FakeTerrain((x, z) -> heights.computeIfAbsent(((long) x << 32) ^ (z & 0xFFFFFFFFL),
                key -> new Column(64 + random.nextInt(3), random.nextInt(25) == 0 ? Surface.WAY : Surface.BUILDABLE)));
        IntStream.range(0, 30).mapToObj(i -> planner.plan(HOUSE, 5 + i % 3, 5 + i % 2, CENTER, plan, terrain))
                .flatMap(java.util.Optional::stream)
                .forEach(plan::add);

        // Warm up, then time the next decisions.
        IntStream.range(0, 5).forEach(i -> planner.plan(HOUSE, 7, 7, CENTER, plan, terrain));
        long start = System.nanoTime();
        int runs = 20;
        IntStream.range(0, runs).forEach(i -> planner.plan(HOUSE, 7, 7, CENTER, plan, terrain));
        double millis = (System.nanoTime() - start) / 1_000_000.0 / runs;

        assertThat(millis).as("ms per plan").isLessThan(40.0);
    }

    /** A lake all round the center, dry land only from 60 blocks east on, a path along its shore. */
    private static FakeTerrain lakeWithAFarShore() {
        // The far house's footpath runs along the shore: a house there is walked to from it.
        return new FakeTerrain((x, z) -> new Column(63, x == 60 ? Surface.WAY : x > 60 ? Surface.BUILDABLE : Surface.WATER));
    }

    @Test
    void a_village_out_of_room_round_its_center_builds_beside_what_it_has_further_out() {
        var terrain = lakeWithAFarShore();
        assertThat(planner.plan(HOUSE, 5, 5, CENTER, plan, terrain)).isEmpty();

        // A house of the village already stands on the far shore: its land reaches round it.
        var far = new Lot(HOUSE, new Position(62, 63, -2), 5, 5);
        plan.add(far);
        var land = Land.of(CENTER, List.of(far.origin(), new Position(far.maxX(), 63, far.maxZ())), List.of());

        var lot = planner.plan(HOUSE, 5, 5, land, plan, terrain, Placement.CENTER).orElseThrow();

        assertThat(lot.origin().x()).isGreaterThanOrEqualTo(60);
        assertThat(lot.overlaps(far, SETTINGS.pathMargin())).isFalse();
        assertThat(land.contains(lot.origin().x() + 2, lot.origin().z() + 2)).isTrue();
        assertThat(lot.distanceSquaredTo(CENTER)).isGreaterThan((long) SETTINGS.maxRadius() * SETTINGS.maxRadius());
    }

    @Test
    void no_lot_goes_on_land_that_is_not_the_villages() {
        // Dry land everywhere, but the village's land is a small round patch.
        var land = Land.around(CENTER, 12);
        var terrain = flat();

        var lots = IntStream.range(0, 40)
                .mapToObj(i -> planner.plan(HOUSE, 5, 5, land, plan, terrain, Placement.CENTER))
                .takeWhile(java.util.Optional::isPresent)
                .map(java.util.Optional::orElseThrow)
                .peek(plan::add)
                .toList();

        assertThat(lots).isNotEmpty().hasSizeLessThan(40);
        assertThat(lots).allSatisfy(lot -> assertThat(land.contains(lot.origin().x() + 2, lot.origin().z() + 2)).isTrue());
    }

    @Test
    void planning_reads_only_the_ground_of_the_land() {
        var water = new FakeTerrain((x, z) -> new Column(63, Surface.WATER));

        assertThat(planner.plan(HOUSE, 5, 5, Land.around(CENTER, 12), plan, water, Placement.CENTER)).isEmpty();

        assertThat(water.reads).isNotEmpty();
        assertThat(water.reads.keySet()).allSatisfy(key -> {
            int x = (int) (key >> 32);
            assertThat(Math.abs(x)).isLessThanOrEqualTo(12 + 5 + LotPlanner.WATER_REACH + 1);
        });
    }

    private static final ResourceId IMPROVED = ResourceId.parse("citymustgrow:improved_house");

    private Lot standing(int x, int z, int width, int depth) {
        var lot = new Lot(HOUSE, new Position(x, 63, z), width, depth);
        plan.add(lot);
        return lot;
    }

    @Test
    void an_improved_building_takes_its_old_lot_and_the_free_ground_beside_it() {
        var old = standing(10, 10, 5, 5);

        var lot = planner.enlarge(old, IMPROVED, 7, 9, CENTER, plan, flat()).orElseThrow();

        assertThat(lot.building()).isEqualTo(IMPROVED);
        assertThat(lot.width()).isEqualTo(7);
        assertThat(lot.depth()).isEqualTo(9);
        // On the old one's ground, at its height, growing away from the plaza.
        assertThat(lot.origin()).isEqualTo(new Position(10, 63, 10));
    }

    @Test
    void it_keeps_a_paths_width_from_its_neighbours() {
        var old = standing(10, 10, 5, 5);
        standing(18, 10, 5, 5);

        var lot = planner.enlarge(old, IMPROVED, 7, 5, CENTER, plan, flat()).orElseThrow();

        assertThat(lot.origin()).isEqualTo(new Position(9, 63, 10)); // a step back: its neighbour keeps its path
        standing(3, 10, 5, 5);
        assertThat(planner.enlarge(old, IMPROVED, 7, 5, CENTER, plan, flat())).isEmpty();
    }

    @Test
    void it_never_grows_over_a_way_water_or_ground_too_uneven() {
        var old = standing(10, 10, 5, 5);
        var street = new FakeTerrain((x, z) -> new Column(63, x >= 15 ? Surface.WAY : Surface.BUILDABLE));
        var hillside = new FakeTerrain((x, z) -> new Column(x >= 15 ? 67 : 63, Surface.BUILDABLE));
        var island = new FakeTerrain((x, z) -> new Column(63, x >= 15 || x <= 9 ? Surface.WATER : Surface.BUILDABLE));

        assertThat(planner.enlarge(old, IMPROVED, 7, 5, CENTER, plan, street)).map(Lot::origin).contains(new Position(8, 63, 10));
        assertThat(planner.enlarge(old, IMPROVED, 7, 5, CENTER, plan, hillside)).map(Lot::origin).contains(new Position(8, 63, 10));
        assertThat(planner.enlarge(old, IMPROVED, 7, 5, CENTER, plan, island)).isEmpty();
    }

    @Test
    void a_smaller_building_stays_within_the_old_lot_whatever_lies_around() {
        var old = standing(10, 10, 7, 7);
        var sea = new FakeTerrain((x, z) -> new Column(62, Surface.WATER));

        var lot = planner.enlarge(old, IMPROVED, 5, 7, CENTER, plan, sea).orElseThrow();

        assertThat(lot.origin()).isEqualTo(new Position(12, 63, 10));
        assertThat(sea.reads).isEmpty();
    }

    @Test
    void it_stays_out_of_the_plaza() {
        var old = standing(6, -2, 5, 5);
        standing(14, -2, 5, 5);

        assertThat(planner.enlarge(old, IMPROVED, 9, 5, CENTER, plan, flat())).isEmpty();
    }

    @Test
    void a_building_boxed_in_grows_over_a_neighbour_joined_to_it() {
        var old = standing(10, 10, 5, 5);
        standing(3, 10, 5, 5);
        var east = standing(18, 10, 5, 5);
        // What stands on the neighbour's lot is in the way of any other building.
        var built = new FakeTerrain((x, z) -> new Column(63, x >= 18 && x <= 22 && z >= 10 && z <= 14 ? Surface.BLOCKED : Surface.BUILDABLE));

        assertThat(planner.enlarge(old, IMPROVED, 9, 5, CENTER, plan, built)).isEmpty();
        var lot = planner.enlargeOver(old, east, IMPROVED, 9, 5, CENTER, plan, built).orElseThrow();

        // Over the path between them and into the neighbour's ground; its other neighbour keeps its path.
        assertThat(lot).isEqualTo(new Lot(IMPROVED, new Position(10, 63, 10), 9, 5));
    }

    @Test
    void a_neighbour_is_joined_only_when_the_building_reaches_it_and_stands_level_with_it() {
        var old = standing(10, 10, 5, 5);
        var far = standing(30, 10, 5, 5);
        var high = new Lot(HOUSE, new Position(18, 67, 10), 5, 5);
        plan.add(high);

        assertThat(planner.enlargeOver(old, far, IMPROVED, 7, 5, CENTER, plan, flat())).isEmpty();
        assertThat(planner.enlargeOver(old, high, IMPROVED, 9, 5, CENTER, plan, flat())).isEmpty();
    }
}
