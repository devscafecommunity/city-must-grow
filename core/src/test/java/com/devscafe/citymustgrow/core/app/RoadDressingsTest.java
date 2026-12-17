package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.network.Road;
import com.devscafe.citymustgrow.core.network.RoadGround;
import com.devscafe.citymustgrow.core.network.RoadPoint;
import com.devscafe.citymustgrow.core.structure.RoadColumn;
import com.devscafe.citymustgrow.core.structure.RoadGrade;
import com.devscafe.citymustgrow.core.structure.Role;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Stockpile;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class RoadDressingsTest {

    private static final int GROUND = 64;
    /** A road east along z = 0 from x = 0 to x = 60. */
    private static final Road EAST = new Road(List.of(new RoadPoint(0, 0), new RoadPoint(60, 0)));

    /** Flat land, with a river where {@code wet} says so. */
    private static RoadGround land(int riverFrom, int riverTo) {
        return (x, z) -> x >= riverFrom && x <= riverTo ? new RoadGround.Cell(GROUND - 1, RoadGround.Ground.WATER)
                : new RoadGround.Cell(GROUND, RoadGround.Ground.OPEN);
    }

    @Test
    void the_networks_ground_maps_to_the_dressers() {
        assertThat(RoadDressings.column(1, 2, new RoadGround.Cell(70, RoadGround.Ground.OPEN)))
                .isEqualTo(RoadColumn.land(1, 2, 70));
        assertThat(RoadDressings.column(1, 2, new RoadGround.Cell(70, RoadGround.Ground.ROUGH)))
                .isEqualTo(RoadColumn.land(1, 2, 70));
        assertThat(RoadDressings.column(1, 2, new RoadGround.Cell(62, RoadGround.Ground.WATER)))
                .isEqualTo(RoadColumn.water(1, 2, 62));
        assertThat(RoadDressings.column(1, 2, new RoadGround.Cell(-64, RoadGround.Ground.UNKNOWN)).ground())
                .isEqualTo(RoadColumn.Ground.UNKNOWN);
        assertThat(RoadDressings.column(1, 2, new RoadGround.Cell(40, RoadGround.Ground.LAVA)).ground())
                .isEqualTo(RoadColumn.Ground.UNKNOWN);
    }

    @Test
    void the_grade_follows_the_villages_level() {
        assertThat(RoadDressings.grade(VillageLevel.HAMLET)).isEqualTo(RoadGrade.TRACK);
        assertThat(RoadDressings.grade(VillageLevel.VILLAGE)).isEqualTo(RoadGrade.TRACK);
        assertThat(RoadDressings.grade(VillageLevel.TOWN)).isEqualTo(RoadGrade.COBBLED);
        assertThat(RoadDressings.grade(VillageLevel.WALLED_TOWN)).isEqualTo(RoadGrade.COBBLED);
        assertThat(RoadDressings.grade(VillageLevel.CITY)).isEqualTo(RoadGrade.AVENUE);
        assertThat(RoadDressings.grade(VillageLevel.CAPITAL)).isEqualTo(RoadGrade.AVENUE);
        assertThat(RoadDressings.palette(Landscape.DESERT, VillageLevel.CITY)).isEqualTo("sandstone_brick");
        assertThat(RoadDressings.palette(Landscape.TAIGA, VillageLevel.TOWN)).isEqualTo("spruce_stone");
    }

    @Test
    void the_columns_break_into_runs_where_they_stop_touching() {
        var columns = List.of(new RoadPoint(0, 0), new RoadPoint(1, 1), new RoadPoint(2, 1), new RoadPoint(5, 1),
                new RoadPoint(6, 2));

        assertThat(RoadDressings.runs(columns)).containsExactly(
                List.of(new RoadPoint(0, 0), new RoadPoint(1, 1), new RoadPoint(2, 1)),
                List.of(new RoadPoint(5, 1), new RoadPoint(6, 2)));
        assertThat(RoadDressings.runs(List.of())).isEmpty();
    }

    @Test
    void a_road_is_dressed_the_same_every_time_and_leaves_the_squares_alone() {
        var one = RoadDressings.road(EAST, 8, VillageLevel.TOWN, Landscape.PLAINS, land(100, 100), RoadDressings.Allowed.EVERYWHERE);
        var two = RoadDressings.road(EAST, 8, VillageLevel.TOWN, Landscape.PLAINS, land(100, 100), RoadDressings.Allowed.EVERYWHERE);

        assertThat(one).isEqualTo(two);
        assertThat(one.grade()).isEqualTo(RoadGrade.COBBLED);
        assertThat(one.palette()).isEqualTo("oak_stone");
        var paving = one.works(Role.PAVING);
        assertThat(paving).isNotEmpty().allMatch(work -> work.y() == GROUND && work.x() >= 8 && work.x() <= 52
                && Math.abs(work.z()) <= 1 && work.state().equals("minecraft:cobblestone")
                && work.kind() == Placement.Kind.SOLID && work.item().equals(Optional.of(ResourceId.parse("cobblestone"))));
        // The squares (8 round each end) are left but for the rounded ends; curbs on both sides, a lamp now and then, headroom cleared.
        assertThat(one.works(Role.MASONRY)).anyMatch(work -> work.z() == 2).anyMatch(work -> work.z() == -2);
        assertThat(one.works(Role.LANTERN)).isNotEmpty().allMatch(work -> work.kind() == Placement.Kind.DETAIL);
        assertThat(one.works(Role.CLEAR)).allMatch(work -> work.kind() == Placement.Kind.AIR && work.item().isEmpty());
        assertThat(one.water()).isEmpty();
        // Sorted from the bottom up.
        assertThat(one.works()).isSortedAccordingTo((a, b) -> a.y() != b.y() ? Integer.compare(a.y(), b.y())
                : a.z() != b.z() ? Integer.compare(a.z(), b.z()) : Integer.compare(a.x(), b.x()));
    }

    @Test
    void a_hamlets_track_costs_nothing_but_its_lamps() {
        var track = RoadDressings.road(EAST, 8, VillageLevel.HAMLET, Landscape.PLAINS, land(100, 100),
                RoadDressings.Allowed.EVERYWHERE);

        assertThat(track.grade()).isEqualTo(RoadGrade.TRACK);
        assertThat(track.works(Role.TRACK)).isNotEmpty().allMatch(work -> work.item().isEmpty()
                && work.state().equals("minecraft:dirt_path"));
        assertThat(track.works()).filteredOn(work -> work.kind().builds()).allMatch(work -> work.role() == Role.TRACK);
    }

    @Test
    void a_slope_is_laid_in_half_blocks() {
        // A hill: the land rises a block every column for four columns, then stays.
        RoadGround hill = (x, z) -> new RoadGround.Cell(GROUND + Math.clamp(x - 20, 0, 4), RoadGround.Ground.OPEN);

        var road = RoadDressings.road(EAST, 8, VillageLevel.TOWN, Landscape.PLAINS, hill, RoadDressings.Allowed.EVERYWHERE);

        var slabs = road.works(Role.MASONRY_SLAB).stream().filter(work -> work.z() == 0).toList();
        assertThat(slabs).isNotEmpty().allMatch(work -> work.state().equals("minecraft:stone_brick_slab"));
        // Up the hill along the middle of the way: never more than half a block from one column to the next.
        var surface = IntStream.rangeClosed(10, 50).map(x -> top(road, x)).toArray();
        for (int i = 1; i < surface.length; i++) {
            assertThat(Math.abs(surface[i] - surface[i - 1])).isLessThanOrEqualTo(1);
        }
        assertThat(road.works(Role.GROUND)).allMatch(work -> work.kind() == Placement.Kind.FILL);
    }

    /** The surface of the way at (x, 0), in half blocks. */
    private static int top(RoadDressings.Dressed road, int x) {
        var column = road.works().stream().filter(work -> work.x() == x && work.z() == 0 && work.kind().builds()).toList();
        var highest = column.stream().mapToInt(RoadDressings.Work::y).max().orElseThrow();
        boolean slab = column.stream().anyMatch(work -> work.y() == highest && work.role() == Role.MASONRY_SLAB);
        return 2 * highest + (slab ? 1 : 2);
    }

    @Test
    void water_is_reported_and_left_alone() {
        var road = RoadDressings.road(EAST, 8, VillageLevel.TOWN, Landscape.PLAINS, land(30, 33), RoadDressings.Allowed.EVERYWHERE);

        assertThat(road.water()).hasSize(1);
        var river = road.water().getFirst();
        assertThat(river.length()).isEqualTo(4);
        assertThat(river.columns()).allMatch(column -> column.ground() == RoadColumn.Ground.WATER && column.y() == GROUND - 1);
        assertThat(river.fromY()).isEqualTo(GROUND);
        assertThat(river.toY()).isEqualTo(GROUND);
        assertThat(road.works()).noneMatch(work -> work.x() >= 30 && work.x() <= 33 && work.z() == 0);
    }

    @Test
    void columns_not_allowed_are_left_out() {
        var road = RoadDressings.road(EAST, 8, VillageLevel.CITY, Landscape.PLAINS, land(100, 100), (x, z) -> x < 30);

        assertThat(road.works()).isNotEmpty().allMatch(work -> work.x() < 30);
        assertThat(road.grade()).isEqualTo(RoadGrade.AVENUE);
    }

    @Test
    void a_main_street_is_dressed_along_its_branches_without_doubling_a_block() {
        var trunk = IntStream.rangeClosed(0, 20).mapToObj(x -> new Position(x, GROUND, 0)).toList();
        var branch = IntStream.rangeClosed(0, 10).mapToObj(z -> new Position(10, GROUND, 10 - z)).toList();

        var street = RoadDressings.street(List.of(trunk, branch), VillageLevel.TOWN, Landscape.PLAINS, 7L,
                RoadDressings.Allowed.EVERYWHERE);

        assertThat(street.works()).extracting(work -> new Position(work.x(), work.y(), work.z())).doesNotHaveDuplicates();
        assertThat(street.works(Role.PAVING)).anyMatch(work -> work.x() == 10 && work.z() == 8);
        // Where the branch joins the trunk, the way wins over the trunk's curb.
        assertThat(street.works()).filteredOn(work -> work.x() == 10 && work.z() == 2 && work.y() == GROUND)
                .extracting(RoadDressings.Work::role).containsExactly(Role.PAVING);
        assertThat(RoadDressings.street(List.of(trunk, branch), VillageLevel.TOWN, Landscape.PLAINS, 7L,
                RoadDressings.Allowed.EVERYWHERE)).isEqualTo(street);
    }

    @Test
    void the_seed_is_the_roads_own() {
        assertThat(RoadDressings.seed(EAST)).isEqualTo(RoadDressings.seed(new Road(EAST.waypoints())));
        assertThat(RoadDressings.seed(EAST)).isNotEqualTo(RoadDressings.seed(new Road(List.of(new RoadPoint(0, 0),
                new RoadPoint(60, 1)))));
    }

    @Test
    void a_shaped_block_is_paid_with_what_it_is_cut_from() {
        assertThat(RoadDressings.standIns(ResourceId.parse("stone_brick_slab"))).contains(ResourceId.parse("stone_bricks"));
        assertThat(RoadDressings.standIns(ResourceId.parse("cobblestone_wall"))).contains(ResourceId.parse("cobblestone"));
        assertThat(RoadDressings.standIns(ResourceId.parse("oak_fence"))).contains(ResourceId.parse("oak_planks"));
        assertThat(RoadDressings.standIns(ResourceId.parse("lantern"))).containsExactly(ResourceId.parse("lantern"));

        var poor = new Stockpile();
        var rich = new Stockpile();
        rich.deposit(ResourceId.parse("stone_bricks"), 2);
        assertThat(RoadDressings.pay(ResourceId.parse("stone_brick_slab"), List.of(poor, rich))).isTrue();
        assertThat(rich.amount(ResourceId.parse("stone_bricks"))).isEqualTo(1);
        assertThat(RoadDressings.pay(ResourceId.parse("lantern"), List.of(poor, rich))).isFalse();
    }
}
