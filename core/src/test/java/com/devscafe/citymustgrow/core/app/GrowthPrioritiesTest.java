package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.rules.RuleParser;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.ToLongFunction;
import org.junit.jupiter.api.Test;

class GrowthPrioritiesTest {

    private static final Diet DIET = new Diet(Map.of(ResourceId.parse("bread"), 4), 2);
    private static final ResourceId TEMPLATE = ResourceId.parse("citymustgrow:hut");
    private static final BuildingType HOUSE = type("house", 30, "free_homes < 2", 0);
    private static final BuildingType FARM = type("farm", 30, "food_days < 3", 0);
    private static final BuildingType TOWER = type("tower", 50, "population > 0", 2);
    private static final BuildingType WELL = type("well", 8, "population > 100", 0);

    private static BuildingType type(String name, int priority, String when, int cartographer) {
        return new BuildingType(ResourceId.of("citymustgrow", name), priority, RuleParser.condition(when), Map.of(),
                List.of(TEMPLATE), false, new com.devscafe.citymustgrow.core.rules.Expression.Number(0), false, cartographer);
    }

    private static Village crowdedAndHungry() {
        var village = Village.found(new VillageId(new UUID(0, 7)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS),
                "Escolhe", 1L, 0L);
        village.growPopulation(4);
        village.updateHomes(4);
        return village;
    }

    private static ToLongFunction<BuildingType> costs(long house, long farm) {
        return type -> type == HOUSE ? house : type == FARM ? farm : 0;
    }

    @Test
    void between_needs_as_urgent_the_cheaper_goes_first() {
        var ranked = GrowthPriorities.rank(crowdedAndHungry(), List.of(HOUSE, FARM), DIET, village -> 0,
                costs(120, 20), Optional.empty());

        assertThat(ranked).extracting(r -> r.type().id()).containsExactly(FARM.id(), HOUSE.id());
        assertThat(ranked.getFirst().score()).isGreaterThan(ranked.get(1).score());
    }

    @Test
    void cost_never_turns_the_priorities_around() {
        var cheapWell = type("cheap_well", 8, "population > 0", 0);

        var ranked = GrowthPriorities.rank(crowdedAndHungry(), List.of(cheapWell, HOUSE), DIET, village -> 0,
                type -> type == HOUSE ? 10_000 : 0, Optional.empty());

        assertThat(ranked.getFirst().type()).isEqualTo(HOUSE);
        assertThat(ranked.getFirst().score()).isEqualTo(30 - GrowthPriorities.MOST_COST_PENALTY);
    }

    @Test
    void the_village_sticks_to_what_it_is_saving_for_against_a_slightly_better_choice() {
        var village = crowdedAndHungry();

        var free = GrowthPriorities.rank(village, List.of(HOUSE, FARM), DIET, v -> 0, costs(60, 20), Optional.empty());
        var saving = GrowthPriorities.rank(village, List.of(HOUSE, FARM), DIET, v -> 0, costs(60, 20),
                Optional.of(HOUSE.id()));

        assertThat(free.getFirst().type()).isEqualTo(FARM);
        assertThat(saving.getFirst().type()).isEqualTo(HOUSE);
        assertThat(saving.getFirst().committed()).isTrue();
    }

    @Test
    void every_type_is_explained_even_those_not_wanted() {
        var ranked = GrowthPriorities.rank(crowdedAndHungry(), List.of(WELL, TOWER, HOUSE), DIET, village -> 1,
                type -> 0, Optional.empty());

        assertThat(ranked).hasSize(3);
        assertThat(ranked.getFirst().type()).isEqualTo(HOUSE);
        assertThat(ranked).filteredOn(r -> r.type() == TOWER).singleElement()
                .satisfies(r -> assertThat(r.holds() && !r.cartographerReady() && !r.wanted()).isTrue());
        assertThat(ranked).filteredOn(r -> r.type() == WELL).singleElement()
                .satisfies(r -> assertThat(r.holds()).isFalse());
    }

    @Test
    void a_building_of_a_higher_level_waits_for_the_village_to_reach_it() {
        var market = FARM.fromLevel(3);
        var village = crowdedAndHungry();

        var locked = GrowthPriorities.rank(village, List.of(market), DIET, any -> 5, type -> 0, Optional.empty());
        village.raiseLevel(3);
        var open = GrowthPriorities.rank(village, List.of(market), DIET, any -> 5, type -> 0, Optional.empty());

        assertThat(locked).singleElement().satisfies(r -> assertThat(r.holds() && !r.unlocked() && !r.wanted()).isTrue());
        assertThat(open).singleElement().satisfies(r -> assertThat(r.unlocked() && r.wanted()).isTrue());
    }
}
