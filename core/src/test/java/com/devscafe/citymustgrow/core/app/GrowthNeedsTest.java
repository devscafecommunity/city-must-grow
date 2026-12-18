package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.app.GrowthNeeds.Considered;
import com.devscafe.citymustgrow.core.app.GrowthNeeds.Ranked;
import com.devscafe.citymustgrow.core.app.GrowthNeeds.Standing;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.economy.Diet;
import com.devscafe.citymustgrow.core.rules.LevelLadder;
import com.devscafe.citymustgrow.core.rules.LevelRule;
import com.devscafe.citymustgrow.core.rules.Need;
import com.devscafe.citymustgrow.core.rules.Metrics;
import com.devscafe.citymustgrow.core.rules.RuleParser;
import com.devscafe.citymustgrow.core.rules.VillageWork;
import com.devscafe.citymustgrow.core.village.Incidents;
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
import java.util.UUID;
import java.util.function.ToLongFunction;
import org.junit.jupiter.api.Test;

class GrowthNeedsTest {

    private static final Diet DIET = new Diet(Map.of(ResourceId.parse("bread"), 4), 2);
    private static final ResourceId TEMPLATE = ResourceId.parse("citymustgrow:hut");
    private static final BuildingType HOUSE = type("house");
    private static final BuildingType FARM = type("farm");
    private static final BuildingType WATCHTOWER = type("watchtower").fromLevel(2);
    private static final BuildingType ARCHER_TOWER = type("archer_tower").fromLevel(3);
    private static final BuildingType MARKET = type("market").fromLevel(2);
    private static final BuildingType WELL = type("well").fromLevel(2);

    private static final Need SHELTER = Need.of("citymustgrow:shelter", 30, "free_homes < 2", "citymustgrow:house");
    private static final Need FOOD = Need.of("citymustgrow:food", 30, "food_days < 3", "citymustgrow:farm");
    private static final Need SECURITY = Need.of("citymustgrow:security", 20, "population >= 2", "citymustgrow:watchtower")
            .answeredBy(List.of(
                    new Need.Answer(WATCHTOWER.id(), RuleParser.condition("buildings.citymustgrow:watchtower < 1")),
                    new Need.Answer(ARCHER_TOWER.id(), RuleParser.condition("buildings.citymustgrow:archer_tower < 1"))));
    /** Presses a little whenever the village is fed, and looks to the next level. */
    private static final Need PROSPERITY = Need.of("citymustgrow:prosperity", 8, "food_days >= 3", "citymustgrow:well")
            .lookingToTheNextLevel();
    private static final LevelLadder LADDER = LevelLadder.of(List.of(
            LevelRule.of(2, "population >= 2"),
            LevelRule.of(3, "population >= 8", "built.citymustgrow:market >= 1", "built.citymustgrow:farm >= 2")),
            VillageProgress::isKnown);

    private static BuildingType type(String name) {
        return new BuildingType(ResourceId.of("citymustgrow", name), Map.of(), List.of(TEMPLATE));
    }

    private static Village village(int population, int homes, long bread) {
        var village = Village.found(new VillageId(new UUID(0, 7)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS),
                "Escolhe", 1L, 0L);
        village.growPopulation(population);
        village.updateHomes(homes);
        village.stockpile().deposit(ResourceId.parse("bread"), bread);
        return village;
    }

    private static Village crowdedAndHungry() {
        return village(4, 4, 0);
    }

    private static ToLongFunction<BuildingType> costs(long house, long farm) {
        return type -> type == HOUSE ? house : type == FARM ? farm : 0;
    }

    private static List<Ranked> rank(Village village, List<Need> needs, ToLongFunction<BuildingType> cost,
                                     Optional<ResourceId> committed) {
        var progression = new Progression(needs, List.of(HOUSE, FARM, WATCHTOWER, ARCHER_TOWER, MARKET, WELL), LADDER);
        return GrowthNeeds.rank(village, progression, DIET, any -> 5, cost, committed);
    }

    private static Ranked only(List<Ranked> ranking, Need need) {
        return ranking.stream().filter(ranked -> ranked.need().equals(need)).findFirst().orElseThrow();
    }

    @Test
    void between_needs_pressing_as_hard_the_cheaper_answer_goes_first() {
        var cheapFarm = rank(crowdedAndHungry(), List.of(SHELTER, FOOD), costs(120, 40), Optional.empty());
        var cheapHouse = rank(crowdedAndHungry(), List.of(SHELTER, FOOD), costs(40, 120), Optional.empty());

        assertThat(cheapFarm).extracting(Ranked::need).containsExactly(FOOD, SHELTER);
        assertThat(cheapHouse).extracting(Ranked::need).containsExactly(SHELTER, FOOD);
    }

    @Test
    void cost_never_turns_the_pressures_around() {
        var pressing = Need.of("citymustgrow:food", 45, "food_days < 3", "citymustgrow:farm");

        var ranking = rank(crowdedAndHungry(), List.of(SHELTER, pressing), costs(0, 100_000), Optional.empty());

        assertThat(ranking.getFirst().need()).isEqualTo(pressing);
        assertThat(ranking.getFirst().score()).isEqualTo(45 - GrowthNeeds.MOST_COST_PENALTY);
    }

    @Test
    void the_village_sticks_to_what_it_is_saving_for_against_a_slightly_better_choice() {
        var fresh = rank(crowdedAndHungry(), List.of(SHELTER, FOOD), costs(100, 40), Optional.empty());
        var saving = rank(crowdedAndHungry(), List.of(SHELTER, FOOD), costs(100, 40), Optional.of(HOUSE.id()));

        assertThat(fresh.getFirst().need()).isEqualTo(FOOD);
        assertThat(saving.getFirst().need()).isEqualTo(SHELTER);
        assertThat(saving.getFirst().committed()).isTrue();
    }

    @Test
    void a_need_presses_harder_as_things_get_worse_and_never_past_the_top() {
        var hunger = FOOD.rising("25 - food_days * 5");
        var absurd = FOOD.rising("1000");

        assertThat(only(rank(village(4, 8, 0), List.of(hunger), costs(0, 0), Optional.empty()), hunger).pressure())
                .isEqualTo(55);
        assertThat(only(rank(village(4, 8, 4), List.of(hunger), costs(0, 0), Optional.empty()), hunger).pressure())
                .isEqualTo(45);
        assertThat(only(rank(village(4, 8, 0), List.of(absurd), costs(0, 0), Optional.empty()), absurd).pressure())
                .isEqualTo(Need.MOST_PRESSURE);
    }

    @Test
    void a_need_that_does_not_hold_does_not_press_and_is_listed_last() {
        var fed = village(4, 4, 100);

        var ranking = rank(fed, List.of(FOOD, SHELTER), costs(0, 0), Optional.empty());

        assertThat(ranking).extracting(Ranked::need).containsExactly(SHELTER, FOOD);
        assertThat(only(ranking, FOOD)).satisfies(food -> assertThat(food.pressure() == 0 && !food.wanted()).isTrue());
    }

    @Test
    void the_ladder_is_walked_in_order_to_the_first_answer_the_village_can_raise() {
        var hamlet = village(4, 8, 100);
        var village = village(4, 8, 100);
        village.raiseLevel(2);
        var watched = village(4, 8, 100);
        watched.raiseLevel(2);
        watched.plan().add(new Lot(WATCHTOWER.id(), new Position(30, 0, 0), 5, 5));
        var town = village(4, 8, 100);
        town.raiseLevel(3);
        town.plan().add(new Lot(WATCHTOWER.id(), new Position(30, 0, 0), 5, 5));

        assertThat(only(rank(hamlet, List.of(SECURITY), costs(0, 0), Optional.empty()), SECURITY))
                .satisfies(ranked -> {
                    assertThat(ranked.wanted()).as("it presses, but nothing is open to a hamlet").isFalse();
                    assertThat(ranked.considered()).containsExactly(
                            new Considered(WATCHTOWER.id(), Standing.LOCKED, false),
                            new Considered(ARCHER_TOWER.id(), Standing.LOCKED, false));
                });
        assertThat(only(rank(village, List.of(SECURITY), costs(0, 0), Optional.empty()), SECURITY).answers())
                .containsExactly(WATCHTOWER);
        assertThat(only(rank(watched, List.of(SECURITY), costs(0, 0), Optional.empty()), SECURITY).considered())
                .containsExactly(new Considered(WATCHTOWER.id(), Standing.NOT_NEEDED, false),
                        new Considered(ARCHER_TOWER.id(), Standing.LOCKED, false));
        assertThat(only(rank(town, List.of(SECURITY), costs(0, 0), Optional.empty()), SECURITY).answers())
                .containsExactly(ARCHER_TOWER);
    }

    @Test
    void an_answer_may_wait_for_a_cartographer_or_have_no_template_or_not_exist() {
        var tower = WATCHTOWER.fromLevel(1).plannedBy(2);
        var bare = new BuildingType(ARCHER_TOWER.id(), Map.of(), List.of());
        var need = SECURITY.answeredBy(List.of(new Need.Answer(tower.id()), new Need.Answer(bare.id()),
                new Need.Answer(ResourceId.parse("citymustgrow:moat"))));
        var progression = new Progression(List.of(need), List.of(tower, bare));

        var apprentice = GrowthNeeds.rank(village(4, 8, 100), progression, DIET, any -> 1, type -> 0, Optional.empty());
        var master = GrowthNeeds.rank(village(4, 8, 100), progression, DIET, any -> 2, type -> 0, Optional.empty());

        assertThat(apprentice.getFirst().considered()).extracting(Considered::standing)
                .containsExactly(Standing.NEEDS_CARTOGRAPHER, Standing.NO_TEMPLATE, Standing.UNKNOWN);
        assertThat(apprentice.getFirst().wanted()).isFalse();
        assertThat(master.getFirst().answers()).containsExactly(tower);
    }

    @Test
    void a_seat_only_the_generator_draws_needs_no_template_and_grows_from_the_town_hall_standing() {
        var hall = new BuildingType(VillageLevel.TOWN_HALL, Map.of(), List.of(ResourceId.parse("minecraft:temple")))
                .upgradingTo(VillageLevel.MANOR);
        var manor = new BuildingType(VillageLevel.MANOR, Map.of(), List.of()).fromLevel(4)
                .generatedAs(new BuildingType.Generated("hall", 2, 0, 19, 21, 15, 17));
        var need = SECURITY.answeredBy(List.of(new Need.Answer(manor.id())));
        var progression = new Progression(List.of(need), List.of(hall, manor));
        var village = village(8, 8, 100);
        village.raiseLevel(4);

        assertThat(GrowthNeeds.rank(village, progression, DIET, any -> 1, type -> 0, Optional.empty()).getFirst().considered())
                .extracting(Considered::standing).containsExactly(Standing.NOT_NEEDED);

        village.plan().add(new Lot(VillageLevel.TOWN_HALL, Position.ORIGIN, 15, 13));

        assertThat(GrowthNeeds.rank(village, progression, DIET, any -> 1, type -> 0, Optional.empty()).getFirst().answers())
                .containsExactly(manor);
    }

    @Test
    void a_need_looking_to_the_next_level_answers_first_with_what_that_level_asks_for_cheapest_first() {
        var village = village(4, 8, 100);
        village.raiseLevel(2);
        village.plan().add(new Lot(FARM.id(), new Position(30, 0, 0), 5, 5));
        ToLongFunction<BuildingType> cost = type -> type == MARKET ? 200 : type == FARM ? 60 : 10;

        var prosperity = only(rank(village, List.of(PROSPERITY), cost, Optional.empty()), PROSPERITY);

        assertThat(prosperity.wanted()).isTrue();
        assertThat(prosperity.considered()).containsExactly(
                new Considered(FARM.id(), Standing.OPEN, true),
                new Considered(MARKET.id(), Standing.OPEN, true),
                new Considered(WELL.id(), Standing.OPEN, false));
        assertThat(prosperity.answers()).containsExactly(FARM, MARKET, WELL);
        assertThat(prosperity.cost()).isEqualTo(60);
    }

    @Test
    void what_the_next_level_asks_for_and_the_village_already_has_or_is_raising_is_not_asked_again() {
        var village = village(4, 8, 100);
        village.raiseLevel(2);
        village.plan().add(new Lot(FARM.id(), new Position(30, 0, 0), 5, 5));
        village.plan().add(new Lot(FARM.id(), new Position(60, 0, 0), 5, 5));
        var market = new Lot(MARKET.id(), new Position(90, 0, 0), 5, 5);
        village.plan().add(market);
        village.startConstruction(new com.devscafe.citymustgrow.core.village.Construction(market, TEMPLATE, 0));

        var prosperity = only(rank(village, List.of(PROSPERITY), costs(0, 0), Optional.empty()), PROSPERITY);

        assertThat(prosperity.answers()).containsExactly(WELL);
    }

    @Test
    void at_the_top_of_the_ladder_only_the_needs_own_answers_are_left() {
        var town = village(4, 8, 100);
        town.raiseLevel(3);

        assertThat(only(rank(town, List.of(PROSPERITY), costs(0, 0), Optional.empty()), PROSPERITY).answers())
                .containsExactly(WELL);
    }

    /** Lamps while it is dark, the wall while it is open: works that are no building, for security. */
    private static final Need WATCHFUL = SECURITY.answeredBy(List.of(
            Need.Answer.work(VillageWork.LAMPS, "dark_spots > 0"),
            new Need.Answer(WATCHTOWER.id(), RuleParser.condition("buildings.citymustgrow:watchtower < 1")),
            Need.Answer.work(VillageWork.WALL, "wall_closed < 1"),
            new Need.Answer(ResourceId.parse("citymustgrow:moat"), RuleParser.condition("population > 0"), true)));

    private static Metrics world(double darkSpots, double wallClosed) {
        return VillageProgress.seen(Map.of(VillageProgress.DARK_SPOTS, () -> darkSpots,
                VillageProgress.WALL_CLOSED, () -> wallClosed));
    }

    private static Ranked watchful(Village village, Metrics world) {
        return only(GrowthNeeds.rank(village, new Progression(List.of(WATCHFUL), List.of(WATCHTOWER), LADDER), DIET, world,
                VillageGrowth.ANY_LEVEL, type -> 0, Optional.empty()), WATCHFUL);
    }

    @Test
    void a_need_answers_with_works_that_are_no_building_alongside_its_building() {
        var village = village(4, 8, 100);
        village.raiseLevel(VillageLevel.TOWN);

        var dark = watchful(village, world(2, 0));

        assertThat(dark.works()).containsExactly(VillageWork.LAMPS, VillageWork.WALL);
        assertThat(dark.answers()).containsExactly(WATCHTOWER);
        assertThat(dark.wanted()).isTrue();
        assertThat(dark.considered()).containsExactly(
                new Considered(VillageWork.LAMPS.id(), Standing.OPEN, false, true),
                new Considered(WATCHTOWER.id(), Standing.OPEN, false),
                new Considered(VillageWork.WALL.id(), Standing.OPEN, false, true),
                new Considered(ResourceId.parse("citymustgrow:moat"), Standing.UNKNOWN, false, true));
        assertThat(watchful(village, world(0, 1)).works()).as("lit and walled").isEmpty();
    }

    @Test
    void a_work_opens_at_its_level_like_a_building() {
        var hamlet = village(4, 8, 100);
        var settled = village(4, 8, 100);
        settled.raiseLevel(VillageLevel.VILLAGE);

        assertThat(watchful(hamlet, world(2, 0)).considered()).extracting(Considered::standing)
                .containsExactly(Standing.LOCKED, Standing.LOCKED, Standing.LOCKED, Standing.UNKNOWN);
        assertThat(watchful(settled, world(2, 0)).works()).as("lamps from a village on, the wall from a town on")
                .containsExactly(VillageWork.LAMPS);
    }

    @Test
    void a_need_with_only_works_to_do_acts_without_taking_the_builders_turn() {
        var village = village(4, 8, 100);
        village.raiseLevel(VillageLevel.TOWN);
        village.plan().add(new Lot(WATCHTOWER.id(), new Position(30, 0, 0), 5, 5));

        var walling = watchful(village, world(0, 0));

        assertThat(walling.works()).containsExactly(VillageWork.WALL);
        assertThat(walling.wanted()).as("no building to raise").isFalse();
        assertThat(walling.acts()).isTrue();
    }

    @Test
    void the_works_a_village_does_are_those_of_the_needs_that_press() {
        var progression = new Progression(List.of(WATCHFUL, SHELTER), List.of(WATCHTOWER, HOUSE), LADDER);
        var town = village(4, 8, 100);
        town.raiseLevel(VillageLevel.TOWN);
        var empty = village(1, 8, 100);
        empty.raiseLevel(VillageLevel.TOWN);

        assertThat(GrowthNeeds.ordered(town, progression, DIET, world(1, 0)))
                .containsExactlyInAnyOrder(VillageWork.LAMPS, VillageWork.WALL);
        assertThat(GrowthNeeds.ordered(town, progression, DIET, world(0, 1))).isEmpty();
        assertThat(GrowthNeeds.ordered(empty, progression, DIET, world(1, 0))).as("security does not press on one villager")
                .isEmpty();
        assertThat(GrowthNeeds.ordered(town, progression, DIET, VillageProgress.NOTHING_SEEN))
                .as("nobody watching: nothing seen dark, no wall seen").containsExactly(VillageWork.WALL);
    }

    @Test
    void what_threatened_the_village_lately_makes_its_need_press_harder() {
        var need = SECURITY.rising("hostiles_seen * 2 + villagers_killed * 10");
        var quiet = village(4, 8, 100);
        var attacked = village(4, 8, 100);
        attacked.witness(Incidents.Kind.HOSTILES_SEEN, 3);
        attacked.witness(Incidents.Kind.VILLAGERS_KILLED, 1);

        assertThat(only(rank(quiet, List.of(need), costs(0, 0), Optional.empty()), need).pressure()).isEqualTo(20);
        assertThat(only(rank(attacked, List.of(need), costs(0, 0), Optional.empty()), need).pressure()).isEqualTo(36);
    }

    @Test
    void a_building_others_are_improved_into_is_an_answer_only_while_one_of_them_stands() {
        var improved = type("improved_house");
        var house = HOUSE.upgradingTo(improved.id());
        var need = SHELTER.answeredBy(List.of(new Need.Answer(house.id()), new Need.Answer(improved.id())));
        var progression = new Progression(List.of(need), List.of(house, improved), LADDER);
        var village = crowdedAndHungry();

        var before = GrowthNeeds.rank(village, progression, DIET, any -> 5, type -> 0, Optional.empty()).getFirst();
        village.plan().add(new Lot(house.id(), new Position(10, 64, 10), 5, 5));
        var after = GrowthNeeds.rank(village, progression, DIET, any -> 5, type -> 0, Optional.empty()).getFirst();

        assertThat(progression.improvedFrom(improved.id())).containsExactly(house.id());
        assertThat(progression.improvedFrom(house.id())).isEmpty();
        assertThat(before.considered()).containsExactly(new Considered(house.id(), Standing.OPEN, false),
                new Considered(improved.id(), Standing.NOT_NEEDED, false));
        assertThat(before.answers()).containsExactly(house);
        assertThat(after.answers()).containsExactly(house, improved);
    }

    @Test
    void a_building_never_upgrades_to_itself() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> HOUSE.upgradingTo(HOUSE.id()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void a_village_with_the_people_for_its_next_level_raises_what_that_level_asks_before_another_house() {
        // Level 2, settlers camping: shelter presses as hard as ever, and a house is the cheaper answer.
        var ready = village(10, 6, 100);
        ready.setLevel(2);
        var short_ = village(5, 3, 100);
        short_.setLevel(2);
        var needs = List.of(SHELTER, PROSPERITY);

        var climbing = rank(ready, needs, type -> type == MARKET ? 200 : 40, Optional.empty());
        var growing = rank(short_, needs, type -> type == MARKET ? 200 : 40, Optional.empty());

        assertThat(climbing.getFirst().need()).isEqualTo(PROSPERITY);
        assertThat(climbing.getFirst().climbing()).isTrue();
        assertThat(climbing.getFirst().climbs(MARKET.id())).isTrue();
        assertThat(climbing.getFirst().climbs(WELL.id())).isFalse();
        assertThat(growing.getFirst().need()).isEqualTo(SHELTER);
        assertThat(growing).noneMatch(Ranked::climbing);
    }

    @Test
    void a_village_saves_for_what_its_next_level_asks_rather_than_build_another_house_meanwhile() {
        var village = village(10, 6, 100);
        village.setLevel(2);
        village.stockpile().deposit(ResourceId.parse("oak_log"), 50);
        var progression = new Progression(List.of(SHELTER, PROSPERITY), List.of(HOUSE, FARM, WATCHTOWER, ARCHER_TOWER, MARKET,
                WELL), LADDER);
        var tried = new java.util.ArrayList<ResourceId>();

        var attempts = VillageGrowth.grow(village, progression, DIET, any -> 5,
                new VillageGrowth.Weighing(type -> type == MARKET ? 200 : 40, Optional.empty()),
                (target, type, template) -> {
                    tried.add(type.id());
                    return type == HOUSE ? ConstructionService.Outcome.STARTED : ConstructionService.Outcome.CANNOT_AFFORD;
                });

        // The cheapest the next level asks (its second farm) is what it saves for: no house meanwhile.
        assertThat(tried).containsExactly(FARM.id());
        assertThat(attempts).extracting(VillageGrowth.Attempt::outcome).containsExactly(ConstructionService.Outcome.CANNOT_AFFORD);
    }

    @Test
    void the_next_level_asking_nothing_of_the_people_or_none_above_is_never_ready() {
        var progression = new Progression(List.of(), List.of(), LADDER);
        var hamlet = village(10, 10, 100);
        var top = village(100, 100, 100);
        top.setLevel(3);

        assertThat(GrowthNeeds.ready(hamlet, progression, com.devscafe.citymustgrow.core.rules.VillageMetrics.of(hamlet, DIET)))
                .isTrue();
        assertThat(GrowthNeeds.ready(top, progression, com.devscafe.citymustgrow.core.rules.VillageMetrics.of(top, DIET))).isFalse();
        var noPeople = new Progression(List.of(), List.of(), LevelLadder.of(List.of(LevelRule.of(2, "built.citymustgrow:market >= 1")),
                VillageProgress::isKnown));
        assertThat(GrowthNeeds.ready(hamlet, noPeople, com.devscafe.citymustgrow.core.rules.VillageMetrics.of(hamlet, DIET)))
                .isFalse();
    }
}
