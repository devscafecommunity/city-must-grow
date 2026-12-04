package com.devscafe.citymustgrow.core.network;

import static com.devscafe.citymustgrow.core.network.NetworkFixture.BREAD;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.COBBLE;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.ECONOMY;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.SETTINGS;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.byId;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.needs;
import static com.devscafe.citymustgrow.core.network.NetworkFixture.village;
import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.network.RoadGround.Cell;
import com.devscafe.citymustgrow.core.network.RoadGround.Ground;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Phase 5: relations that fade and suffer, trade that feeds construction, and bridges. */
class RelationsAndBridgesTest {

    private static final Position WEST = new Position(0, 64, 0);
    private static final Position EAST = new Position(80, 64, 0);

    @Test
    void a_relation_fades_a_point_every_week_without_a_caravan() {
        var a = village(1, 0, 4, Map.of());
        var b = village(2, 100, 4, Map.of());
        var network = new VillageNetwork();
        var link = Link.between(a.id(), b.id());
        network.restoreAffinity(link, 5);
        var day = new NetworkDay(needs(), SETTINGS);

        for (long d = 0; d <= 2L * SETTINGS.affinityDecayDays(); d++) {
            day.run(network, byId(List.of(a, b)), d);
        }

        assertThat(network.affinity(link)).isEqualTo(3);
    }

    @Test
    void a_robbed_caravan_loses_half_its_goods_and_hurts_the_relation() {
        var a = village(1, 0, 4, Map.of());
        var b = village(2, 100, 4, Map.of());
        var network = new VillageNetwork();
        var link = Link.between(a.id(), b.id());
        network.restoreAffinity(link, 10);
        var caravan = Caravan.of(a.id(), b.id(), Map.of(BREAD, 9L, COBBLE, 1L), 0, 1);
        network.dispatch(caravan);

        var lost = new NetworkDay(needs(), SETTINGS).rob(network, byId(List.of(a, b)), caravan);

        assertThat(network.caravans()).isEmpty();
        assertThat(lost).containsEntry(BREAD, 5L).containsEntry(COBBLE, 1L);
        assertThat(b.stockpile().amount(BREAD)).isEqualTo(4);
        assertThat(b.stockpile().amount(COBBLE)).isZero();
        assertThat(network.affinity(link)).isEqualTo(10 - SETTINGS.caravanLossAffinity());
    }

    @Test
    void a_village_asks_for_and_keeps_what_its_next_building_lacks() {
        var builder = village(1, 0, 4, Map.of(COBBLE, 20L));
        var quarry = village(2, 100, 4, Map.of(COBBLE, 200L));
        TradeNeeds works = TradeNeeds.of(ECONOMY, SETTINGS,
                (village, material) -> village.id().equals(builder.id()) && material.equals(COBBLE) ? 72L : 0L);

        assertThat(works.materialShortfall(builder, COBBLE, Map.of())).isEqualTo(72 - 20);
        assertThat(needs().materialShortfall(builder, COBBLE, Map.of())).isEqualTo(SETTINGS.materialWant() - 20);
        assertThat(works.materialSurplus(quarry, COBBLE)).isEqualTo(200 - SETTINGS.materialKeep());
        var rich = village(3, 0, 4, Map.of(COBBLE, 100L));
        TradeNeeds richWorks = TradeNeeds.of(ECONOMY, SETTINGS, (village, material) -> material.equals(COBBLE) ? 90L : 0L);
        assertThat(richWorks.materialSurplus(rich, COBBLE)).isEqualTo(10);
    }

    @Test
    void a_road_bridges_a_river_but_never_a_lake_or_lava() {
        var planner = new RoadPlanner(RoadPlanner.Settings.defaults());
        // A river 6 wide across the whole map: no way round, so the road bridges it.
        RoadGround river = (x, z) -> x >= 37 && x <= 42 ? new Cell(63, Ground.WATER) : new Cell(64, Ground.OPEN);
        RoadGround lake = (x, z) -> x >= 30 && x <= 50 ? new Cell(63, Ground.WATER) : new Cell(64, Ground.OPEN);
        RoadGround lava = (x, z) -> x >= 39 && x <= 40 ? new Cell(63, Ground.LAVA) : new Cell(64, Ground.OPEN);

        var bridged = planner.plan(WEST, EAST, river).orElseThrow();

        assertThat(bridged.columns()).anyMatch(point -> river.cell(point.x(), point.z()).ground() == Ground.WATER);
        assertThat(planner.plan(WEST, EAST, lake)).isEmpty();
        assertThat(planner.plan(WEST, EAST, lava)).isEmpty();
        assertThat(new RoadPlanner(new RoadPlanner.Settings(4, 1, 5, 20_000)).plan(WEST, EAST, river)).isEmpty();
    }

    @Test
    void a_bridge_is_dearer_than_a_short_detour() {
        var planner = new RoadPlanner(RoadPlanner.Settings.defaults());
        RoadGround pond = (x, z) -> x >= 38 && x <= 41 && z >= -6 && z <= 6
                ? new Cell(63, Ground.WATER) : new Cell(64, Ground.OPEN);

        var road = planner.plan(WEST, EAST, pond).orElseThrow();

        assertThat(road.columns()).noneMatch(point -> pond.cell(point.x(), point.z()).ground() == Ground.WATER);
    }
}
