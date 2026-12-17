package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.building.Look;
import com.devscafe.citymustgrow.core.structure.Anchor;
import com.devscafe.citymustgrow.core.structure.ChurchGenerator;
import com.devscafe.citymustgrow.core.structure.GarrisonGenerator;
import com.devscafe.citymustgrow.core.structure.HallGenerator;
import com.devscafe.citymustgrow.core.structure.HouseGenerator;
import com.devscafe.citymustgrow.core.structure.Outcome;
import com.devscafe.citymustgrow.core.structure.StorehouseGenerator;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VillageDesignsTest {

    private static final ResourceId HOUSE_ID = ResourceId.parse("citymustgrow:house");
    private static final ResourceId VANILLA = ResourceId.parse("minecraft:village/plains/houses/plains_small_house_1");
    private static final BuildingType TEMPLATED = new BuildingType(HOUSE_ID, Map.of(), List.of(VANILLA));
    private static final BuildingType HOUSE = TEMPLATED.generatedAs(new BuildingType.Generated("house", 1, 1, 5, 9));
    private static final BuildingType IMPROVED = new BuildingType(ResourceId.parse("citymustgrow:improved_house"), Map.of(),
            List.of(VANILLA)).generatedAs(new BuildingType.Generated("house", 1, 2, 5, 11));
    private static final BuildingType TWO_STOREYS = new BuildingType(ResourceId.parse("citymustgrow:two_storey_house"),
            Map.of(), List.of()).generatedAs(new BuildingType.Generated("house", 2, 4, 7, 11, 10, 12));

    private static Village village(long id, Landscape landscape, int level) {
        var village = Village.found(new VillageId(new UUID(0, id)), VillageSite.at(Position.ORIGIN, landscape), "Desenha", 1L, 0L);
        village.raiseLevel(level);
        return village;
    }

    private static StructureRecipe recipe(ResourceId id) {
        return StructureRecipe.read(id).orElseThrow();
    }

    @Test
    void a_generated_building_is_drawn_for_the_village_in_its_landscapes_palette_and_its_levels_tier() {
        var hamlet = recipe(VillageDesigns.fresh(village(5, Landscape.TAIGA, VillageLevel.HAMLET), HOUSE).orElseThrow());
        var town = recipe(VillageDesigns.fresh(village(5, Landscape.TAIGA, VillageLevel.TOWN), HOUSE).orElseThrow());
        var desert = recipe(VillageDesigns.fresh(village(5, Landscape.DESERT, VillageLevel.CITY), HOUSE).orElseThrow());

        assertThat(hamlet.palette()).isEqualTo("spruce");
        assertThat(town.palette()).isEqualTo("spruce_stone");
        assertThat(desert.palette()).isEqualTo("sandstone_brick");
        for (var drawn : List.of(hamlet, town, desert)) {
            assertThat(drawn.type()).isEqualTo(HouseGenerator.TYPE);
            assertThat(List.of(drawn.floors(), drawn.beds())).containsExactly(1, 1);
            assertThat(List.of(drawn.width(), drawn.depth())).allMatch(side -> side >= 5 && side <= 9);
            assertThat(Structures.generate(drawn)).isInstanceOf(Outcome.Built.class);
        }
    }

    @Test
    void the_same_village_draws_the_same_house_for_the_same_lot_and_another_for_the_next() {
        var village = village(5, Landscape.PLAINS, VillageLevel.VILLAGE);
        var first = VillageDesigns.fresh(village, HOUSE);

        assertThat(VillageDesigns.fresh(village, HOUSE)).isEqualTo(first);
        village.plan().add(new Lot(HOUSE_ID, new Position(20, 64, 20), 7, 7));
        assertThat(VillageDesigns.fresh(village, HOUSE)).isPresent().isNotEqualTo(first);
    }

    /**
     * Sixth playtest: deciding what to build took 10 to 40 ms against a budget of 8. A village asks
     * for the same few buildings every time it weighs its needs (what each costs, what it would
     * raise, what its houses would become): once drawn, asking again draws nothing.
     */
    @Test
    void asking_again_for_the_same_buildings_draws_nothing_new() {
        var town = village(4_711, Landscape.PLAINS, VillageLevel.TOWN);
        var lot = new Lot(HOUSE_ID, new Position(20, 64, 20), 7, 7);
        var stood = VillageDesigns.fresh(town, HOUSE).orElseThrow();
        long before = Structures.generated();
        var first = List.of(VillageDesigns.fresh(town, HOUSE), VillageDesigns.smallest(town, HOUSE),
                VillageGrowth.templateFor(town, IMPROVED), Optional.of(VillageDesigns.grown(town, IMPROVED, lot, stood)));
        long drawn = Structures.generated();

        var again = List.of(VillageDesigns.fresh(town, HOUSE), VillageDesigns.smallest(town, HOUSE),
                VillageGrowth.templateFor(town, IMPROVED), Optional.of(VillageDesigns.grown(town, IMPROVED, lot, stood)));

        assertThat(drawn).isGreaterThan(before);
        assertThat(Structures.generated()).isEqualTo(drawn);
        assertThat(again).isEqualTo(first);
    }

    @Test
    void two_villages_of_one_landscape_are_not_built_alike() {
        var houses = new TreeSet<ResourceId>();
        for (long id = 1; id <= 20; id++) {
            houses.add(VillageDesigns.fresh(village(id, Landscape.PLAINS, VillageLevel.VILLAGE), HOUSE).orElseThrow());
        }
        assertThat(houses).hasSizeGreaterThan(15);
    }

    @Test
    void a_building_that_is_not_generated_is_not_drawn() {
        var village = village(5, Landscape.PLAINS, VillageLevel.VILLAGE);

        assertThat(VillageDesigns.fresh(village, TEMPLATED)).isEmpty();
        assertThat(VillageDesigns.smallest(village, TEMPLATED)).isEmpty();
        assertThat(VillageDesigns.grown(village, TEMPLATED, new Lot(HOUSE_ID, new Position(20, 64, 20), 7, 7), VANILLA)).isEmpty();
        assertThat(VillageGrowth.templateFor(village, TEMPLATED)).contains(VANILLA);
        assertThat(VillageGrowth.templateFor(village, HOUSE)).isEqualTo(VillageDesigns.fresh(village, HOUSE));
        // No generator for it: the village falls back to the templates.
        var unknown = TEMPLATED.generatedAs(new BuildingType.Generated("castle", 1, 1, 5, 9));
        assertThat(VillageGrowth.templateFor(village, unknown)).contains(VANILLA);
    }

    @Test
    void where_the_first_size_has_no_room_the_smallest_is_offered() {
        for (long id = 1; id <= 20; id++) {
            var village = village(id, Landscape.PLAINS, VillageLevel.VILLAGE);
            var first = recipe(VillageDesigns.fresh(village, HOUSE).orElseThrow());
            var smallest = VillageDesigns.smallest(village, HOUSE).map(VillageDesignsTest::recipe);
            // Under a sloped roof the smallest house is MIN_SLOPED a side, whatever the type allows.
            int least = HouseGenerator.MIN_SLOPED;
            if (first.width() == least && first.depth() == least) {
                assertThat(smallest).isEmpty();
            } else {
                assertThat(smallest).isPresent();
                assertThat(List.of(smallest.get().width(), smallest.get().depth())).containsExactly(least, least);
                assertThat(smallest.get().palette()).isEqualTo(first.palette());
            }
        }
    }

    @Test
    void a_generated_house_improved_is_the_same_recipe_grown_on_its_own_footprint_first() {
        var town = village(5, Landscape.PLAINS, VillageLevel.TOWN);
        var stood = new StructureRecipe("house", HouseGenerator.VERSION, 7, 9, "oak", 77L);
        // The lot lies the other way round: the house was turned to face the plaza.
        var lot = new Lot(HOUSE_ID, new Position(20, 64, 20), 9, 7);
        var dressed = new Look(Look.NO_STYLE, "red").on(stood.id());

        var designs = VillageDesigns.grown(town, IMPROVED, lot, dressed).stream().map(VillageDesignsTest::recipe).toList();

        assertThat(designs.getFirst()).isEqualTo(stood.formed(1, 2).in("oak_stone"));
        assertThat(designs).hasSizeGreaterThan(1).doesNotHaveDuplicates()
                .allMatch(design -> design.seed() == 77L && design.beds() == 2 && design.palette().equals("oak_stone"))
                .allMatch(design -> design.width() >= 7 && design.depth() >= 9 && design.width() <= 11 && design.depth() <= 11);
    }

    @Test
    void a_house_too_small_for_stairs_grows_into_its_second_floor() {
        var city = village(5, Landscape.PLAINS, VillageLevel.CITY);
        var stood = new StructureRecipe("house", HouseGenerator.VERSION, 5, 5, 1, 2, "oak_stone", 9L);

        var designs = VillageDesigns.grown(city, TWO_STOREYS, new Lot(HOUSE_ID, new Position(20, 64, 20), 5, 5), stood.id())
                .stream().map(VillageDesignsTest::recipe).toList();

        // Never under the type's smallest side, and only what the generator can make.
        assertThat(designs).isNotEmpty()
                .allMatch(design -> design.floors() == 2 && design.beds() == 4 && design.palette().equals("oak_brick"))
                .allMatch(design -> design.width() >= 7 && design.depth() >= 10)
                .allMatch(design -> Structures.generate(design) instanceof Outcome.Built);
    }

    @Test
    void a_vanilla_house_improved_is_drawn_anew_for_its_lot() {
        var town = village(5, Landscape.PLAINS, VillageLevel.TOWN);
        var lot = new Lot(HOUSE_ID, new Position(20, 64, 20), 7, 6);

        var designs = VillageDesigns.grown(town, IMPROVED, lot, VANILLA).stream().map(VillageDesignsTest::recipe).toList();
        var again = VillageDesigns.grown(town, IMPROVED, lot, VANILLA).stream().map(VillageDesignsTest::recipe).toList();
        var elsewhere = VillageDesigns.grown(town, IMPROVED, new Lot(HOUSE_ID, new Position(40, 64, 20), 7, 6), VANILLA)
                .stream().map(VillageDesignsTest::recipe).toList();

        // Seven by six has no room for a sloped roof's verge: it is drawn seven by seven.
        assertThat(List.of(designs.getFirst().width(), designs.getFirst().depth())).containsExactly(7, 7);
        assertThat(again).isEqualTo(designs);
        assertThat(elsewhere.getFirst().seed()).isNotEqualTo(designs.getFirst().seed());
        assertThat(Optional.of(designs.getFirst().palette())).contains("oak_stone");
    }

    @Test
    void a_long_building_is_drawn_within_the_width_and_the_depth_it_asks_for() {
        var storehouse = new BuildingType(ResourceId.parse("citymustgrow:storehouse"), Map.of(), List.of(VANILLA))
                .generatedAs(new BuildingType.Generated(StorehouseGenerator.TYPE, 1, 0, 9, 11, 11, 13));

        for (long id = 1; id <= 12; id++) {
            for (var landscape : List.of(Landscape.PLAINS, Landscape.DESERT, Landscape.TAIGA)) {
                var village = village(id, landscape, VillageLevel.VILLAGE);
                var drawn = recipe(VillageDesigns.fresh(village, storehouse).orElseThrow());
                var small = VillageDesigns.smallest(village, storehouse).map(VillageDesignsTest::recipe);

                assertThat(drawn.type()).isEqualTo(StorehouseGenerator.TYPE);
                assertThat(drawn.width()).as(drawn.id().toString()).isBetween(9, 11);
                assertThat(drawn.depth()).as(drawn.id().toString()).isBetween(11, 13);
                small.ifPresent(smallest -> assertThat(List.of(smallest.width(), smallest.depth())).containsExactly(9, 11));
            }
        }
    }

    @Test
    void a_city_draws_its_garrison_within_the_lot_it_asks_for_with_its_bunks() {
        var garrison = new BuildingType(ResourceId.parse("citymustgrow:garrison"), Map.of(), List.of(VANILLA))
                .generatedAs(new BuildingType.Generated(GarrisonGenerator.TYPE, 1, 4, 12, 13, 13, 15));

        for (long id = 1; id <= 12; id++) {
            for (var landscape : List.of(Landscape.PLAINS, Landscape.DESERT, Landscape.SNOWY)) {
                var village = village(id, landscape, VillageLevel.CITY);
                var drawn = recipe(VillageDesigns.fresh(village, garrison).orElseThrow());

                assertThat(drawn.type()).isEqualTo(GarrisonGenerator.TYPE);
                assertThat(drawn.width()).as(drawn.id().toString()).isBetween(12, 13);
                assertThat(drawn.depth()).as(drawn.id().toString()).isBetween(13, 15);
                assertThat(drawn.beds()).isEqualTo(4);
            }
        }
    }

    /**
     * A chapel takes the lot its cathedral will need (docs/decisions/integracao-dos-geradores.md,
     * section 3, point 5): every grade of the church asks for the same footprint, so the chapel grows
     * into a parish church and that into a cathedral on its own lot, from the same seed, its door on
     * the same gable end.
     */
    @Test
    void a_chapel_grows_into_a_church_and_a_cathedral_on_the_lot_it_reserved() {
        var chapelId = ResourceId.parse("citymustgrow:chapel");
        var chapel = new BuildingType(chapelId, Map.of(), List.of(VANILLA))
                .generatedAs(new BuildingType.Generated(ChurchGenerator.TYPE, 1, 0, 21, 21, 29, 29));
        var church = new BuildingType(ResourceId.parse("citymustgrow:church"), Map.of(), List.of(VANILLA))
                .generatedAs(new BuildingType.Generated(ChurchGenerator.TYPE, 2, 0, 21, 21, 29, 29));
        var cathedral = new BuildingType(ResourceId.parse("citymustgrow:cathedral"), Map.of(), List.of(VANILLA))
                .generatedAs(new BuildingType.Generated(ChurchGenerator.TYPE, 3, 0, 21, 21, 29, 29));

        for (long id = 1; id <= 6; id++) {
            for (var landscape : List.of(Landscape.PLAINS, Landscape.DESERT, Landscape.SNOWY)) {
                var village = village(id, landscape, VillageLevel.TOWN);
                var first = recipe(VillageDesigns.fresh(village, chapel).orElseThrow());
                var lot = new Lot(chapelId, new Position(30, 64, 30), first.width(), first.depth());
                village.raiseLevel(VillageLevel.CITY);
                var second = VillageDesigns.grown(village, church, lot, first.id()).stream().map(VillageDesignsTest::recipe).toList();
                village.raiseLevel(VillageLevel.CAPITAL);
                var third = VillageDesigns.grown(village, cathedral, lot, second.getFirst().id()).stream()
                        .map(VillageDesignsTest::recipe).toList();

                assertThat(VillageDesigns.smallest(village, chapel)).as("there is no smaller chapel").isEmpty();
                assertThat(second).singleElement().satisfies(grown -> assertThat(grown.floors()).isEqualTo(2));
                assertThat(third).singleElement().satisfies(grown -> assertThat(grown.floors()).isEqualTo(3));
                var doors = new TreeSet<String>();
                for (var grade : List.of(first, second.getFirst(), third.getFirst())) {
                    assertThat(List.of(grade.width(), grade.depth())).as(grade.id().toString()).containsExactly(21, 29);
                    assertThat(grade.seed()).isEqualTo(first.seed());
                    var door = Structures.anchors(grade).stream().filter(anchor -> anchor.kind() == Anchor.Kind.ENTRANCE)
                            .findFirst().orElseThrow();
                    doors.add(door.facing() + (door.z() < grade.depth() / 2 ? " front" : " back"));
                }
                assertThat(doors).as("one gable end for the door at every grade").hasSize(1);
            }
        }
    }

    @Test
    void a_hall_grows_into_a_manor_of_the_same_seed_at_the_manors_smallest_first() {
        var walled = village(5, Landscape.PLAINS, VillageLevel.WALLED_TOWN);
        var manor = new BuildingType(VillageLevel.MANOR, Map.of(), List.of()).fromLevel(4)
                .generatedAs(new BuildingType.Generated(HallGenerator.TYPE, 2, 0, 19, 21, 15, 17));
        var stood = new StructureRecipe(HallGenerator.TYPE, HallGenerator.VERSION, 15, 13, 1, 0, "oak", 41L);

        var designs = VillageDesigns.grown(walled, manor, new Lot(VillageLevel.TOWN_HALL, new Position(20, 64, 20), 15, 13),
                stood.id()).stream().map(VillageDesignsTest::recipe).toList();

        // A hall of 15 is never a manor by itself: it grows to the manor's sizes, its seed (its front, its door) kept.
        assertThat(designs.getFirst().width()).isEqualTo(19);
        assertThat(designs.getFirst().depth()).isEqualTo(15);
        assertThat(designs).allMatch(design -> design.seed() == 41L && design.floors() == 2)
                .allMatch(design -> Structures.generate(design) instanceof Outcome.Built);
    }
}
