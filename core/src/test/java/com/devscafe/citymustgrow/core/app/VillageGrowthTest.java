package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.app.VillageGrowth.Attempt;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.rules.Need;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class VillageGrowthTest {

    private static final Diet DIET = new Diet(Map.of(ResourceId.parse("bread"), 4), 2);
    private static final ResourceId PLAINS_HOUSE = ResourceId.parse("village/plains/houses/plains_small_house_1");
    private static final ResourceId PLAINS_HOUSE_2 = ResourceId.parse("village/plains/houses/plains_small_house_2");
    private static final ResourceId ANY_HOUSE = ResourceId.parse("citymustgrow:hut");
    private static final ResourceId FARM = ResourceId.parse("village/plains/houses/plains_small_farm_1");

    private static final BuildingType HOUSE = new BuildingType(ResourceId.parse("citymustgrow:house"),
            Map.of(Landscape.PLAINS, List.of(PLAINS_HOUSE, PLAINS_HOUSE_2)), List.of(ANY_HOUSE));
    private static final BuildingType FARM_TYPE = new BuildingType(ResourceId.parse("citymustgrow:farm"), Map.of(),
            List.of(FARM));
    private static final BuildingType TOWER = new BuildingType(ResourceId.parse("citymustgrow:tower"), Map.of(),
            List.of(ANY_HOUSE)).plannedBy(2);
    private static final BuildingType HALL = new BuildingType(ResourceId.parse("citymustgrow:town_hall"), Map.of(),
            List.of(ResourceId.parse("citymustgrow:hall"))).sheltering().holdingBack();

    private static final Need SHELTER = Need.of("citymustgrow:shelter", 10, "free_homes < 2", "citymustgrow:house");
    private static final Need FOOD = Need.of("citymustgrow:food", 8, "food_days < 3", "citymustgrow:farm");
    private static final Need WATCH = Need.of("citymustgrow:watch", 50, "population >= 2", "citymustgrow:tower");
    private static final Need GOVERNMENT = Need.of("citymustgrow:town_hall", 100, "population >= 2", "citymustgrow:town_hall");

    private static Progression of(Need... needs) {
        return new Progression(List.of(needs), List.of(HOUSE, FARM_TYPE, TOWER, HALL));
    }

    private final List<ResourceId> tried = new ArrayList<>();

    private static Village village(Landscape landscape, int population, int homes) {
        var village = Village.found(new VillageId(new UUID(0, 5)), VillageSite.at(Position.ORIGIN, landscape), "Cresce", 1L, 0L);
        village.growPopulation(population);
        village.updateHomes(homes);
        return village;
    }

    private VillageGrowth.Starter answering(Outcome... outcomes) {
        var queue = new ArrayList<>(List.of(outcomes));
        return (village, type, template) -> {
            tried.add(template);
            return queue.isEmpty() ? Outcome.STARTED : queue.removeFirst();
        };
    }

    @Test
    void builds_what_the_most_urgent_need_asks_for_in_the_village_style() {
        var crowded = village(Landscape.PLAINS, 4, 4); // no free beds, and no food either

        var attempts = VillageGrowth.grow(crowded, of(FOOD, SHELTER), DIET, answering(Outcome.STARTED));

        assertThat(attempts).extracting(Attempt::building).containsExactly(HOUSE.id());
        assertThat(tried).singleElement().isIn(PLAINS_HOUSE, PLAINS_HOUSE_2);
    }

    @Test
    void moves_on_to_the_next_need_when_the_first_cannot_be_built() {
        var crowded = village(Landscape.PLAINS, 4, 4);

        var attempts = VillageGrowth.grow(crowded, of(SHELTER, FOOD), DIET,
                answering(Outcome.CANNOT_AFFORD, Outcome.STARTED));

        assertThat(attempts).extracting(Attempt::outcome).containsExactly(Outcome.CANNOT_AFFORD, Outcome.STARTED);
        assertThat(tried).last().isEqualTo(FARM);
    }

    @Test
    void nothing_is_built_without_a_need() {
        var roomy = village(Landscape.PLAINS, 2, 6);
        roomy.stockpile().deposit(ResourceId.parse("bread"), 100);

        assertThat(VillageGrowth.grow(roomy, of(SHELTER, FOOD), DIET, answering())).isEmpty();
        assertThat(tried).isEmpty();
    }

    @Test
    void nothing_new_starts_while_a_building_is_going_up() {
        var busy = village(Landscape.PLAINS, 4, 4);
        busy.startConstruction(new Construction(new Lot(ANY_HOUSE, new Position(9, 0, 0), 3, 3), ANY_HOUSE, 0));

        assertThat(VillageGrowth.grow(busy, of(SHELTER), DIET, answering())).isEmpty();
    }

    @Test
    void landscapes_without_their_own_style_use_the_default_templates() {
        var desert = village(Landscape.DESERT, 4, 4);

        VillageGrowth.grow(desert, of(SHELTER), DIET, answering(Outcome.STARTED));

        assertThat(tried).containsExactly(ANY_HOUSE);
    }

    @Test
    void the_template_choice_is_deterministic_and_varies_as_the_village_grows() {
        var first = village(Landscape.PLAINS, 4, 4);
        var second = village(Landscape.PLAINS, 4, 4);
        VillageGrowth.grow(first, of(SHELTER), DIET, answering(Outcome.STARTED));
        VillageGrowth.grow(second, of(SHELTER), DIET, answering(Outcome.STARTED));
        assertThat(tried.get(0)).isEqualTo(tried.get(1));

        second.plan().add(new Lot(ANY_HOUSE, new Position(40, 0, 40), 3, 3));
        VillageGrowth.grow(second, of(SHELTER), DIET, answering(Outcome.STARTED));
        assertThat(tried.get(2)).isNotEqualTo(tried.get(1));
    }

    @Test
    void needs_are_listed_most_urgent_first_for_inspection() {
        var crowded = village(Landscape.PLAINS, 4, 4);

        assertThat(VillageGrowth.needs(crowded, of(FOOD, SHELTER), DIET)).containsExactly(HOUSE, FARM_TYPE);
    }

    @Test
    void a_work_that_requires_a_cartographer_waits_for_one_of_its_level() {
        var village = village(Landscape.PLAINS, 4, 4);

        assertThat(VillageGrowth.needs(village, of(WATCH, SHELTER), DIET, v -> 1)).containsExactly(HOUSE);
        assertThat(VillageGrowth.needs(village, of(WATCH, SHELTER), DIET, v -> 2)).containsExactly(TOWER, HOUSE);
        assertThat(VillageGrowth.needs(village, of(WATCH, SHELTER), DIET)).containsExactly(TOWER, HOUSE); // legacy mode
        assertThat(VillageGrowth.grow(village, of(WATCH, SHELTER), DIET, v -> 0, answering(Outcome.STARTED)))
                .extracting(VillageGrowth.Attempt::building).containsExactly(HOUSE.id());
    }

    @Test
    void a_village_saving_for_its_town_hall_builds_nothing_else_meanwhile() {
        var crowded = village(Landscape.PLAINS, 4, 4);

        var attempts = VillageGrowth.grow(crowded, of(FOOD, SHELTER, GOVERNMENT), DIET, answering(Outcome.CANNOT_AFFORD));

        assertThat(attempts).extracting(VillageGrowth.Attempt::building).containsExactly(HALL.id());
    }

    @Test
    void a_town_hall_with_no_room_does_not_hold_the_village_back() {
        var crowded = village(Landscape.PLAINS, 4, 4);

        var attempts = VillageGrowth.grow(crowded, of(FOOD, SHELTER, GOVERNMENT), DIET, answering(Outcome.NO_ROOM));

        assertThat(attempts).extracting(VillageGrowth.Attempt::outcome).containsExactly(Outcome.NO_ROOM, Outcome.STARTED);
    }

    @Test
    void urgency_rises_with_the_need_hunger_can_overtake_housing() {
        var food = Need.of("citymustgrow:food", 40, "food_days < 3", "citymustgrow:farm").rising("25 - food_days * 5");
        var shelter = Need.of("citymustgrow:shelter", 30, "free_homes < 2", "citymustgrow:house")
                .rising("(population - homes) * 4");
        var starving = village(Landscape.PLAINS, 4, 4);
        var packed = village(Landscape.PLAINS, 20, 4);
        packed.stockpile().deposit(ResourceId.parse("bread"), 50); // 200 food for 40 a day: 5 days

        assertThat(VillageGrowth.needs(starving, of(shelter, food), DIET)).first().isEqualTo(FARM_TYPE);
        assertThat(VillageGrowth.needs(packed, of(shelter, food), DIET)).containsExactly(HOUSE);
    }

    @Test
    void an_answer_with_no_room_gives_way_to_the_next_of_the_same_need() {
        var either = SHELTER.answeredBy(List.of(new Need.Answer(HOUSE.id()), new Need.Answer(FARM_TYPE.id())));
        var crowded = village(Landscape.PLAINS, 4, 4);

        var attempts = VillageGrowth.grow(crowded, of(either), DIET, answering(Outcome.NO_ROOM, Outcome.STARTED));

        assertThat(attempts).extracting(Attempt::building).containsExactly(HOUSE.id(), FARM_TYPE.id());
    }

    @Test
    void an_answer_it_cannot_afford_is_saved_for_and_the_next_need_has_its_turn() {
        var either = SHELTER.answeredBy(List.of(new Need.Answer(HOUSE.id()), new Need.Answer(TOWER.id())));
        var crowded = village(Landscape.PLAINS, 4, 4);

        var attempts = VillageGrowth.grow(crowded, of(either, FOOD), DIET, answering(Outcome.CANNOT_AFFORD, Outcome.STARTED));

        assertThat(attempts).extracting(Attempt::building).containsExactly(HOUSE.id(), FARM_TYPE.id());
    }

    @Test
    void a_building_two_needs_ask_for_is_tried_once() {
        var alsoFarm = Need.of("citymustgrow:prosperity", 5, "population >= 2", "citymustgrow:farm");
        var hungry = village(Landscape.PLAINS, 4, 8);

        var attempts = VillageGrowth.grow(hungry, of(FOOD, alsoFarm), DIET, answering(Outcome.NO_ROOM, Outcome.STARTED));

        assertThat(attempts).extracting(Attempt::building).containsExactly(FARM_TYPE.id());
        assertThat(VillageGrowth.needs(hungry, of(FOOD, alsoFarm), DIET)).containsExactly(FARM_TYPE);
    }
}
