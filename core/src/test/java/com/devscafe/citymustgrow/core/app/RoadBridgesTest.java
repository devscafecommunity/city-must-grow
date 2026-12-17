package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.network.Road;
import com.devscafe.citymustgrow.core.network.RoadGround;
import com.devscafe.citymustgrow.core.network.RoadPlanner;
import com.devscafe.citymustgrow.core.network.RoadPoint;
import com.devscafe.citymustgrow.core.structure.BridgeGenerator;
import com.devscafe.citymustgrow.core.structure.Role;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import java.util.List;
import org.junit.jupiter.api.Test;

class RoadBridgesTest {

    private static final int BANK = 64;
    private static final int SURFACE = BANK - 1;
    private static final int BED = 58;
    private static final int MAX_BRIDGE = RoadPlanner.Settings.defaults().maxBridge();
    /** A road east along z = 0, and one south along x = 0. */
    private static final Road EAST = new Road(List.of(new RoadPoint(0, 0), new RoadPoint(60, 0)));
    private static final Road SOUTH = new Road(List.of(new RoadPoint(0, 0), new RoadPoint(0, 60)));
    private static final RoadBridges.Bed DEEP = (x, z) -> BED;

    /** Land at {@link #BANK}, a river from {@code from} to {@code to} (along x, or along z) running the other way. */
    private static RoadGround river(int from, int to, boolean alongX) {
        return (x, z) -> {
            int at = alongX ? x : z;
            return at >= from && at <= to ? new RoadGround.Cell(SURFACE, RoadGround.Ground.WATER)
                    : new RoadGround.Cell(BANK, RoadGround.Ground.OPEN);
        };
    }

    private static RoadBridges.Bridged bridged(Road road, int level, RoadGround ground) {
        var dressed = RoadDressings.road(road, 8, level, Landscape.PLAINS, ground, RoadDressings.Allowed.EVERYWHERE);
        return RoadBridges.bridged(dressed, level, Landscape.PLAINS, RoadDressings.seed(road), MAX_BRIDGE, ground, DEEP);
    }

    @Test
    void the_grade_follows_the_villages_level() {
        assertThat(RoadBridges.grade(VillageLevel.HAMLET)).isEqualTo(BridgeGenerator.TIMBER);
        assertThat(RoadBridges.grade(VillageLevel.TOWN)).isEqualTo(BridgeGenerator.STONE);
        assertThat(RoadBridges.grade(VillageLevel.CITY)).isEqualTo(BridgeGenerator.GRAND);
    }

    @Test
    void a_river_on_the_road_gets_a_bridge_across_it_set_on_the_water() {
        var road = bridged(EAST, VillageLevel.TOWN, river(30, 33, true));

        assertThat(road.bridges()).hasSize(1);
        assertThat(road.dressed().water()).isEmpty();
        var bridge = road.bridges().getFirst();
        assertThat(bridge.recipe().floors()).isEqualTo(BridgeGenerator.STONE);
        assertThat(bridge.recipe().palette()).isEqualTo("oak_stone");
        assertThat(bridge.alongZ()).isFalse();
        // The span is the river and an abutment on each bank, the river in the middle.
        int abutment = (bridge.sizeX() - 4) / 2;
        assertThat(bridge.sizeX()).isEqualTo(bridge.recipe().width());
        assertThat(bridge.x()).isEqualTo(30 - abutment);
        assertThat(bridge.x() + bridge.sizeX() - 1).isEqualTo(33 + abutment);
        assertThat(bridge.sizeZ()).isEqualTo(5);
        assertThat(bridge.z()).isEqualTo(-2);
        // The generator's water (y 1 and 2) is the river's: its bed two under the surface.
        assertThat(bridge.y()).isEqualTo(SURFACE - BridgeGenerator.WATER);
        // The road's own works give way under the bridge, and the road goes on either side of it.
        assertThat(road.dressed().works()).filteredOn(work -> bridge.covers(work.x(), work.z()))
                .allMatch(work -> bridge.works().contains(work));
        assertThat(road.dressed().works(Role.PAVING)).anyMatch(work -> work.x() < bridge.x())
                .anyMatch(work -> work.x() > bridge.x() + bridge.sizeX());
        assertThat(bridged(EAST, VillageLevel.TOWN, river(30, 33, true))).isEqualTo(road);
    }

    @Test
    void the_river_is_left_to_flow() {
        // A trestle over a river of seven: its bents stand in the water, and nothing else touches it.
        for (int end : new int[] {33, 36}) {
            var bridge = bridged(EAST, end == 33 ? VillageLevel.TOWN : VillageLevel.HAMLET, river(30, end, true)).bridges().getFirst();
            assertThat(bridge.works()).filteredOn(work -> work.x() >= 30 && work.x() <= end && work.y() <= SURFACE
                            && work.y() >= bridge.y())
                    .noneMatch(work -> work.kind() == Placement.Kind.AIR || work.kind() == Placement.Kind.FILL)
                    .noneMatch(work -> work.state().contains("water"));
        }
        var trestle = bridged(EAST, VillageLevel.HAMLET, river(30, 36, true)).bridges().getFirst();
        assertThat(trestle.recipe().floors()).isEqualTo(BridgeGenerator.TIMBER);
        assertThat(trestle.works(Role.POST)).anyMatch(work -> work.x() > 30 && work.x() < 36 && work.y() <= SURFACE);
    }

    @Test
    void piers_are_carried_down_to_the_real_bed() {
        var bridge = bridged(EAST, VillageLevel.TOWN, river(30, 33, true)).bridges().getFirst();

        var feet = bridge.works().stream().filter(work -> work.y() == bridge.y() && work.kind().builds()).toList();
        var foundations = bridge.works().stream().filter(work -> work.y() < bridge.y()).toList();
        assertThat(feet).isNotEmpty();
        assertThat(foundations).isNotEmpty().allMatch(work -> work.y() > BED && work.kind() == Placement.Kind.SOLID);
        for (var foot : feet) {
            for (int y = BED + 1; y < bridge.y(); y++) {
                int depth = y;
                assertThat(foundations).anyMatch(work -> work.x() == foot.x() && work.z() == foot.z() && work.y() == depth
                        && work.state().equals(foot.state()));
            }
        }
        // On a bed as high as the generator's, nothing is carried down.
        var shallow = RoadBridges.bridged(RoadDressings.road(EAST, 8, VillageLevel.TOWN, Landscape.PLAINS, river(30, 33, true),
                        RoadDressings.Allowed.EVERYWHERE), VillageLevel.TOWN, Landscape.PLAINS, 1L, MAX_BRIDGE, river(30, 33, true),
                (x, z) -> SURFACE - BridgeGenerator.WATER - 1).bridges().getFirst();
        assertThat(shallow.works()).noneMatch(work -> work.y() < shallow.y());
    }

    @Test
    void the_banks_are_made_up_under_the_approaches() {
        var bridge = bridged(EAST, VillageLevel.TOWN, river(30, 33, true)).bridges().getFirst();

        assertThat(bridge.works()).filteredOn(work -> work.role() == Role.GROUND)
                .isNotEmpty()
                .allMatch(work -> work.kind() == Placement.Kind.FILL && (work.x() < 30 || work.x() > 33))
                .anyMatch(work -> work.y() > bridge.y());
    }

    @Test
    void a_road_along_z_turns_its_bridge() {
        var road = bridged(SOUTH, VillageLevel.HAMLET, river(30, 32, false));

        assertThat(road.bridges()).hasSize(1);
        var bridge = road.bridges().getFirst();
        assertThat(bridge.alongZ()).isTrue();
        assertThat(bridge.recipe().floors()).isEqualTo(BridgeGenerator.TIMBER);
        assertThat(bridge.sizeZ()).isEqualTo(bridge.recipe().width());
        assertThat(bridge.sizeX()).isEqualTo(5);
        assertThat(bridge.x()).isEqualTo(-2);
        // Its deck runs along z, across the river, as broad as the bridge.
        assertThat(bridge.works(Role.DECK)).isNotEmpty().allMatch(work -> Math.abs(work.x()) <= 2)
                .anyMatch(work -> work.z() < 30).anyMatch(work -> work.z() > 32);
    }

    @Test
    void a_grand_bridge_that_cannot_span_the_river_gives_way_to_a_stone_one() {
        var road = bridged(EAST, VillageLevel.CITY, river(30, 33, true));

        assertThat(road.bridges()).hasSize(1);
        assertThat(road.bridges().getFirst().recipe().floors()).isEqualTo(BridgeGenerator.STONE);
        assertThat(road.bridges().getFirst().recipe().palette()).isEqualTo("oak_brick");
    }

    @Test
    void a_river_wider_than_the_planner_bridges_is_left_as_it_was() {
        var ground = river(30, 30 + MAX_BRIDGE, true);
        var road = bridged(EAST, VillageLevel.TOWN, ground);

        assertThat(road.bridges()).isEmpty();
        assertThat(road.dressed().water()).hasSize(1);
    }

    @Test
    void no_bridge_lands_on_a_bank_not_surveyed() {
        RoadGround ground = (x, z) -> x == 29 ? new RoadGround.Cell(0, RoadGround.Ground.UNKNOWN) : river(30, 33, true).cell(x, z);
        var road = bridged(EAST, VillageLevel.TOWN, ground);

        assertThat(road.bridges()).isEmpty();
        assertThat(road.dressed().water()).hasSize(1);
    }

    @Test
    void no_bridge_is_built_over_a_lot() {
        var ground = river(30, 33, true);
        var dressed = RoadDressings.road(EAST, 8, VillageLevel.TOWN, Landscape.PLAINS, ground, RoadDressings.Allowed.EVERYWHERE);
        var road = RoadBridges.bridged(dressed, VillageLevel.TOWN, Landscape.PLAINS, 1L, MAX_BRIDGE, ground, DEEP,
                (x, z) -> !(x == 27 && z == 2));

        assertThat(road.bridges()).isEmpty();
        assertThat(road.dressed()).isEqualTo(dressed);
    }

    @Test
    void the_abutment_is_read_off_the_plan() {
        var timber = Structures.generate(new StructureRecipe(BridgeGenerator.TYPE, BridgeGenerator.VERSION, 12, 5,
                BridgeGenerator.TIMBER, 0, "oak", 1L));
        assertThat(timber).isInstanceOfSatisfying(com.devscafe.citymustgrow.core.structure.Outcome.Built.class,
                built -> assertThat(RoadBridges.abutment(built.plan().grid())).isEqualTo(4));
    }
}
