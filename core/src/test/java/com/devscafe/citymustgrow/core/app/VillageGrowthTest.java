package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.app.VillageGrowth.Attempt;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.rules.Expression;
import com.devscafe.citymustgrow.core.rules.RuleParser;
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

    private static final BuildingType HOUSE = new BuildingType(ResourceId.parse("citymustgrow:house"), 10,
            RuleParser.condition("free_homes < 2"), Map.of(Landscape.PLAINS, List.of(PLAINS_HOUSE, PLAINS_HOUSE_2)),
            List.of(ANY_HOUSE));
    private static final BuildingType FARM_TYPE = new BuildingType(ResourceId.parse("citymustgrow:farm"), 8,
            RuleParser.condition("food_days < 3"), Map.of(), List.of(FARM));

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

        var attempts = VillageGrowth.grow(crowded, List.of(FARM_TYPE, HOUSE), DIET, answering(Outcome.STARTED));

        assertThat(attempts).extracting(Attempt::building).containsExactly(HOUSE.id());
        assertThat(tried).singleElement().isIn(PLAINS_HOUSE, PLAINS_HOUSE_2);
    }

    @Test
    void moves_on_to_the_next_need_when_the_first_cannot_be_built() {
        var crowded = village(Landscape.PLAINS, 4, 4);

        var attempts = VillageGrowth.grow(crowded, List.of(HOUSE, FARM_TYPE), DIET,
                answering(Outcome.CANNOT_AFFORD, Outcome.STARTED));

        assertThat(attempts).extracting(Attempt::outcome).containsExactly(Outcome.CANNOT_AFFORD, Outcome.STARTED);
        assertThat(tried).last().isEqualTo(FARM);
    }

    @Test
    void nothing_is_built_without_a_need() {
        var roomy = village(Landscape.PLAINS, 2, 6);
        roomy.stockpile().deposit(ResourceId.parse("bread"), 100);

        assertThat(VillageGrowth.grow(roomy, List.of(HOUSE, FARM_TYPE), DIET, answering())).isEmpty();
        assertThat(tried).isEmpty();
    }

    @Test
    void nothing_new_starts_while_a_building_is_going_up() {
        var busy = village(Landscape.PLAINS, 4, 4);
        busy.startConstruction(new Construction(new Lot(ANY_HOUSE, new Position(9, 0, 0), 3, 3), ANY_HOUSE, 0));

        assertThat(VillageGrowth.grow(busy, List.of(HOUSE), DIET, answering())).isEmpty();
    }

    @Test
    void landscapes_without_their_own_style_use_the_default_templates() {
        var desert = village(Landscape.DESERT, 4, 4);

        VillageGrowth.grow(desert, List.of(HOUSE), DIET, answering(Outcome.STARTED));

        assertThat(tried).containsExactly(ANY_HOUSE);
    }

    @Test
    void the_template_choice_is_deterministic_and_varies_as_the_village_grows() {
        var first = village(Landscape.PLAINS, 4, 4);
        var second = village(Landscape.PLAINS, 4, 4);
        VillageGrowth.grow(first, List.of(HOUSE), DIET, answering(Outcome.STARTED));
        VillageGrowth.grow(second, List.of(HOUSE), DIET, answering(Outcome.STARTED));
        assertThat(tried.get(0)).isEqualTo(tried.get(1));

        second.plan().add(new Lot(ANY_HOUSE, new Position(40, 0, 40), 3, 3));
        VillageGrowth.grow(second, List.of(HOUSE), DIET, answering(Outcome.STARTED));
        assertThat(tried.get(2)).isNotEqualTo(tried.get(1));
    }

    @Test
    void needs_are_listed_most_urgent_first_for_inspection() {
        var crowded = village(Landscape.PLAINS, 4, 4);

        assertThat(VillageGrowth.needs(crowded, List.of(FARM_TYPE, HOUSE), DIET)).containsExactly(HOUSE, FARM_TYPE);
    }

    @Test
    void a_work_that_requires_a_cartographer_waits_for_one_of_its_level() {
        var tower = new BuildingType(ResourceId.parse("citymustgrow:tower"), 50, RuleParser.condition("population >= 2"),
                Map.of(), List.of(ANY_HOUSE), false, new Expression.Number(0), false, 2);
        var village = village(Landscape.PLAINS, 4, 4);

        assertThat(VillageGrowth.needs(village, List.of(tower, HOUSE), DIET, v -> 1)).containsExactly(HOUSE);
        assertThat(VillageGrowth.needs(village, List.of(tower, HOUSE), DIET, v -> 2)).containsExactly(tower, HOUSE);
        assertThat(VillageGrowth.needs(village, List.of(tower, HOUSE), DIET)).containsExactly(tower, HOUSE); // legacy mode
        assertThat(VillageGrowth.grow(village, List.of(tower, HOUSE), DIET, v -> 0, answering(Outcome.STARTED)))
                .extracting(VillageGrowth.Attempt::building).containsExactly(HOUSE.id());
    }

    private static final BuildingType HALL = new BuildingType(ResourceId.parse("citymustgrow:town_hall"), 100,
            RuleParser.condition("population >= 2"), Map.of(), List.of(ResourceId.parse("citymustgrow:hall")), true,
            new Expression.Number(0), true);

    @Test
    void a_village_saving_for_its_town_hall_builds_nothing_else_meanwhile() {
        var crowded = village(Landscape.PLAINS, 4, 4);

        var attempts = VillageGrowth.grow(crowded, List.of(FARM_TYPE, HOUSE, HALL), DIET, answering(Outcome.CANNOT_AFFORD));

        assertThat(attempts).extracting(VillageGrowth.Attempt::building).containsExactly(HALL.id());
    }

    @Test
    void a_town_hall_with_no_room_does_not_hold_the_village_back() {
        var crowded = village(Landscape.PLAINS, 4, 4);

        var attempts = VillageGrowth.grow(crowded, List.of(FARM_TYPE, HOUSE, HALL), DIET, answering(Outcome.NO_ROOM));

        assertThat(attempts).extracting(VillageGrowth.Attempt::outcome).containsExactly(Outcome.NO_ROOM, Outcome.STARTED);
    }

    @Test
    void urgency_rises_with_the_need_hunger_can_overtake_housing() {
        var farm = new BuildingType(ResourceId.parse("citymustgrow:farm"), 40, RuleParser.condition("food_days < 3"),
                Map.of(), List.of(FARM), false, RuleParser.expression("25 - food_days * 5"), false);
        var house = new BuildingType(ResourceId.parse("citymustgrow:house"), 30, RuleParser.condition("free_homes < 2"),
                Map.of(), List.of(ANY_HOUSE), false, RuleParser.expression("(population - homes) * 4"), false);
        var starving = village(Landscape.PLAINS, 4, 4);
        var packed = village(Landscape.PLAINS, 20, 4);
        packed.stockpile().deposit(ResourceId.parse("bread"), 50); // 200 food for 40 a day: 5 days

        assertThat(VillageGrowth.needs(starving, List.of(house, farm), DIET)).first().isEqualTo(farm);
        assertThat(VillageGrowth.needs(packed, List.of(house, farm), DIET)).containsExactly(house);
    }
}
