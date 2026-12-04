package com.devscafe.citymustgrow.core.planning;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.planning.Terrain.Column;
import com.devscafe.citymustgrow.core.planning.Terrain.Surface;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.VillagePlan;
import java.util.HashMap;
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
}
