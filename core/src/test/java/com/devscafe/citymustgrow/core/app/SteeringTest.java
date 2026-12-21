package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.app.VillageGrowth.Attempt;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.cartography.Orders;
import com.devscafe.citymustgrow.core.cartography.Pin;
import com.devscafe.citymustgrow.core.cartography.Use;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.rules.Need;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SteeringTest {

    private static final Diet DIET = new Diet(Map.of(ResourceId.parse("bread"), 4), 2);
    private static final BuildingType HOUSE = new BuildingType(ResourceId.parse("citymustgrow:house"), Map.of(),
            List.of(ResourceId.parse("citymustgrow:hut")));
    private static final BuildingType FARM = new BuildingType(ResourceId.parse("citymustgrow:farm"), Map.of(),
            List.of(ResourceId.parse("citymustgrow:field")));
    private static final BuildingType FORGE = new BuildingType(ResourceId.parse("citymustgrow:forge"), Map.of(),
            List.of(ResourceId.parse("citymustgrow:smithy")));
    private static final BuildingType TOWER = new BuildingType(ResourceId.parse("citymustgrow:tower"), Map.of(),
            List.of(ResourceId.parse("citymustgrow:hut"))).plannedBy(2);

    private static final Need SHELTER = Need.of("citymustgrow:shelter", 10, "free_homes < 2", "citymustgrow:house");
    private static final Need FOOD = Need.of("citymustgrow:food", 8, "food_days < 3", "citymustgrow:farm");
    /** Never pressing: its forge is allowed, but the village would not build it of itself. */
    private static final Need TRADES = Need.of("citymustgrow:trades", 5, "population > 1000", "citymustgrow:forge");
    private static final Need WATCH = Need.of("citymustgrow:watch", 50, "population >= 2", "citymustgrow:tower");
    private static final Progression PROGRESSION = new Progression(List.of(SHELTER, FOOD, TRADES, WATCH),
            List.of(HOUSE, FARM, FORGE, TOWER));

    private final List<ResourceId> tried = new ArrayList<>();

    private static Village crowded() {
        var village = Village.found(new VillageId(new UUID(0, 7)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "Mandada", 1L, 0L);
        village.growPopulation(4);
        village.updateHomes(4); // no free beds, no food
        return village;
    }

    private VillageGrowth.Starter answering(Outcome... outcomes) {
        var queue = new ArrayList<>(List.of(outcomes));
        return (village, type, template) -> {
            tried.add(type.id());
            return queue.isEmpty() ? Outcome.STARTED : queue.removeFirst();
        };
    }

    private static List<GrowthNeeds.Ranked> ranking(Village village) {
        return GrowthNeeds.rank(village, PROGRESSION, DIET, VillageGrowth.ANY_LEVEL, type -> 0, Optional.empty());
    }

    @Test
    void what_may_be_pinned_is_every_open_building_of_the_needs_pressing_or_not_but_none_the_cartographer_cannot_site() {
        var pinnable = Steering.pinnable(GrowthNeeds.rank(crowded(), PROGRESSION, DIET, village -> 1, type -> 0, Optional.empty()));

        assertThat(pinnable).containsExactlyInAnyOrder(HOUSE.id(), FARM.id(), FORGE.id());
    }

    @Test
    void the_pinned_building_is_tried_before_what_the_needs_ask_and_nothing_else_once_it_starts() {
        var orders = Orders.NONE.withPin(Optional.of(Pin.of(FORGE.id())));

        var attempts = Steering.grow(crowded(), PROGRESSION, DIET, VillageGrowth.ANY_LEVEL, VillageGrowth.Weighing.NEED_ONLY, orders,
                answering(Outcome.STARTED));

        assertThat(attempts).extracting(Attempt::building).containsExactly(FORGE.id());
        assertThat(tried).containsExactly(FORGE.id());
    }

    @Test
    void the_village_saves_for_its_pinned_building_rather_than_build_another() {
        var orders = Orders.NONE.withPin(Optional.of(Pin.of(FORGE.id())));

        var attempts = Steering.grow(crowded(), PROGRESSION, DIET, VillageGrowth.ANY_LEVEL, VillageGrowth.Weighing.NEED_ONLY, orders,
                answering(Outcome.CANNOT_AFFORD));

        assertThat(attempts).extracting(Attempt::outcome).containsExactly(Outcome.CANNOT_AFFORD);
    }

    @Test
    void a_pinned_building_with_no_room_gives_way_to_the_needs() {
        var orders = Orders.NONE.withPin(Optional.of(Pin.of(FORGE.id())));

        var attempts = Steering.grow(crowded(), PROGRESSION, DIET, VillageGrowth.ANY_LEVEL, VillageGrowth.Weighing.NEED_ONLY, orders,
                answering(Outcome.NO_ROOM, Outcome.STARTED));

        assertThat(attempts).extracting(Attempt::building).containsExactly(FORGE.id(), TOWER.id());
    }

    @Test
    void a_pin_the_growth_does_not_allow_now_is_left_waiting() {
        var orders = Orders.NONE.withPin(Optional.of(Pin.of(TOWER.id())));

        var attempts = Steering.grow(crowded(), PROGRESSION, DIET, village -> 1, VillageGrowth.Weighing.NEED_ONLY, orders,
                answering(Outcome.STARTED));

        assertThat(tried).doesNotContain(TOWER.id());
        assertThat(attempts).extracting(Attempt::building).containsExactly(HOUSE.id());
    }

    @Test
    void the_needs_are_weighed_in_the_governor_s_order_and_those_that_do_not_press_still_come_last() {
        var village = crowded();
        var order = List.of(TRADES.id(), FOOD.id(), SHELTER.id(), WATCH.id());

        var ordered = Steering.ordered(ranking(village), order);

        assertThat(ordered).extracting(ranked -> ranked.need().id()).containsExactly(FOOD.id(), SHELTER.id(), WATCH.id(), TRADES.id());
        assertThat(Steering.ordered(ranking(village), List.of())).isEqualTo(ranking(village));
        assertThat(Steering.needs(ranking(village), List.of(SHELTER.id()))).first().isEqualTo(SHELTER.id());

        var attempts = Steering.grow(village, PROGRESSION, DIET, VillageGrowth.ANY_LEVEL, VillageGrowth.Weighing.NEED_ONLY,
                Orders.NONE.withFirst(order), answering(Outcome.STARTED));
        assertThat(attempts).extracting(Attempt::building).containsExactly(FARM.id());
    }

    @Test
    void nothing_is_tried_while_the_builders_are_all_busy() {
        var village = crowded();
        village.startConstruction(new com.devscafe.citymustgrow.core.village.Construction(
                new com.devscafe.citymustgrow.core.village.Lot(HOUSE.id(), new Position(20, 64, 20), 5, 5), HOUSE.id(), 0));

        assertThat(Steering.grow(village, PROGRESSION, DIET, VillageGrowth.ANY_LEVEL, VillageGrowth.Weighing.NEED_ONLY,
                Orders.NONE.withPin(Optional.of(Pin.of(FORGE.id()))), answering())).isEmpty();
    }

    @Test
    void a_building_is_for_what_its_need_says_and_for_the_whole_village_otherwise() {
        var progression = new Progression(List.of(SHELTER, FOOD, Need.of("citymustgrow:trades", 5, "population > 1", "citymustgrow:forge"),
                WATCH), List.of(HOUSE, FARM, FORGE, TOWER));

        assertThat(Uses.of(progression, HOUSE.id())).isEqualTo(Use.RESIDENTIAL);
        assertThat(Uses.of(progression, FARM.id())).isEqualTo(Use.FARMLAND);
        assertThat(Uses.of(progression, FORGE.id())).isEqualTo(Use.WORKSHOP);
        assertThat(Uses.of(progression, TOWER.id())).isEqualTo(Use.CIVIC);
        assertThat(Uses.of(progression, ResourceId.parse("citymustgrow:nothing"))).isEqualTo(Use.CIVIC);
    }
}
