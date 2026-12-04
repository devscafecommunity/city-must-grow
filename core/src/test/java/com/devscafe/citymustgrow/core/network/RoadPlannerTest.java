package com.devscafe.citymustgrow.core.network;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.network.RoadGround.Cell;
import com.devscafe.citymustgrow.core.network.RoadGround.Ground;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;
import java.util.function.BiFunction;
import org.junit.jupiter.api.Test;

class RoadPlannerTest {

    private static final Position WEST = new Position(0, 64, 0);
    private static final Position EAST = new Position(80, 64, 0);
    private final RoadPlanner planner = new RoadPlanner(RoadPlanner.Settings.defaults());

    private static RoadGround ground(BiFunction<Integer, Integer, Cell> shape) {
        return shape::apply;
    }

    private static final RoadGround FLAT = ground((x, z) -> new Cell(64, Ground.OPEN));

    /** A lake (level with the shore) across the straight line, with a way round to the north (negative z). */
    private static final RoadGround LAKE = ground((x, z) -> x > 30 && x < 50 && z > -20
            ? new Cell(64, Ground.WATER) : new Cell(64, Ground.OPEN));

    @Test
    void on_open_flat_land_the_road_runs_straight_from_center_to_center() {
        var road = planner.plan(WEST, EAST, FLAT).orElseThrow();

        assertThat(road.waypoints().get(0)).isEqualTo(new RoadPoint(0, 0));
        assertThat(road.waypoints().get(road.waypoints().size() - 1)).isEqualTo(new RoadPoint(80, 0));
        assertThat(road.columns()).allSatisfy(point -> assertThat(point.z()).isZero());
        assertThat(road.columns()).hasSize(81);
    }

    @Test
    void the_road_goes_round_water() {
        var road = planner.plan(WEST, EAST, LAKE).orElseThrow();

        assertThat(road.columns()).noneMatch(point -> LAKE.cell(point.x(), point.z()).ground() == Ground.WATER);
        assertThat(road.columns()).anyMatch(point -> point.z() <= -20);
    }

    @Test
    void the_road_goes_round_a_cliff_instead_of_climbing_it() {
        // So long a way round that only the climb limit, not the climbing cost, makes the road take it.
        RoadGround cliff = ground((x, z) -> new Cell(x > 40 && x < 44 && z > -40 ? 90 : 64, Ground.OPEN));

        var road = planner.plan(WEST, EAST, cliff).orElseThrow();

        assertThat(road.columns()).noneMatch(point -> cliff.cell(point.x(), point.z()).y() == 90);
    }

    @Test
    void buildings_and_trees_are_avoided_when_there_is_open_land_around() {
        RoadGround village = ground((x, z) -> new Cell(64, x > 30 && x < 50 && z > -12 && z < 12 ? Ground.ROUGH : Ground.OPEN));

        var road = planner.plan(WEST, EAST, village).orElseThrow();

        assertThat(road.columns()).noneMatch(point -> village.cell(point.x(), point.z()).ground() == Ground.ROUGH);
    }

    @Test
    void unknown_land_is_crossed_as_if_it_were_open() {
        RoadGround fog = ground((x, z) -> x > 20 ? new Cell(Integer.MIN_VALUE, Ground.UNKNOWN) : new Cell(64, Ground.OPEN));

        var road = planner.plan(WEST, EAST, fog).orElseThrow();

        assertThat(road.columns()).allSatisfy(point -> assertThat(point.z()).isZero());
    }

    @Test
    void no_road_across_an_endless_sea() {
        RoadGround sea = ground((x, z) -> x > 30 && x < 50 ? new Cell(64, Ground.WATER) : new Cell(64, Ground.OPEN));

        assertThat(planner.plan(WEST, EAST, sea)).isEmpty();
    }

    @Test
    void the_same_land_always_gives_the_same_road() {
        assertThat(planner.plan(WEST, EAST, LAKE)).isEqualTo(planner.plan(WEST, EAST, LAKE));
    }

    @Test
    void road_columns_are_continuous_and_keep_clear_of_both_plazas() {
        var road = new Road(List.of(new RoadPoint(0, 0), new RoadPoint(8, 4), new RoadPoint(8, 20)));
        var columns = road.columns();

        for (int i = 1; i < columns.size(); i++) {
            var a = columns.get(i - 1);
            var b = columns.get(i);
            assertThat(Math.max(Math.abs(a.x() - b.x()), Math.abs(a.z() - b.z()))).isEqualTo(1);
        }
        assertThat(road.pavable(5)).noneMatch(point -> point.distanceSquared(new RoadPoint(0, 0)) <= 25
                || point.distanceSquared(new RoadPoint(8, 20)) <= 25);
        assertThat(road.pavable(5)).isNotEmpty();
    }
}
