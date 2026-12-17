package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.building.Blueprint;
import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.core.economy.ItemGroups;
import com.devscafe.citymustgrow.core.economy.MaterialCosts;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.planning.Terrain;
import com.devscafe.citymustgrow.core.port.InMemoryVillageRepository;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ConstructionServiceTest {

    private static final ResourceId PLANKS = ResourceId.parse("oak_planks");
    private static final ResourceId OAK_LOG = ResourceId.parse("oak_log");
    private static final Blueprint SHED = new Blueprint(ResourceId.parse("citymustgrow:shed"), 3, 1, 3,
            List.of(new Placement(0, 0, 0, 0, Placement.Kind.SOLID), new Placement(1, 0, 0, 0, Placement.Kind.SOLID),
                    new Placement(2, 0, 0, 0, Placement.Kind.SOLID), new Placement(0, 0, 1, 0, Placement.Kind.SOLID)),
            Map.of(0, PLANKS), Facing.WEST);
    private static final MaterialCosts COSTS = new MaterialCosts(Map.of(PLANKS, Map.of(MaterialKey.parse("#minecraft:logs"), 0.25)));
    private static final ItemGroups GROUPS = (group, item) -> item.path().endsWith("_log");
    private static final Terrain FLAT = (x, z) -> new Terrain.Column(63, Terrain.Surface.BUILDABLE);
    private static final Terrain LAKE = (x, z) -> new Terrain.Column(62, Terrain.Surface.WATER);

    private final InMemoryVillageRepository repository = new InMemoryVillageRepository();
    private final ConstructionService service = new ConstructionService(repository,
            new LotPlanner(LotPlanner.Settings.defaults()), COSTS, GROUPS);
    private final Village village = Village.found(new VillageId(new UUID(0, 9)),
            VillageSite.at(new Position(0, 64, 0), Landscape.PLAINS), "Obras", 1L, 0L);

    @Test
    void starting_reserves_a_lot_pays_the_materials_and_records_the_construction() {
        village.stockpile().deposit(OAK_LOG, 3);

        var outcome = service.start(village, SHED, FLAT);

        assertThat(outcome).isEqualTo(Outcome.STARTED);
        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(2); // 4 planks = 1 log
        assertThat(village.plan().lots()).hasSize(1);
        assertThat(village.construction()).hasValueSatisfying(c -> {
            assertThat(c.lot()).isEqualTo(village.plan().lots().getFirst());
            assertThat(c.blueprint()).isEqualTo(SHED.id());
        });
        assertThat(repository.find(village.id())).containsSame(village);
    }

    @Test
    void one_construction_at_a_time() {
        village.stockpile().deposit(OAK_LOG, 3);
        service.start(village, SHED, FLAT);

        assertThat(service.start(village, SHED, FLAT)).isEqualTo(Outcome.BUSY);
        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(2);
    }

    @Test
    void every_builder_s_table_of_a_standing_builder_s_workshop_is_one_more_work_at_a_time() {
        village.stockpile().deposit(OAK_LOG, 10);
        // A builder's workshop of the second grade: two tables, three works at once.
        village.plan().add(new Lot(ResourceId.parse("citymustgrow:builders_workshop_2"), new Position(200, 64, 200), 10, 13));
        assertThat(BuilderSlots.tables(village)).isEqualTo(2);
        assertThat(BuilderSlots.capacity(village)).isEqualTo(3);

        assertThat(service.start(village, SHED, FLAT)).isEqualTo(Outcome.STARTED);
        assertThat(service.start(village, SHED, FLAT)).isEqualTo(Outcome.STARTED);
        assertThat(service.start(village, SHED, FLAT)).isEqualTo(Outcome.STARTED);
        assertThat(service.start(village, SHED, FLAT)).isEqualTo(Outcome.BUSY);
        assertThat(village.constructions()).hasSize(3);
        // Each on a lot of its own, none of them standing yet; the oldest is the village's work.
        assertThat(village.constructions()).extracting(Construction::lot).doesNotHaveDuplicates()
                .allMatch(village::isUnderway);
        assertThat(village.construction()).contains(village.constructions().getFirst());
        assertThat(village.latest()).contains(village.constructions().getLast());

        // The one finished is the one in focus; the others go on.
        var second = village.constructions().get(1);
        village.focus(second);
        service.finish(village);
        assertThat(village.constructions()).hasSize(2).doesNotContain(second);
        assertThat(village.isUnderway(second.lot())).isFalse();
        assertThat(service.start(village, SHED, FLAT)).isEqualTo(Outcome.STARTED);
    }

    @Test
    void a_workshop_still_going_up_adds_no_work_and_nothing_goes_up_beside_a_repair() {
        village.stockpile().deposit(OAK_LOG, 10);
        var workshop = new Lot(ResourceId.parse("citymustgrow:builders_workshop"), new Position(200, 64, 200), 10, 13);
        village.plan().add(workshop);
        village.startConstruction(new Construction(workshop, ResourceId.parse("citymustgrow:builders_workshop"), 0));
        assertThat(BuilderSlots.capacity(village)).isEqualTo(1);
        assertThat(service.start(village, SHED, FLAT)).isEqualTo(Outcome.BUSY);

        village.finishConstruction();
        var house = new Lot(ResourceId.parse("citymustgrow:house"), new Position(-200, 64, -200), 7, 7);
        village.plan().add(house);
        village.startConstruction(Construction.repair(house, ResourceId.parse("citymustgrow:house"), 0));
        assertThat(BuilderSlots.capacity(village)).isEqualTo(2);
        assertThat(service.start(village, SHED, FLAT)).isEqualTo(Outcome.BUSY);
    }

    @Test
    void without_materials_nothing_is_reserved_or_paid() {
        assertThat(service.start(village, SHED, FLAT)).isEqualTo(Outcome.CANNOT_AFFORD);
        assertThat(village.plan().lots()).isEmpty();
        assertThat(village.construction()).isEmpty();
    }

    @Test
    void without_land_nothing_is_paid() {
        village.stockpile().deposit(OAK_LOG, 3);

        assertThat(service.start(village, SHED, LAKE)).isEqualTo(Outcome.NO_ROOM);
        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(3);
        assertThat(village.construction()).isEmpty();
    }

    @Test
    void a_village_granted_a_buildings_cost_can_start_it() {
        var given = service.grant(village, SHED, tag -> java.util.Optional.of(OAK_LOG));

        assertThat(given).containsExactly(Map.entry(OAK_LOG, 1L));
        assertThat(service.start(village, SHED, FLAT)).isEqualTo(Outcome.STARTED);
        assertThat(village.stockpile().amount(OAK_LOG)).isZero();
    }

    @Test
    void a_grant_by_tag_is_of_the_wood_the_village_holds() {
        var spruce = ResourceId.parse("spruce_log");
        village.stockpile().deposit(spruce, 2);

        var given = service.grant(village, SHED, tag -> java.util.Optional.of(OAK_LOG));

        assertThat(given).containsExactly(Map.entry(spruce, 1L));
        assertThat(village.stockpile().amount(spruce)).isEqualTo(3);
        assertThat(service.grant(village, SHED, tag -> java.util.Optional.empty())).containsExactly(Map.entry(spruce, 1L));
    }

    @Test
    void a_grant_with_no_member_for_its_tag_gives_nothing() {
        assertThat(service.grant(village, SHED, tag -> java.util.Optional.empty())).isEmpty();
        assertThat(village.stockpile().snapshot()).isEmpty();
    }

    private Lot builtShed() {
        village.stockpile().deposit(OAK_LOG, 1);
        service.start(village, SHED, FLAT);
        var lot = village.construction().orElseThrow().lot();
        service.finish(village);
        return lot;
    }

    @Test
    void a_repair_pays_only_for_what_is_missing_and_the_building_stays_built() {
        var lot = builtShed();
        village.stockpile().deposit(OAK_LOG, 5);
        var missing = List.of(SHED.placements().getFirst());

        assertThat(ConstructionService.repairBill(SHED, missing)).containsExactlyEntriesOf(Map.of(PLANKS, 1L));
        assertThat(service.repair(village, lot, SHED, 0, missing)).isEqualTo(Outcome.STARTED);

        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(4);
        assertThat(village.construction()).hasValueSatisfying(work -> {
            assertThat(work.repair()).isTrue();
            assertThat(work.lot()).isEqualTo(lot);
        });
        assertThat(village.underway()).isEmpty();
        assertThat(village.plan().lots()).containsExactly(lot);
        assertThat(Village.restore(village.snapshot()).construction()).hasValueSatisfying(work ->
                assertThat(work.repair()).isTrue());
    }

    @Test
    void a_repair_needs_the_materials_and_a_lot_of_the_village() {
        var lot = builtShed();
        var missing = List.of(SHED.placements().getFirst());

        assertThat(service.repair(village, lot, SHED, 0, missing)).isEqualTo(Outcome.CANNOT_AFFORD);
        village.stockpile().deposit(OAK_LOG, 5);
        var elsewhere = new Lot(SHED.id(), new Position(500, 64, 500), 3, 3);
        assertThat(service.repair(village, elsewhere, SHED, 0, missing)).isEqualTo(Outcome.NO_ROOM);
        assertThat(village.construction()).isEmpty();
        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(5);
    }

    @Test
    void an_abandoned_repair_keeps_the_building_and_refunds_nothing() {
        var lot = builtShed();
        village.stockpile().deposit(OAK_LOG, 5);
        service.repair(village, lot, SHED, 0, List.of(SHED.placements().getFirst()));

        assertThat(service.abandon(village, SHED)).isEmpty();

        assertThat(village.construction()).isEmpty();
        assertThat(village.plan().lots()).containsExactly(lot);
        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(4);
    }

    @Test
    void finishing_clears_the_construction_and_keeps_the_lot() {
        village.stockpile().deposit(OAK_LOG, 3);
        service.start(village, SHED, FLAT);

        service.finish(village);

        assertThat(village.construction()).isEmpty();
        assertThat(village.plan().lots()).hasSize(1);
    }

    @Test
    void the_lot_records_the_kind_of_building() {
        village.stockpile().deposit(OAK_LOG, 3);
        var house = ResourceId.parse("citymustgrow:house");

        service.start(village, house, SHED, FLAT);

        assertThat(village.plan().lots()).singleElement().extracting(lot -> lot.building()).isEqualTo(house);
        assertThat(village.construction().orElseThrow().blueprint()).isEqualTo(SHED.id());
    }

    @Test
    void a_building_takes_over_the_plot_set_aside_for_it_even_on_land_it_could_not_plan() {
        village.stockpile().deposit(OAK_LOG, 3);
        var hall = ResourceId.parse("citymustgrow:town_hall");
        var plot = new Lot(Plots.of(hall), new Position(10, 64, 10), 5, 5);
        village.plan().add(plot);

        Terrain onlyThePlot = (x, z) -> x >= 10 && x < 15 && z >= 10 && z < 15
                ? new Terrain.Column(63, Terrain.Surface.BUILDABLE)
                : new Terrain.Column(63, Terrain.Surface.BLOCKED); // built over, but walkable

        assertThat(service.start(village, hall, SHED, onlyThePlot)).isEqualTo(Outcome.STARTED);

        assertThat(village.plan().lots()).singleElement().satisfies(lot -> {
            assertThat(lot.building()).isEqualTo(hall);
            assertThat(lot.origin()).isEqualTo(new Position(11, 64, 11));
            assertThat(lot.width()).isEqualTo(3);
        });
        assertThat(Plots.plotFor(village.plan(), hall)).isEmpty();
    }

    @Test
    void a_plot_too_small_is_left_alone() {
        village.stockpile().deposit(OAK_LOG, 3);
        var hall = ResourceId.parse("citymustgrow:town_hall");
        var plot = new Lot(Plots.of(hall), new Position(20, 64, 20), 2, 2);
        village.plan().add(plot);

        assertThat(service.start(village, hall, SHED, FLAT)).isEqualTo(Outcome.STARTED);

        assertThat(village.plan().lots()).contains(plot).hasSize(2);
        assertThat(Plots.isPlot(plot)).isTrue();
    }

    @Test
    void relocating_moves_the_center_and_keeps_the_landscape() {
        village.relocate(new Position(7, 65, -3));

        assertThat(village.site()).isEqualTo(VillageSite.at(new Position(7, 65, -3), Landscape.PLAINS));
    }

    private static final Blueprint BARN = new Blueprint(ResourceId.parse("citymustgrow:barn"), 4, 1, 2,
            java.util.stream.IntStream.range(0, 8).mapToObj(i -> new Placement(i % 4, 0, i / 4, 0, Placement.Kind.SOLID)).toList(),
            Map.of(0, PLANKS), Facing.WEST);

    @Test
    void an_abandoned_work_frees_its_lot_and_refunds_what_was_not_built_in() {
        village.stockpile().deposit(OAK_LOG, 4);
        service.start(village, BARN, FLAT); // 8 planks = 2 logs
        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(2);
        for (int i = 0; i < 4; i++) {
            village.construction().orElseThrow().advance();
        }

        var refund = service.abandon(village, BARN);

        assertThat(refund).containsExactly(Map.entry(OAK_LOG, 1L));
        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(3);
        assertThat(village.construction()).isEmpty();
        assertThat(village.plan().lots()).isEmpty();
    }

    @Test
    void abandoning_without_a_work_does_nothing() {
        assertThat(service.abandon(village, BARN)).isEmpty();
    }

    @Test
    void a_work_that_has_not_moved_is_abandoned_after_the_stalled_time() {
        village.stockpile().deposit(OAK_LOG, 4);
        service.start(village, BARN, FLAT);
        var watch = new ConstructionWatch(1_000);

        assertThat(watch.abandoned(village, 0)).isFalse();
        assertThat(watch.abandoned(village, 999)).isFalse();
        village.construction().orElseThrow().advance();
        assertThat(watch.abandoned(village, 1_500)).isFalse(); // it moved: the clock restarts
        assertThat(watch.abandoned(village, 2_499)).isFalse();
        assertThat(watch.abandoned(village, 2_500)).isTrue();
    }

    @Test
    void no_work_is_never_abandoned() {
        assertThat(new ConstructionWatch(10).abandoned(village, 1_000_000)).isFalse();
    }

    @Test
    void a_plot_the_world_has_spoiled_is_given_up_and_the_building_is_planned_afresh() {
        var hall = ResourceId.parse("citymustgrow:town_hall");
        village.stockpile().deposit(OAK_LOG, 3);
        var plot = new Lot(Plots.of(hall), new Position(10, 64, 10), 3, 3);
        village.plan().add(plot);
        Terrain built = (x, z) -> x >= 10 && x < 13 && z >= 10 && z < 13
                ? new Terrain.Column(63, Terrain.Surface.BLOCKED) // someone built on the plot
                : new Terrain.Column(63, Terrain.Surface.BUILDABLE);

        var outcome = service.start(village, hall, SHED, built);

        assertThat(outcome).isEqualTo(Outcome.STARTED);
        assertThat(village.plan().lots()).doesNotContain(plot);
        var origin = village.construction().orElseThrow().lot().origin();
        assertThat(origin.x() >= 8 && origin.x() <= 12 && origin.z() >= 8 && origin.z() <= 12).isFalse();
    }

    @Test
    void a_lot_only_fits_over_natural_flat_ground() {
        var planner = new LotPlanner(LotPlanner.Settings.defaults());
        var lot = new Lot(ResourceId.parse("citymustgrow:house"), new Position(0, 64, 0), 3, 3);
        Terrain bumpy = (x, z) -> new Terrain.Column(x == 1 ? 70 : 63, Terrain.Surface.BUILDABLE);

        assertThat(planner.stillFits(lot, FLAT)).isTrue();
        assertThat(planner.stillFits(lot, LAKE)).isFalse();
        assertThat(planner.stillFits(lot, bumpy)).isFalse();
    }

    @Test
    void the_foundation_a_sloping_lot_needs_is_paid_in_stone_with_the_rest() {
        var hall = ResourceId.parse("citymustgrow:town_hall");
        var stone = ResourceId.parse("cobblestone");
        village.stockpile().deposit(OAK_LOG, 3);
        var plot = new Lot(Plots.of(hall), new Position(10, 63, 10), 3, 3);
        village.plan().add(plot);
        // The plot's west column dips two blocks: one layer of foundation under each of its three blocks.
        Terrain slope = (x, z) -> new Terrain.Column(x == 10 && z >= 10 && z < 13 ? 61 : 63, Terrain.Surface.BUILDABLE);

        assertThat(service.start(village, hall, SHED, slope)).isEqualTo(Outcome.CANNOT_AFFORD);
        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(3);
        assertThat(village.construction()).isEmpty();

        village.stockpile().deposit(stone, 5);
        assertThat(service.start(village, hall, SHED, slope)).isEqualTo(Outcome.STARTED);
        assertThat(village.stockpile().amount(stone)).isEqualTo(2);
        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(2);
        assertThat(village.construction().orElseThrow().lot().origin()).isEqualTo(new Position(10, 63, 10));
    }

    private Lot built(Blueprint blueprint) {
        assertThat(service.start(village, blueprint, FLAT)).isEqualTo(Outcome.STARTED);
        var lot = village.construction().orElseThrow().lot();
        service.finish(village);
        return lot;
    }

    @Test
    void improving_pays_the_difference_and_the_new_lot_takes_the_old_ones_place() {
        village.stockpile().deposit(OAK_LOG, 3);
        var shed = built(SHED);
        var other = built(SHED);

        var outcome = service.upgrade(village, shed, SHED, 2, BARN.id(), BARN, FLAT);

        assertThat(outcome).isEqualTo(Outcome.STARTED);
        assertThat(village.stockpile().amount(OAK_LOG)).isZero(); // 8 planks less the 4 that come out: 1 log
        var lot = village.plan().lots().getFirst();
        assertThat(lot.building()).isEqualTo(BARN.id());
        assertThat(lot.origin().y()).isEqualTo(shed.origin().y());
        assertThat(lot.overlaps(shed, 0)).isTrue();
        assertThat(village.plan().lots()).containsExactly(lot, other);
        assertThat(village.construction()).hasValueSatisfying(work -> {
            assertThat(work.lot()).isEqualTo(lot);
            assertThat(work.blueprint()).isEqualTo(BARN.id());
            assertThat(work.repair()).isFalse();
            assertThat(work.replaces()).contains(new com.devscafe.citymustgrow.core.village.Construction.Replaced(shed, SHED.id(), 2));
        });
        assertThat(village.standing(BARN.id())).isZero(); // going up: not standing yet
    }

    @Test
    void an_improvement_needs_the_difference_room_and_idle_builders() {
        village.stockpile().deposit(OAK_LOG, 1);
        var shed = built(SHED);

        assertThat(service.upgrade(village, shed, SHED, 0, BARN.id(), BARN, FLAT)).isEqualTo(Outcome.CANNOT_AFFORD);
        village.stockpile().deposit(OAK_LOG, 3);
        assertThat(service.upgrade(village, shed, SHED, 0, BARN.id(), BARN, LAKE)).isEqualTo(Outcome.NO_ROOM);
        var gone = new Lot(SHED.id(), new Position(90, 63, 90), 3, 3);
        assertThat(service.upgrade(village, gone, SHED, 0, BARN.id(), BARN, FLAT)).isEqualTo(Outcome.NO_ROOM);
        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(3);
        assertThat(village.plan().lots()).containsExactly(shed);

        service.start(village, SHED, FLAT);
        assertThat(service.upgrade(village, shed, SHED, 0, BARN.id(), BARN, FLAT)).isEqualTo(Outcome.BUSY);
    }

    @Test
    void what_comes_out_of_the_old_building_is_never_owed_back() {
        assertThat(service.upgradeCost(BARN, SHED)).containsExactly(Map.entry(MaterialKey.parse("#minecraft:logs"), 1L));
        assertThat(service.upgradeCost(SHED, BARN)).isEmpty();
    }

    @Test
    void an_improvement_given_up_keeps_the_lot() {
        village.stockpile().deposit(OAK_LOG, 2);
        var shed = built(SHED);
        service.upgrade(village, shed, SHED, 0, BARN.id(), BARN, FLAT);

        assertThat(service.abandon(village, BARN)).isEmpty();

        assertThat(village.construction()).isEmpty();
        assertThat(village.plan().lots()).singleElement().satisfies(lot -> assertThat(lot.building()).isEqualTo(BARN.id()));
    }

    private static final ResourceId BED = ResourceId.parse("red_bed");
    /** Four planks of floor and a bed, head and foot. */
    private static final Blueprint COTTAGE = new Blueprint(ResourceId.parse("citymustgrow:cottage"), 3, 2, 3,
            List.of(new Placement(0, 0, 0, 0, Placement.Kind.SOLID), new Placement(1, 0, 0, 0, Placement.Kind.SOLID),
                    new Placement(2, 0, 0, 0, Placement.Kind.SOLID), new Placement(0, 0, 1, 0, Placement.Kind.SOLID),
                    new Placement(1, 1, 1, 1, Placement.Kind.DETAIL), new Placement(1, 1, 2, 1, Placement.Kind.DETAIL)),
            Map.of(0, PLANKS, 1, BED), Facing.WEST);
    private static final Blueprint HALL = new Blueprint(ResourceId.parse("citymustgrow:hall"), 8, 1, 3,
            java.util.stream.IntStream.range(0, 24).mapToObj(i -> new Placement(i % 8, 0, i / 8, 0, Placement.Kind.SOLID)).toList(),
            Map.of(0, PLANKS), Facing.WEST);
    private static final Blueprint FRAME = new Blueprint(ResourceId.parse("citymustgrow:frame"), 8, 1, 3,
            List.of(new Placement(0, 0, 0, 0, Placement.Kind.SOLID), new Placement(7, 0, 0, 0, Placement.Kind.SOLID),
                    new Placement(0, 0, 2, 0, Placement.Kind.SOLID), new Placement(7, 0, 2, 0, Placement.Kind.SOLID)),
            Map.of(0, PLANKS), Facing.WEST);
    /** Free ground only between x 20 and 27, z 20 to 22: two sheds side by side and the path between them. */
    private static final Terrain STRIP = (x, z) -> new Terrain.Column(63,
            x >= 20 && x <= 27 && z >= 20 && z <= 22 ? Terrain.Surface.BUILDABLE : Terrain.Surface.BLOCKED);

    private Lot standing(Blueprint blueprint, int x) {
        var lot = new Lot(blueprint.id(), new Position(x, 63, 20), 3, 3);
        village.plan().add(lot);
        return lot;
    }

    @Test
    void two_small_lots_are_joined_into_a_large_one_and_the_neighbours_material_goes_into_it() {
        var shed = standing(SHED, 20);
        var neighbour = standing(SHED, 25);
        village.stockpile().deposit(OAK_LOG, 5);
        assertThat(service.upgrade(village, shed, SHED, 0, HALL.id(), HALL, STRIP)).isEqualTo(Outcome.NO_ROOM);

        var outcome = service.join(village, new com.devscafe.citymustgrow.core.building.BuildOrder.Standing(SHED, shed, 0),
                new com.devscafe.citymustgrow.core.building.BuildOrder.Standing(SHED, neighbour, 1), HALL.id(), HALL, STRIP);

        assertThat(outcome).isEqualTo(Outcome.STARTED);
        // 24 planks less the 8 that come out of the two sheds: 4 logs.
        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(1);
        var lot = new Lot(HALL.id(), new Position(20, 63, 20), 8, 3);
        assertThat(village.plan().lots()).containsExactly(lot);
        assertThat(village.construction()).hasValueSatisfying(work -> {
            assertThat(work.lot()).isEqualTo(lot);
            assertThat(work.replaces()).contains(new com.devscafe.citymustgrow.core.village.Construction.Replaced(shed, SHED.id(), 0));
            assertThat(work.absorbs()).containsExactly(new com.devscafe.citymustgrow.core.village.Construction.Replaced(neighbour, SHED.id(), 1));
            assertThat(work.takesDown()).hasSize(2);
            assertThat(work.demolition()).isFalse();
        });
    }

    @Test
    void a_neighbour_is_joined_only_with_a_free_bed_for_whoever_lives_in_it() {
        var shed = standing(SHED, 20);
        var cottage = standing(COTTAGE, 25);
        village.stockpile().deposit(OAK_LOG, 4);
        var old = new com.devscafe.citymustgrow.core.building.BuildOrder.Standing(SHED, shed, 0);
        var neighbour = new com.devscafe.citymustgrow.core.building.BuildOrder.Standing(COTTAGE, cottage, 0);
        assertThat(ConstructionService.beds(COTTAGE)).isEqualTo(1);
        assertThat(ConstructionService.beds(SHED)).isZero();

        village.updateHomes(village.population());
        assertThat(service.join(village, old, neighbour, HALL.id(), HALL, STRIP)).isEqualTo(Outcome.NO_ROOM);
        assertThat(village.plan().lots()).containsExactly(shed, cottage);
        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(4);

        village.updateHomes(village.population() + 1);
        assertThat(service.join(village, old, neighbour, FRAME.id(), FRAME, STRIP)).isEqualTo(Outcome.STARTED);
        // The frame takes 4 of the 8 planks that come out: the other 4, a log, go back to the stock.
        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(5);
        assertThat(service.join(village, old, neighbour, FRAME.id(), FRAME, STRIP)).isEqualTo(Outcome.BUSY);
    }

    @Test
    void a_demolition_keeps_the_lot_until_the_building_is_down_and_gives_its_material_back() {
        var cottage = standing(COTTAGE, 20);
        village.stockpile().deposit(OAK_LOG, 1);

        village.updateHomes(village.population());
        assertThat(service.demolish(village, cottage, COTTAGE, 3)).isEqualTo(Outcome.NO_ROOM);
        // Debug: whatever the beds, it comes down.
        assertThat(service.demolish(village, cottage, COTTAGE, 3, true)).isEqualTo(Outcome.STARTED);
        village.finishConstruction();
        village.updateHomes(village.population() + 1);
        assertThat(service.demolish(village, new Lot(COTTAGE.id(), new Position(90, 63, 90), 3, 3), COTTAGE, 0)).isEqualTo(Outcome.NO_ROOM);
        assertThat(service.demolish(village, cottage, COTTAGE, 3)).isEqualTo(Outcome.STARTED);

        assertThat(village.plan().lots()).containsExactly(cottage);
        assertThat(village.construction()).hasValueSatisfying(work -> {
            assertThat(work.demolition()).isTrue();
            assertThat(work.lot()).isEqualTo(cottage);
            assertThat(work.blueprint()).isEqualTo(COTTAGE.id());
            assertThat(work.rotation()).isEqualTo(3);
            assertThat(work.takesDown()).isEmpty();
        });
        assertThat(village.standing(COTTAGE.id())).isZero();
        assertThat(service.demolish(village, cottage, COTTAGE, 3)).isEqualTo(Outcome.BUSY);

        var back = service.demolished(village, COTTAGE);

        // Four planks are a log, by the tag: it goes back as the log the village holds. The bed cost nothing.
        assertThat(back).containsOnly(Map.entry(OAK_LOG, 1L));
        assertThat(village.stockpile().amount(OAK_LOG)).isEqualTo(2);
        assertThat(village.plan().lots()).isEmpty();
        assertThat(village.construction()).isEmpty();
        assertThat(service.demolished(village, COTTAGE)).isEmpty();
    }

    @Test
    void an_abandoned_demolition_frees_the_lot_with_what_already_came_down() {
        var cottage = standing(COTTAGE, 20);
        village.updateHomes(village.population() + 1);
        service.demolish(village, cottage, COTTAGE, 0);
        var work = village.construction().orElseThrow();
        // Ten steps: six blocks down, four of soil. All but the last done.
        java.util.stream.IntStream.range(0, 9).forEach(step -> work.advance());

        var back = service.abandon(village, COTTAGE);

        assertThat(back).isEmpty(); // 9/10 of one log is none
        assertThat(village.plan().lots()).isEmpty();
        assertThat(village.construction()).isEmpty();
    }

    @Test
    void wood_goes_back_as_the_buildings_own_log_when_the_village_holds_none() {
        var spruce = ResourceId.parse("spruce_log");
        var cabin = new Blueprint(ResourceId.parse("citymustgrow:cabin"), 3, 2, 3,
                List.of(new Placement(0, 0, 0, 0, Placement.Kind.SOLID), new Placement(1, 0, 0, 0, Placement.Kind.SOLID),
                        new Placement(2, 0, 0, 0, Placement.Kind.SOLID), new Placement(0, 0, 1, 0, Placement.Kind.SOLID),
                        new Placement(0, 1, 0, 1, Placement.Kind.SOLID)),
                Map.of(0, PLANKS, 1, spruce), Facing.WEST);
        var lot = standing(cabin, 20);
        service.demolish(village, lot, cabin, 0);

        var back = service.demolished(village, cabin);

        // No log in stock to say which wood the village keeps: the cabin's own post says it.
        assertThat(back).containsOnly(Map.entry(spruce, 1L));
        assertThat(village.stockpile().amount(spruce)).isEqualTo(1);
    }
}
