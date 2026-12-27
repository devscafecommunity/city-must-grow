package com.devscafe.citymustgrow.common.content;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.building.LevelGrowth;
import com.devscafe.citymustgrow.core.app.RoadBridges;
import com.devscafe.citymustgrow.core.app.RoadDressings;
import com.devscafe.citymustgrow.core.app.VillageProgress;
import com.devscafe.citymustgrow.core.network.Road;
import com.devscafe.citymustgrow.core.network.RoadGround;
import com.devscafe.citymustgrow.core.network.RoadPlanner;
import com.devscafe.citymustgrow.core.network.RoadPoint;
import com.devscafe.citymustgrow.core.rules.LevelRule;
import com.devscafe.citymustgrow.core.rules.Need;
import com.devscafe.citymustgrow.core.rules.VillageWork;
import com.devscafe.citymustgrow.core.structure.RoadColumn;
import com.devscafe.citymustgrow.core.structure.RoadDresser;
import com.devscafe.citymustgrow.core.structure.RoadGrade;
import com.devscafe.citymustgrow.core.village.Storage;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.app.GrowthNeeds;
import com.devscafe.citymustgrow.core.app.VillageGrowth;
import com.devscafe.citymustgrow.core.app.WallPiece;
import com.devscafe.citymustgrow.core.app.WallPieces;
import com.devscafe.citymustgrow.core.building.BuildingType;
import com.devscafe.citymustgrow.core.defense.DefenseSettings;
import com.devscafe.citymustgrow.core.defense.GuardRecruitment;
import com.devscafe.citymustgrow.core.defense.WallPlan;
import com.devscafe.citymustgrow.core.defense.Walls;
import com.devscafe.citymustgrow.core.economy.DefaultEconomy;
import com.devscafe.citymustgrow.core.economy.JobDefinition;
import com.devscafe.citymustgrow.core.economy.MaterialKey;
import com.devscafe.citymustgrow.core.economy.Yield;
import com.devscafe.citymustgrow.core.network.NetworkSettings;
import com.devscafe.citymustgrow.core.rules.DefaultRules;
import com.devscafe.citymustgrow.core.structure.BridgeGenerator;
import com.devscafe.citymustgrow.core.structure.ChurchGenerator;
import com.devscafe.citymustgrow.core.structure.GarrisonGenerator;
import com.devscafe.citymustgrow.core.structure.HallGenerator;
import com.devscafe.citymustgrow.core.structure.HouseGenerator;
import com.devscafe.citymustgrow.core.structure.Palettes;
import com.devscafe.citymustgrow.core.structure.StorehouseGenerator;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.structure.WatchtowerGenerator;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import org.junit.jupiter.api.Test;

/** The JSON shipped in the mod loads cleanly through vanilla and matches the reference content. */
class ShippedContentTest {

    private static WorldContent loadShipped(List<String> problems) throws URISyntaxException {
        var anyFile = ShippedContentTest.class.getResource("/data/minecraft/citymustgrow/job/farmer.json");
        var root = Path.of(anyFile.toURI()).getParent().getParent().getParent().getParent().getParent();
        var pack = new PathPackResources(new PackLocationInfo("citymustgrow", Component.literal("test"),
                PackSource.BUILT_IN, Optional.empty()), root);
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(pack))) {
            return ContentLoader.load(resources, 2, problems::add);
        }
    }

    @Test
    void loads_without_problems() throws URISyntaxException {
        var problems = new ArrayList<String>();

        loadShipped(problems);

        assertThat(problems).isEmpty();
    }

    @Test
    void economy_matches_the_reference_economy() throws URISyntaxException {
        var economy = loadShipped(new ArrayList<>()).economy();
        var reference = DefaultEconomy.create();

        assertThat(economy.jobs()).containsExactlyInAnyOrderElementsOf(reference.jobs().stream()
                .map(job -> new JobDefinition(job.job(), job.weight(),
                        job.yields().stream().sorted(Comparator.comparing(Yield::resource)).toList(), job.finds()))
                .toList());
        assertThat(economy.diet().nutrition()).isEqualTo(reference.diet().nutrition());
    }

    @Test
    void rules_match_the_reference_rules() throws URISyntaxException {
        assertThat(loadShipped(new ArrayList<>()).rules().rules()).isEqualTo(DefaultRules.book().rules());
    }

    private static final ResourceId HOUSE = ResourceId.parse("citymustgrow:house");
    private static final ResourceId FARM = ResourceId.parse("citymustgrow:farm");
    private static final ResourceId STOREHOUSE = ResourceId.parse("citymustgrow:storehouse");
    private static final ResourceId WELL = ResourceId.parse("citymustgrow:well");
    private static final ResourceId WATCHTOWER = ResourceId.parse("citymustgrow:watchtower");
    private static final ResourceId ARCHER_TOWER = ResourceId.parse("citymustgrow:archer_tower");
    private static final ResourceId MARKET = ResourceId.parse("citymustgrow:market");
    private static final ResourceId TOWN_HALL = ResourceId.parse("citymustgrow:town_hall");
    private static final ResourceId GARRISON = ResourceId.parse("citymustgrow:garrison");
    private static final ResourceId BUILDERS_WORKSHOP = ResourceId.parse("citymustgrow:builders_workshop");
    /** The families of workshops of the trades, their first grades in the order the trades need raises them. */
    private static final List<ResourceId> WORKSHOPS = java.util.stream.Stream.of("builders_workshop", "fletcher", "forge",
            "mason", "farmstead", "fisher", "inn", "lodge", "stables")
            .map(path -> ResourceId.parse("citymustgrow:" + path)).toList();

    private static BuildingType building(WorldContent content, ResourceId id) {
        return content.buildings().stream().filter(type -> type.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void no_building_of_a_village_is_raised_from_a_vanilla_village_piece() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());

        for (var type : content.buildings()) {
            for (var landscape : Landscape.values()) {
                assertThat(type.templatesFor(landscape)).as(type.id() + " in " + landscape)
                        .noneMatch(template -> template.path().startsWith("village/"));
            }
        }
        // What the vanilla village gave them before, the generator draws now.
        for (var id : List.of(HOUSE, FARM, WELL, MARKET, IMPROVED_HOUSE, TWO_STOREY_HOUSE)) {
            assertThat(building(content, id).generated()).as(id.toString()).isPresent();
        }
    }

    @Test
    void the_shipped_styles_dress_jungle_swamp_badlands_and_cherry_villages() throws URISyntaxException, java.io.IOException {
        var root = java.nio.file.Path.of(getClass().getResource("/data/citymustgrow/citymustgrow/style").toURI());
        try (var files = java.nio.file.Files.list(root)) {
            var names = files.map(path -> path.getFileName().toString()).sorted().toList();
            assertThat(names).containsExactly("badlands.json", "cherry.json", "jungle.json", "swamp.json");
        }
    }

    @Test
    void a_crowded_village_needs_a_house_first_and_a_hungry_one_a_farm() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var diet = content.economy().diet();

        // Fed and with its farm: housing comes next (food would come before it).
        var crowded = withTownHall(withFarms(village(4, 4, 100), 1));
        var hungry = withTownHall(village(2, 6, 0));

        assertThat(VillageGrowth.needs(crowded, content.progression(), diet)).extracting(BuildingType::id)
                .startsWith(HOUSE);
        assertThat(VillageGrowth.needs(hungry, content.progression(), diet)).extracting(BuildingType::id)
                .containsExactly(FARM);
    }

    @Test
    void farms_are_needed_when_food_runs_low_or_there_are_too_few_for_the_population() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var diet = content.economy().diet();

        var hungryWithAFarm = withTownHall(withFarms(village(2, 6, 0), 1));
        var fedButBig = withAlreadySettledBuildings(withFarms(village(8, 12, 1_000), 1));
        var fedWithFarms = withAlreadySettledBuildings(withFarms(village(8, 12, 1_000), 2));

        assertThat(VillageGrowth.needs(hungryWithAFarm, content.progression(), diet)).extracting(BuildingType::id)
                .containsExactly(FARM);
        assertThat(VillageGrowth.needs(fedButBig, content.progression(), diet)).extracting(BuildingType::id)
                .containsExactly(FARM);
        assertThat(VillageGrowth.needs(fedWithFarms, content.progression(), diet)).isEmpty();
    }

    @Test
    void a_walled_town_of_eight_raises_an_archer_tower_and_one_more_every_sixteen() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var diet = content.economy().diet();

        var small = withTownHall(withFarms(village(7, 12, 1_000), 2));
        small.raiseLevel(VillageLevel.WALLED_TOWN);
        var town = withTownHall(withFarms(village(8, 12, 1_000), 2));
        town.raiseLevel(VillageLevel.TOWN);
        var eight = withTownHall(withFarms(village(8, 12, 1_000), 2));
        eight.raiseLevel(VillageLevel.WALLED_TOWN);
        var guarded = withAlreadySettledBuildings(withFarms(village(8, 12, 1_000), 2));

        // Security is what asks for it; a walled town of seven would still raise one, as a work of
        // prosperity, because the city it wants to be asks for an archer tower.
        assertThat(answersTo(content, small, "security")).doesNotContain(ARCHER_TOWER);
        assertThat(VillageGrowth.needs(town, content.progression(), diet)).extracting(BuildingType::id)
                .doesNotContain(ARCHER_TOWER);
        assertThat(answersTo(content, eight, "security")).containsExactly(WATCHTOWER, ARCHER_TOWER);
        assertThat(VillageGrowth.needs(guarded, content.progression(), diet)).extracting(BuildingType::id)
                .doesNotContain(ARCHER_TOWER);
        assertThat(content.buildings()).filteredOn(type -> type.id().equals(ARCHER_TOWER)).singleElement()
                .extracting(BuildingType::placement).isEqualTo(com.devscafe.citymustgrow.core.village.Placement.EDGE);
    }

    @Test
    void a_village_pressed_for_room_builds_another_storehouse_for_every_eight_villagers() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var diet = content.economy().diet();
        var roomy = withAlreadySettledBuildings(withFarms(village(8, 12, 1_000), 2));
        var pressed = full(withAlreadySettledBuildings(withFarms(village(8, 12, 1_000), 2)), "cobblestone", "oak_log");
        var onePile = full(withAlreadySettledBuildings(withFarms(village(8, 12, 1_000), 2)), "cobblestone");
        var few = full(withAlreadySettledBuildings(withFarms(village(7, 12, 1_000), 2)), "cobblestone", "oak_log");

        assertThat(VillageGrowth.needs(roomy, content.progression(), diet)).extracting(BuildingType::id).doesNotContain(STOREHOUSE);
        assertThat(VillageGrowth.needs(pressed, content.progression(), diet)).extracting(BuildingType::id).contains(STOREHOUSE);
        assertThat(VillageGrowth.needs(onePile, content.progression(), diet)).extracting(BuildingType::id).doesNotContain(STOREHOUSE);
        assertThat(VillageGrowth.needs(few, content.progression(), diet)).extracting(BuildingType::id).doesNotContain(STOREHOUSE);
    }

    /** The village with its stock of these goods at capacity. */
    private static Village full(Village village, String... goods) {
        for (var good : goods) {
            village.stockpile().deposit(ResourceId.parse(good), com.devscafe.citymustgrow.core.village.Storage.capacity(village));
        }
        return village;
    }

    @Test
    void a_settled_village_builds_its_town_hall_before_anything_else() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());

        var crowdedAndHungry = village(4, 4, 0);

        assertThat(VillageGrowth.needs(crowdedAndHungry, content.progression(), content.economy().diet()))
                .extracting(BuildingType::id).startsWith(TOWN_HALL);
        assertThat(VillageGrowth.needs(withTownHall(crowdedAndHungry), content.progression(), content.economy().diet()))
                .extracting(BuildingType::id).doesNotContain(TOWN_HALL);
    }

    @Test
    void a_fed_village_with_spare_beds_and_enough_farms_needs_nothing() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());

        var settled = village(0, 4, 100);

        assertThat(VillageGrowth.needs(settled, content.progression(), content.economy().diet())).isEmpty();
    }

    @Test
    void village_style_blocks_are_paid_in_what_villages_produce() throws URISyntaxException {
        var materials = loadShipped(new ArrayList<>()).materials();
        var cobblestone = MaterialKey.parse("minecraft:cobblestone");

        for (var stone : List.of("smooth_sandstone", "cut_sandstone", "sandstone_slab", "sandstone_stairs",
                "sandstone_wall", "terracotta", "white_terracotta", "red_terracotta", "packed_ice", "blue_ice")) {
            assertThat(materials.costOf(Map.of(ResourceId.parse(stone), 4L))).as(stone).containsKey(cobblestone);
        }
        assertThat(materials.costOf(Map.of(ResourceId.parse("glass_pane"), 3L))).as("glass")
                .containsKey(MaterialKey.parse("minecraft:coal"));
        assertThat(materials.costOf(Map.of(ResourceId.parse("composter"), 1L))).as("composter")
                .containsKey(MaterialKey.parse("#minecraft:logs"));
    }

    @Test
    void natural_ground_and_crops_are_free_on_purpose() throws URISyntaxException {
        var materials = loadShipped(new ArrayList<>()).materials();

        for (var free : List.of("dirt", "grass_block", "sand", "farmland", "wheat_seeds", "snow", "white_wool")) {
            assertThat(materials.perItem()).as(free).containsEntry(ResourceId.parse(free), Map.of());
        }
    }

    @Test
    void shipped_defense_settings_match_the_hardcoded_defaults() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());

        assertThat(content.defense()).isEqualTo(DefenseSettings.defaults());
        assertThat(content.recruitment()).isEqualTo(GuardRecruitment.defaults());
    }

    @Test
    void shipped_network_settings_match_the_hardcoded_defaults() throws URISyntaxException {
        assertThat(loadShipped(new ArrayList<>()).network()).isEqualTo(NetworkSettings.defaults());
    }

    @Test
    void the_shipped_windfall_table_is_a_modest_one_and_every_shipped_chain_is_a_workshop_s() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());

        // No chain runs on the abstract workforce: what is made, a workshop's craftsmen make.
        assertThat(content.crafts().chains()).allMatch(chain -> chain.workshop().isPresent());
        var windfalls = content.windfalls();
        assertThat(windfalls.entries()).extracting(entry -> entry.good().toString())
                .containsExactlyInAnyOrder("minecraft:iron_ingot", "minecraft:emerald", "minecraft:gold_ingot", "minecraft:diamond");
        assertThat(windfalls.cooldownDays()).isEqualTo(3);
        assertThat(windfalls.guaranteeDays()).isEqualTo(30);
        assertThat(windfalls.villagePerWeek()).isEqualTo(1);
        // The rarest good is the least likely.
        assertThat(windfalls.entries().stream().min(java.util.Comparator.comparingInt(
                com.devscafe.citymustgrow.core.network.Windfalls.Entry::weight)).orElseThrow().good())
                .isEqualTo(ResourceId.parse("diamond"));
    }

    private static Village withFarms(Village village, int farms) {
        for (int i = 0; i < farms; i++) {
            village.plan().add(new Lot(FARM, new Position(20 * i, 64, 40), 7, 9));
        }
        return village;
    }

    /** Pretends the village already has its town hall, so it is not the pending need: it is a village. */
    private static Village withTownHall(Village village) {
        village.plan().add(new Lot(TOWN_HALL, new Position(-600, 64, -600), 1, 1));
        village.raiseLevel(VillageLevel.VILLAGE);
        return village;
    }

    /**
     * Pretends the village already has a storehouse, a well, a watchtower, a market, an archer tower,
     * a town hall and a workshop of each trade, so none is a pending need: a walled town.
     */
    private static Village withAlreadySettledBuildings(Village village) {
        village.plan().add(new Lot(STOREHOUSE, new Position(-100, 64, -100), 1, 1));
        village.plan().add(new Lot(WELL, new Position(-200, 64, -200), 1, 1));
        village.plan().add(new Lot(WATCHTOWER, new Position(-300, 64, -300), 1, 1));
        village.plan().add(new Lot(MARKET, new Position(-400, 64, -400), 1, 1));
        // Its town hall long since grown into a manor (the town hall too: VillageLevel.SEATS).
        village.plan().add(new Lot(VillageLevel.MANOR, new Position(-500, 64, -500), 1, 1));
        village.plan().add(new Lot(ARCHER_TOWER, new Position(-600, 64, -600), 1, 1));
        // And a workshop of every trade at its last grade, so the trades press for nothing.
        for (int i = 0; i < WORKSHOPS.size(); i++) {
            village.plan().add(new Lot(com.devscafe.citymustgrow.core.building.Grades.of(WORKSHOPS.get(i), 3),
                    new Position(-700 - 20 * i, 64, -700), 1, 1));
        }
        village.raiseLevel(VillageLevel.WALLED_TOWN);
        return village;
    }

    private static Village village(int population, int homes, long bread) {
        var village = Village.found(new VillageId(new UUID(0, 9)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS),
                "Teste", 1L, 0L);
        village.growPopulation(population);
        village.updateHomes(homes);
        village.stockpile().deposit(ResourceId.parse("bread"), bread);
        return village;
    }

    @Test
    void a_hamlet_wants_only_its_town_hall_then_food_comes_before_housing() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var diet = content.economy().diet();

        var hungryAndCrowded = village(4, 4, 0);

        assertThat(VillageGrowth.needs(hungryAndCrowded, content.progression(), diet)).extracting(BuildingType::id)
                .containsExactly(TOWN_HALL);
        assertThat(VillageGrowth.needs(withTownHall(hungryAndCrowded), content.progression(), diet)).extracting(BuildingType::id)
                .startsWith(FARM, HOUSE);
        assertThat(content.buildings()).filteredOn(BuildingType::blocking).extracting(BuildingType::id)
                .containsExactly(TOWN_HALL);
    }

    @Test
    void the_shipped_levels_lead_a_hamlet_to_a_town_and_every_building_opens_on_the_way() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var diet = content.economy().diet();
        var village = village(8, 12, 1_000);

        assertThat(content.levels().top()).isEqualTo(VillageLevel.CAPITAL);
        assertThat(content.buildings()).allMatch(type -> type.level() <= content.levels().top());
        assertThat(content.buildings()).filteredOn(type -> type.level() == VillageLevel.HAMLET).extracting(BuildingType::id)
                .containsExactly(TOWN_HALL);
        assertThat(VillageProgress.advance(village, content.levels(), diet, VillageProgress.NOTHING_SEEN)).isEmpty();

        village.plan().add(new Lot(TOWN_HALL, new Position(-600, 64, -600), 1, 1));

        assertThat(VillageProgress.advance(village, content.levels(), diet, VillageProgress.NOTHING_SEEN))
                .hasValue(VillageLevel.VILLAGE);
        assertThat(VillageProgress.missing(village, content.levels(), diet, VillageProgress.NOTHING_SEEN))
                .extracting(LevelRule.Requirement::text)
                .containsExactly("built.citymustgrow:storehouse >= 1", "built.citymustgrow:farm >= 2",
                        "built.citymustgrow:builders_workshop >= 1");

        village.plan().add(new Lot(STOREHOUSE, new Position(-100, 64, -100), 1, 1));
        village.plan().add(new Lot(BUILDERS_WORKSHOP, new Position(-150, 64, -150), 1, 1));
        withFarms(village, 2);

        assertThat(VillageProgress.advance(village, content.levels(), diet, VillageProgress.NOTHING_SEEN))
                .hasValue(VillageLevel.TOWN);
        assertThat(VillageGrowth.needs(village, content.progression(), diet)).extracting(BuildingType::id)
                .contains(MARKET, WELL, WATCHTOWER).doesNotContain(ARCHER_TOWER);
        assertThat(VillageProgress.missing(village, content.levels(), diet, VillageProgress.NOTHING_SEEN))
                .extracting(LevelRule.Requirement::text)
                .containsExactly("population >= 16", "built.citymustgrow:market >= 1", "built.citymustgrow:well >= 1",
                        "guards >= 4", "wall_closed >= 1", "built.citymustgrow:forge >= 1", "built.citymustgrow:mason >= 1");
    }

    @Test
    void the_trades_raise_a_workshop_of_each_one_at_a_time_as_the_village_grows_and_its_level_opens_them()
            throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());

        // Every workshop is drawn by its family's generator, with a bed, in three grades: each grade
        // the next one's, grown where it stands, a level later.
        for (var family : WORKSHOPS) {
            for (int grade = 1; grade <= 3; grade++) {
                var type = building(content, com.devscafe.citymustgrow.core.building.Grades.of(family, grade));
                int at = grade;
                assertThat(type.generated()).as(type.id().toString()).hasValueSatisfying(asked -> {
                    assertThat(asked.type()).isEqualTo(family.path());
                    assertThat(asked.floors()).isEqualTo(at);
                    assertThat(asked.beds()).isEqualTo(1);
                });
                assertThat(type.level()).as(type.id().toString()).isEqualTo(building(content, family).level() + grade - 1);
                assertThat(type.upgradesTo()).as(type.id().toString())
                        .isEqualTo(grade < 3 ? Optional.of(com.devscafe.citymustgrow.core.building.Grades.of(family, grade + 1))
                                : Optional.empty());
            }
        }
        // A village with its hall and fed: the builder's workshop first.
        var village = withTownHall(withFarms(village(6, 12, 1_000), 2));
        village.raiseLevel(VillageLevel.VILLAGE);
        assertThat(answersTo(content, village, "trades")).containsExactly(BUILDERS_WORKSHOP);
        village.plan().add(new Lot(BUILDERS_WORKSHOP, new Position(-150, 64, -150), 1, 1));
        // Six people are too few for a fletcher; eight are not.
        assertThat(answersTo(content, village, "trades")).isEmpty();
        village.growPopulation(2);
        assertThat(answersTo(content, village, "trades")).containsExactly(WORKSHOPS.get(1));
        // The forge needs a town, whatever the people.
        village.plan().add(new Lot(WORKSHOPS.get(1), new Position(-170, 64, -170), 1, 1));
        village.growPopulation(10);
        assertThat(answersTo(content, village, "trades")).isEmpty();
        village.raiseLevel(VillageLevel.TOWN);
        // The first of the ladder is what it raises; the second grade of the builder's workshop
        // (built at a town) is asked once there are people for it, a forge's second grade waits for
        // a walled town.
        assertThat(answersTo(content, village, "trades")).first().isEqualTo(WORKSHOPS.get(2));
        var buildersSecond = com.devscafe.citymustgrow.core.building.Grades.of(BUILDERS_WORKSHOP, 2);
        assertThat(answersTo(content, village, "trades")).contains(buildersSecond)
                .doesNotContain(com.devscafe.citymustgrow.core.building.Grades.of(WORKSHOPS.get(2), 2));
        // A builder's workshop of the second grade is one of the first: the first is not asked again.
        village.plan().lots().stream().filter(lot -> lot.building().equals(BUILDERS_WORKSHOP)).toList()
                .forEach(lot -> village.plan().remove(lot));
        village.plan().add(new Lot(buildersSecond, new Position(-150, 64, -150), 1, 1));
        assertThat(answersTo(content, village, "trades")).doesNotContain(BUILDERS_WORKSHOP, buildersSecond);
        // Hungry, it raises none.
        var hungry = withTownHall(withFarms(village(8, 12, 0), 2));
        hungry.raiseLevel(VillageLevel.VILLAGE);
        assertThat(answersTo(content, hungry, "trades")).isEmpty();
    }

    @Test
    void every_shipped_chain_is_made_at_a_workshop_of_a_known_family_by_a_vanilla_or_own_trade() throws URISyntaxException {
        var problems = new ArrayList<String>();
        var content = loadShipped(problems);

        assertThat(problems).isEmpty();
        assertThat(content.crafts().chains()).hasSize(21).allSatisfy(chain -> {
            assertThat(chain.job().namespace().equals("minecraft")
                    || com.devscafe.citymustgrow.common.profession.OwnProfession.of(chain.job()).isPresent())
                    .as(chain.id().toString()).isTrue();
            assertThat(chain.workshop()).as(chain.id().toString()).hasValueSatisfying(family ->
                    assertThat(com.devscafe.citymustgrow.core.structure.Workshop.ofType(family.path())).isPresent());
        });
        // The forge makes the tools the gatherers take, the fletcher the watch's arrows, the mason
        // the cut stone that pays for twice its cobblestone; the inn's baker the village's bread
        // and the lodge's charcoal burner the innkeeper's fire (decision oficios-proprios).
        var made = content.crafts().chains().stream().flatMap(chain -> chain.outputs().keySet().stream())
                .map(ResourceId::path).toList();
        assertThat(made).contains("iron_axe", "iron_pickaxe", "iron_hoe", "iron_sword", "weapon", "iron_chestplate", "arrow",
                "stone_bricks", "white_wool", "beef", "leather", "cod", "bread", "cooked_beef", "rabbit", "honey_bottle",
                "charcoal", "bow_of_ash", "bow_of_elm", "bow_of_yew");
    }

    /** The buildings the village would answer this shipped need with now; none while it does not press. */
    private static List<ResourceId> answersTo(WorldContent content, Village village, String need) {
        return GrowthNeeds.rank(village, content.progression(), content.economy().diet(), VillageGrowth.ANY_LEVEL,
                        type -> 0L, Optional.empty()).stream()
                .filter(ranked -> ranked.need().id().equals(ResourceId.parse("citymustgrow:" + need)))
                .filter(GrowthNeeds.Ranked::wanted)
                .flatMap(ranked -> ranked.answers().stream()).map(BuildingType::id).toList();
    }

    /** The works that are no building the shipped needs order for the village, given what the world knows. */
    private static java.util.Set<VillageWork> works(WorldContent content, Village village, Map<String, Double> seen) {
        var facts = new java.util.TreeMap<String, java.util.function.DoubleSupplier>();
        seen.forEach((name, value) -> facts.put(name, () -> value));
        return GrowthNeeds.ordered(village, content.progression(), content.economy().diet(), VillageProgress.seen(facts));
    }

    @Test
    void a_village_lights_its_dark_spots_from_its_town_hall_on_and_never_floods_itself_with_lamps() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var hamlet = withFarms(village(4, 8, 1_000), 1);
        var village = withTownHall(withFarms(village(4, 8, 1_000), 1));

        assertThat(works(content, hamlet, Map.of("dark_spots", 3.0))).as("all a hamlet has goes to its hall").isEmpty();
        assertThat(works(content, village, Map.of("dark_spots", 3.0, "unconnected", 0.0))).containsExactly(VillageWork.LAMPS);
        assertThat(works(content, village, Map.of("dark_spots", 0.0))).as("nothing dark").isEmpty();
        assertThat(works(content, village, Map.of("dark_spots", 3.0, "lamps", 12.0))).as("twelve lamps at level 2").isEmpty();
    }

    @Test
    void a_village_lays_its_footpaths_and_bridges_while_some_are_missing() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var hamlet = withFarms(village(4, 8, 1_000), 1);
        var village = withTownHall(withFarms(village(4, 8, 1_000), 1));

        assertThat(works(content, hamlet, Map.of("unconnected", 2.0))).isEmpty();
        assertThat(works(content, village, Map.of("unconnected", 2.0))).containsExactly(VillageWork.PATHS);
        assertThat(works(content, village, Map.of("bridges_missing", 5.0))).containsExactly(VillageWork.BRIDGES);
        assertThat(works(content, village, Map.of())).isEmpty();
    }

    @Test
    void a_town_walls_itself_and_hires_guards_as_it_grows() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var town = withTownHall(withFarms(village(16, 20, 1_000), 4));
        town.raiseLevel(VillageLevel.TOWN);
        var few = withTownHall(withFarms(village(7, 12, 1_000), 2));
        few.raiseLevel(VillageLevel.TOWN);

        assertThat(works(content, town, Map.of("guards", 3.0))).containsExactlyInAnyOrder(VillageWork.WALL, VillageWork.GUARDS);
        assertThat(works(content, town, Map.of("guards", 4.0, "wall_closed", 1.0)))
                .as("walled, with the four guards a walled town asks for").isEmpty();
        assertThat(works(content, few, Map.of("guards", 3.0))).as("security does not press on seven in peace").isEmpty();

        var city = withTownHall(withFarms(village(40, 50, 1_000), 10));
        city.raiseLevel(VillageLevel.CITY);
        assertThat(works(content, city, Map.of("guards", 7.0, "wall_closed", 1.0))).containsExactly(VillageWork.GUARDS);
        assertThat(works(content, city, Map.of("guards", 8.0, "wall_closed", 1.0))).isEmpty();
    }

    @Test
    void a_village_that_was_attacked_feels_unsafe_however_small_for_three_days() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var attacked = withTownHall(withFarms(village(5, 8, 1_000), 2));
        attacked.raiseLevel(VillageLevel.TOWN);
        attacked.witness(com.devscafe.citymustgrow.core.village.Incidents.Kind.VILLAGERS_KILLED, 1);
        attacked.witness(com.devscafe.citymustgrow.core.village.Incidents.Kind.HOSTILES_SEEN, 6);

        assertThat(works(content, attacked, Map.of("guards", 3.0))).containsExactly(VillageWork.WALL);
        var security = GrowthNeeds.rank(attacked, content.progression(), content.economy().diet(), VillageGrowth.ANY_LEVEL,
                        type -> 0L, Optional.empty()).stream()
                .filter(ranked -> ranked.need().id().path().equals("security")).findFirst().orElseThrow();
        assertThat(security.pressure()).as("20, six hostiles seen, a villager killed").isEqualTo(20 + 6 + 10);

        attacked.markSimulatedUntil(4 * com.devscafe.citymustgrow.core.kernel.GameTime.TICKS_PER_DAY);
        assertThat(works(content, attacked, Map.of("guards", 3.0))).as("left in peace").isEmpty();
    }

    @Test
    void the_shipped_needs_all_load_and_every_building_answers_one() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());

        assertThat(content.needs()).extracting(need -> need.id().path())
                .containsExactly("commerce", "connection", "faith", "food", "hospitality", "light", "prosperity", "seat", "security",
                        "shelter", "storage", "town_hall", "trades");
        assertThat(content.needs()).allSatisfy(need -> assertThat(need.pressure()).isBetween(1.0, 100.0));
        assertThat(content.needs().stream().flatMap(need -> need.answers().stream())
                .filter(answer -> !answer.work()).map(Need.Answer::id).distinct())
                .containsExactlyInAnyOrderElementsOf(content.buildings().stream().map(BuildingType::id).toList());
    }

    @Test
    void a_fed_village_with_nothing_pressing_builds_what_its_next_level_asks_for() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var diet = content.economy().diet();
        // The third playtest: a hall, a storehouse, one farm, spare beds and food. Nothing presses.
        var idle = withTownHall(withFarms(village(4, 8, 1_000), 1));
        idle.plan().add(new Lot(STOREHOUSE, new Position(-100, 64, -100), 1, 1));

        for (var pressing : List.of("food", "shelter", "storage", "security", "commerce", "town_hall")) {
            assertThat(answersTo(content, idle, pressing)).as(pressing).isEmpty();
        }
        // The town it wants to be asks for two farms and a builder's workshop (which the trades want too).
        assertThat(VillageGrowth.needs(idle, content.progression(), diet)).extracting(BuildingType::id)
                .containsExactly(BUILDERS_WORKSHOP, FARM);
        assertThat(answersTo(content, idle, "prosperity")).contains(FARM, BUILDERS_WORKSHOP);

        // Short of food it saves its stock instead: prosperity is for villages that have enough.
        var lean = withTownHall(withFarms(village(4, 8, 4), 1));
        lean.plan().add(new Lot(STOREHOUSE, new Position(-100, 64, -100), 1, 1));
        assertThat(answersTo(content, lean, "prosperity")).isEmpty();
    }

    @Test
    void houses_come_before_the_people_who_will_live_in_them() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());

        // Beds for everyone is no longer enough: a quarter more must be free, or nobody is born.
        assertThat(answersTo(content, withTownHall(withFarms(village(8, 9, 1_000), 2)), "shelter")).containsExactly(HOUSE);
        assertThat(answersTo(content, withTownHall(withFarms(village(8, 10, 1_000), 2)), "shelter")).isEmpty();
        assertThat(answersTo(content, withTownHall(withFarms(village(4, 5, 1_000), 1)), "shelter")).isEmpty();
    }

    @Test
    void the_last_levels_ask_for_a_village_that_thrives() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());

        assertThat(content.levels().above(VillageLevel.WALLED_TOWN).orElseThrow().requires())
                .extracting(LevelRule.Requirement::text).contains("prosperity >= 60");
        assertThat(content.levels().above(VillageLevel.CITY).orElseThrow().requires())
                .extracting(LevelRule.Requirement::text).contains("prosperity >= 80");
    }

    private static final ResourceId IMPROVED_HOUSE = ResourceId.parse("citymustgrow:improved_house");
    private static final ResourceId TWO_STOREY_HOUSE = ResourceId.parse("citymustgrow:two_storey_house");
    private static final ResourceId CHAPEL = ResourceId.parse("citymustgrow:chapel");
    private static final ResourceId CHURCH = ResourceId.parse("citymustgrow:church");
    private static final ResourceId CATHEDRAL = ResourceId.parse("citymustgrow:cathedral");

    @Test
    void houses_are_improved_from_a_town_on_and_get_a_second_storey_in_a_city() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var house = building(content, HOUSE);
        var improved = building(content, IMPROVED_HOUSE);
        var twoStoreys = building(content, TWO_STOREY_HOUSE);

        assertThat(house.upgradesTo()).contains(IMPROVED_HOUSE);
        assertThat(improved.upgradesTo()).contains(TWO_STOREY_HOUSE);
        assertThat(twoStoreys.upgradesTo()).isEmpty();
        assertThat(improved.level()).isEqualTo(VillageLevel.TOWN);
        assertThat(twoStoreys.level()).isEqualTo(VillageLevel.CITY);
        assertThat(improved.shelter()).isTrue();
        assertThat(twoStoreys.shelter()).isTrue();
        assertThat(List.of(improved, twoStoreys)).allMatch(type -> type.generated().isPresent());
    }

    @Test
    void houses_are_drawn_by_the_generator_at_a_fair_price_in_every_landscape_and_level() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var house = building(content, HOUSE).generated().orElseThrow();
        var improved = building(content, IMPROVED_HOUSE).generated().orElseThrow();
        var twoStoreys = building(content, TWO_STOREY_HOUSE).generated().orElseThrow();

        assertThat(List.of(house.beds(), improved.beds(), twoStoreys.beds())).containsExactly(1, 2, 4);
        assertThat(List.of(house.floors(), improved.floors(), twoStoreys.floors())).containsExactly(1, 1, 2);
        // An improved house may stay on the lot of the smallest house; a second floor needs room for its stairs.
        assertThat(improved.minSize()).isEqualTo(house.minSize());
        assertThat(twoStoreys.minDepth()).isGreaterThan(house.minDepth());
        long firstHouse = Long.MAX_VALUE;
        for (var landscape : Landscape.values()) {
            for (int level = VillageLevel.HAMLET; level <= VillageLevel.CAPITAL; level++) {
                var palette = Palettes.forVillage(landscape, level);
                for (int side = house.minSize(); side <= house.maxSize(); side++) {
                    var recipe = new StructureRecipe(house.type(), HouseGenerator.VERSION, side, side, palette, 31L * side + level);
                    var bill = Structures.emit(recipe).orElseThrow().blueprint().bill();
                    assertThat(bill.keySet()).as("priced: " + recipe.id()).allMatch(content.materials().perItem()::containsKey);
                    long raw = content.materials().costOf(bill).values().stream().mapToLong(Long::longValue).sum();
                    // As a vanilla house costs (50 to 180 of logs and cobblestone), with room for stone and brick;
                    // the desert's are all stone, floor and roof too, and cost the most. What furnishes a house
                    // is in the price: some 10 in a house of wood, up to 30 in the desert's richest (measured
                    // against the bare houses of before: 134 -> 145 and 278 -> 307 at the most).
                    assertThat(raw).as("price of " + recipe.id())
                            .isBetween(40L, palette.startsWith(Palettes.SANDSTONE) ? FURNISHED_DESERT_HOUSE : 200L);
                    if (level == VillageLevel.HAMLET && !palette.startsWith(Palettes.SANDSTONE)) {
                        firstHouse = Math.min(firstHouse, raw);
                    }
                }
            }
        }
        // A new village is not made to pay for its comfort: the first house a hamlet raises costs
        // little more furnished (101) than it did bare (94).
        assertThat(firstHouse).isLessThanOrEqualTo(FIRST_HOUSE);
    }

    /** The most a hamlet's cheapest house may cost, furnished: a hearth, a chest and a table over the 94 of its walls and roof. */
    private static final long FIRST_HOUSE = 105;
    /** The most a house of the desert may cost: all stone, and its richest with an oven, cases and shelves. */
    private static final long FURNISHED_DESERT_HOUSE = 320;

    /**
     * The watchtower and the storehouse are the generator's too (docs/decisions/integracao-dos-geradores.md,
     * step 1): every village draws one in its own palette, every block of it is priced, and a stone
     * tower or a stone hall costs what two to four houses do, not more.
     */
    @Test
    void the_watchtower_the_storehouse_and_the_town_hall_are_drawn_by_the_generator_at_a_fair_price() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var tower = building(content, WATCHTOWER).generated().orElseThrow();
        var store = building(content, STOREHOUSE).generated().orElseThrow();
        var hall = building(content, TOWN_HALL).generated().orElseThrow();

        assertThat(tower.type()).isEqualTo(WatchtowerGenerator.TYPE);
        assertThat(store.type()).isEqualTo(StorehouseGenerator.TYPE);
        // The seat of a hamlet is a hall (grade 1), its door on a long side: wider than it is deep, or as wide.
        assertThat(hall.type()).isEqualTo(HallGenerator.TYPE);
        assertThat(hall.floors()).isEqualTo(1);
        assertThat(hall.minWidth()).isGreaterThanOrEqualTo(hall.minDepth());
        // A storehouse is long: deeper than it is wide.
        assertThat(store.minDepth()).isGreaterThan(store.minWidth());
        for (var landscape : Landscape.values()) {
            for (int level = VillageLevel.HAMLET; level <= VillageLevel.CAPITAL; level++) {
                var palette = Palettes.forVillage(landscape, level);
                boolean desert = palette.startsWith(Palettes.SANDSTONE);
                for (var asked : List.of(tower, store, hall)) {
                    for (int wide = asked.minWidth(); wide <= asked.maxWidth(); wide++) {
                        for (int deep = asked.minDepth(); deep <= asked.maxDepth(); deep++) {
                            var recipe = new StructureRecipe(asked.type(), Structures.generator(asked.type()).orElseThrow().version(),
                                    wide, deep, asked.floors(), asked.beds(), palette, 37L * wide + deep + level);
                            var bill = Structures.emit(recipe).orElseThrow(() -> new AssertionError("no " + recipe.id()))
                                    .blueprint().bill();
                            assertThat(bill.keySet()).as("priced: " + recipe.id())
                                    .allMatch(content.materials().perItem()::containsKey);
                            long raw = content.materials().costOf(bill).values().stream().mapToLong(Long::longValue).sum();
                            // The desert builds all of stone, floor and roof too, and costs the most.
                            assertThat(raw).as("price of " + recipe.id()).isBetween(200L, desert ? 700L : 500L);
                        }
                    }
                }
            }
        }
    }

    /**
     * The garrison is the generator's (docs/decisions/integracao-dos-geradores.md, step 3): a city
     * raises one, in its own palette, every block of it priced, and it costs what the town hall and
     * a storehouse cost, a little more for its walled yard and its tower.
     */
    @Test
    void the_garrison_is_drawn_by_the_generator_at_a_fair_price() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var garrison = building(content, GARRISON);
        var asked = garrison.generated().orElseThrow();

        assertThat(asked.type()).isEqualTo(GarrisonGenerator.TYPE);
        assertThat(garrison.level()).isEqualTo(VillageLevel.CITY);
        assertThat(garrison.shelter()).as("the guards' quarters, not a refuge").isFalse();
        // The barracks runs along the shorter side; the longer one must leave a yard before it. Twelve
        // across leaves room for the steps up the lookout tower (on eleven it cannot be climbed).
        assertThat(asked.minWidth()).isGreaterThanOrEqualTo(GarrisonGenerator.MIN_SIZE + 1);
        assertThat(asked.minDepth()).isGreaterThanOrEqualTo(GarrisonGenerator.MIN_DEPTH);
        assertThat(asked.beds()).isBetween(GarrisonGenerator.MIN_BEDS, GarrisonGenerator.MAX_BEDS);
        for (var landscape : Landscape.values()) {
            for (int level = VillageLevel.HAMLET; level <= VillageLevel.CAPITAL; level++) {
                var palette = Palettes.forVillage(landscape, level);
                boolean desert = palette.startsWith(Palettes.SANDSTONE);
                for (int wide = asked.minWidth(); wide <= asked.maxWidth(); wide++) {
                    for (int deep = asked.minDepth(); deep <= asked.maxDepth(); deep++) {
                        var recipe = new StructureRecipe(asked.type(), GarrisonGenerator.VERSION, wide, deep, asked.floors(),
                                asked.beds(), palette, 37L * wide + deep + level);
                        var bill = Structures.emit(recipe).orElseThrow(() -> new AssertionError("no " + recipe.id()))
                                .blueprint().bill();
                        assertThat(bill.keySet()).as("priced: " + recipe.id())
                                .allMatch(content.materials().perItem()::containsKey);
                        long raw = content.materials().costOf(bill).values().stream().mapToLong(Long::longValue).sum();
                        assertThat(raw).as("price of " + recipe.id()).isBetween(350L, desert ? 650L : 550L);
                    }
                }
            }
        }
    }

    @Test
    void a_city_raises_one_garrison_and_a_walled_town_none() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var walled = withAlreadySettledBuildings(withFarms(village(30, 40, 1_000), 6));
        var city = withAlreadySettledBuildings(withFarms(village(30, 40, 1_000), 6));
        city.raiseLevel(VillageLevel.CITY);
        var garrisoned = withAlreadySettledBuildings(withFarms(village(30, 40, 1_000), 6));
        garrisoned.raiseLevel(VillageLevel.CITY);
        garrisoned.plan().add(new Lot(GARRISON, new Position(-800, 64, -800), 1, 1));

        assertThat(answersTo(content, walled, "security")).doesNotContain(GARRISON);
        assertThat(answersTo(content, city, "security")).contains(GARRISON);
        assertThat(answersTo(content, garrisoned, "security")).doesNotContain(GARRISON);
    }

    @Test
    void every_block_a_generated_church_is_built_of_has_a_price() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        int[][] grades = {{1, 9, 15}, {2, 17, 25}, {3, 23, 35}};
        for (var landscape : Landscape.values()) {
            for (int level = VillageLevel.HAMLET; level <= VillageLevel.CAPITAL; level++) {
                var palette = Palettes.forVillage(landscape, level);
                for (var grade : grades) {
                    var recipe = new StructureRecipe(ChurchGenerator.TYPE, ChurchGenerator.VERSION, grade[1], grade[2], grade[0], 0,
                            palette, 17L * level + grade[0]);
                    var bill = Structures.emit(recipe).orElseThrow().blueprint().bill();
                    assertThat(bill.keySet()).as("priced: " + recipe.id()).allMatch(content.materials().perItem()::containsKey);
                }
            }
        }
    }

    @Test
    void every_block_of_a_generated_garrison_is_priced_in_every_landscape_and_level() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        for (var landscape : Landscape.values()) {
            for (int level = VillageLevel.HAMLET; level <= VillageLevel.CAPITAL; level++) {
                var palette = Palettes.forVillage(landscape, level);
                for (int floors = 1; floors <= GarrisonGenerator.MAX_FLOORS; floors++) {
                    var recipe = new StructureRecipe(GarrisonGenerator.TYPE, GarrisonGenerator.VERSION, 17, 21, floors, 6,
                            palette, 31L * level + floors);
                    var bill = Structures.emit(recipe).orElseThrow().blueprint().bill();
                    assertThat(bill.keySet()).as("priced: " + recipe.id()).allMatch(content.materials().perItem()::containsKey);
                }
            }
        }
    }

    /**
     * The wall's towers and gatehouses (docs/decisions/integracao-dos-geradores.md, step 4): as the
     * cartographer draws them round a village, in every landscape and stone of wall, every block is
     * priced, and a tower costs about what a watchtower does, a gatehouse two of them.
     */
    @Test
    void the_towers_and_gatehouses_of_the_wall_are_priced_in_every_landscape_and_stone() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        int side = 100;
        var order = new ArrayList<Position>();
        for (int x = 0; x < side; x++) {
            order.add(new Position(x, 0, 0));
        }
        for (int z = 0; z < side; z++) {
            order.add(new Position(side, 0, z));
        }
        for (int x = side; x > 0; x--) {
            order.add(new Position(x, 0, side));
        }
        for (int z = side; z > 0; z--) {
            order.add(new Position(0, 0, z));
        }
        var found = new TreeMap<Position, WallPlan.Column>();
        for (int i = 0; i < order.size(); i++) {
            boolean gate = Math.abs(i % side - side / 2) <= 1;
            found.put(order.get(i), new WallPlan.Column(64, gate ? WallPlan.Ground.WAY : WallPlan.Ground.LAND));
        }
        var ring = new WallPieces.Ring(order, found, Walls.interior(order), (x, z) -> 64, (x, z) -> false);
        var prices = new TreeMap<String, long[]>();
        for (var landscape : Landscape.values()) {
            for (var style : List.of(Walls.Style.STONE, Walls.Style.BRICK)) {
                var pieces = WallPieces.plan(ring, style, landscape, landscape.ordinal(), List.of());
                assertThat(pieces).extracting(WallPiece::kind).contains(WallPiece.Kind.TOWER, WallPiece.Kind.GATEHOUSE);
                for (var piece : pieces) {
                    var bill = Structures.emit(piece.recipe()).orElseThrow().blueprint().bill();
                    assertThat(bill.keySet()).as("priced: " + piece.recipe().id()).allMatch(content.materials().perItem()::containsKey);
                    long raw = content.materials().costOf(bill).values().stream().mapToLong(Long::longValue).sum();
                    boolean desert = piece.recipe().palette().startsWith(Palettes.SANDSTONE);
                    var key = piece.kind() + " " + style + (desert ? " desert" : "");
                    prices.merge(key, new long[] {raw, raw}, (a, b) -> new long[] {Math.min(a[0], b[0]), Math.max(a[1], b[1])});
                }
            }
        }
        // A tower costs about a watchtower (a city's, of two storeys, twice that); a gatehouse, two towers and the room between.
        prices.forEach((key, range) -> assertThat(range[0]).as(key).isGreaterThanOrEqualTo(key.startsWith("TOWER") ? 150L : 400L));
        prices.forEach((key, range) -> assertThat(range[1]).as(key).isLessThanOrEqualTo(key.startsWith("TOWER") ? 600L : 1_200L));
    }

    @Test
    void bridges_of_every_grade_are_priced_in_every_palette() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var bases = new ArrayList<>(Palettes.WOODS);
        bases.add(Palettes.SANDSTONE);
        for (var base : bases) {
            for (var tier : Palettes.Tier.values()) {
                for (int grade = BridgeGenerator.TIMBER; grade <= BridgeGenerator.GRAND; grade++) {
                    var recipe = new StructureRecipe(BridgeGenerator.TYPE, BridgeGenerator.VERSION, 41, 7, grade, 0,
                            Palettes.key(base, tier), 13L * grade);
                    var bill = Structures.emit(recipe).orElseThrow().blueprint().bill();
                    assertThat(bill.keySet()).as("priced: " + recipe.id()).allMatch(content.materials().perItem()::containsKey);
                }
            }
        }
    }

    @Test
    void roads_are_dressed_in_priced_blocks_in_every_landscape_and_level() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var centreline = new ArrayList<RoadColumn>();
        for (int x = 0; x < 40; x++) {
            centreline.add(RoadColumn.land(x, x / 3, 64 + Math.min(x, 20) / 4));
        }
        for (var landscape : Landscape.values()) {
            for (int level = VillageLevel.HAMLET; level <= VillageLevel.CAPITAL; level++) {
                var palette = Palettes.find(Palettes.forVillage(landscape, level)).orElseThrow();
                var grade = RoadGrade.of(Palettes.Tier.of(level));
                var road = RoadDresser.dress(centreline,
                        RoadDresser.Settings.of(5, grade, 1L));
                assertThat(road.bill(palette).keySet()).as("priced: " + palette.key() + " " + grade)
                        .allMatch(content.materials().perItem()::containsKey);
            }
        }
    }

    @Test
    void a_crowded_town_may_improve_a_house_where_a_village_only_builds_another() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var village = withTownHall(withFarms(village(12, 8, 1_000), 3));
        village.plan().add(new Lot(HOUSE, new Position(-700, 64, -700), 7, 7));
        var town = withTownHall(withFarms(village(12, 8, 1_000), 3));
        town.plan().add(new Lot(HOUSE, new Position(-700, 64, -700), 7, 7));
        town.raiseLevel(VillageLevel.TOWN);
        var houseless = withTownHall(withFarms(village(12, 8, 1_000), 3));
        houseless.raiseLevel(VillageLevel.TOWN);

        assertThat(answersTo(content, village, "shelter")).containsExactly(HOUSE);
        assertThat(answersTo(content, town, "shelter")).containsExactly(HOUSE, IMPROVED_HOUSE);
        assertThat(answersTo(content, houseless, "shelter")).as("nothing to improve").containsExactly(HOUSE);
    }

    @Test
    void a_town_with_nothing_pressing_improves_its_houses() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var town = withTownHall(withFarms(village(8, 16, 1_000), 3));
        town.plan().add(new Lot(HOUSE, new Position(-700, 64, -700), 7, 7));
        town.raiseLevel(VillageLevel.TOWN);

        assertThat(answersTo(content, town, "shelter")).isEmpty();
        assertThat(answersTo(content, town, "prosperity")).contains(IMPROVED_HOUSE).doesNotContain(TWO_STOREY_HOUSE);
    }

    @Test
    void a_town_paves_its_main_street_while_some_of_it_is_missing() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var village = withTownHall(withFarms(village(4, 8, 1_000), 1));
        var town = withTownHall(withFarms(village(4, 8, 1_000), 1));
        town.raiseLevel(VillageLevel.TOWN);

        assertThat(works(content, village, Map.of("streets_missing", 40.0))).as("a village walks on beaten earth").isEmpty();
        assertThat(works(content, town, Map.of("streets_missing", 40.0))).containsExactly(VillageWork.STREETS);
        assertThat(works(content, town, Map.of("streets_missing", 0.0))).isEmpty();
    }

    /**
     * The church is one building in three grades (docs/decisions/integracao-dos-geradores.md, step
     * 3): a chapel in a town, improved into a parish church in a city and into a cathedral in a
     * capital, each the church generator's grade on the same footprint. The chapel takes the lot
     * the cathedral will need, so the church never has to leave it.
     */
    @Test
    void the_church_grows_from_a_chapel_in_a_town_to_a_cathedral_in_a_capital_on_one_lot() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var chapel = building(content, CHAPEL);
        var church = building(content, CHURCH);
        var cathedral = building(content, CATHEDRAL);

        assertThat(chapel.upgradesTo()).contains(CHURCH);
        assertThat(church.upgradesTo()).contains(CATHEDRAL);
        assertThat(cathedral.upgradesTo()).isEmpty();
        assertThat(List.of(chapel.level(), church.level(), cathedral.level()))
                .containsExactly(VillageLevel.TOWN, VillageLevel.CITY, VillageLevel.CAPITAL);
        int grade = 1;
        for (var type : List.of(chapel, church, cathedral)) {
            var asked = type.generated().orElseThrow();
            assertThat(type.shelter()).as(type.id().toString()).isTrue();
            assertThat(asked.type()).isEqualTo(ChurchGenerator.TYPE);
            assertThat(asked.floors()).as("grade of " + type.id()).isEqualTo(grade++);
            assertThat(List.of(asked.minWidth(), asked.maxWidth(), asked.minDepth(), asked.maxDepth()))
                    .as("the lot of " + type.id()).containsExactly(21, 21, 29, 29);
        }
    }

    @Test
    void a_fed_town_of_ten_raises_a_chapel_and_improves_it_as_it_grows() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var town = withTownHall(village(10, 14, 10_000));
        town.raiseLevel(VillageLevel.TOWN);

        assertThat(answersTo(content, town, "faith")).containsExactly(CHAPEL);
        assertThat(answersTo(content, withTownHall(village(10, 14, 10_000)), "faith")).as("a village is too small").isEmpty();
        var few = withTownHall(village(9, 14, 10_000));
        few.raiseLevel(VillageLevel.TOWN);
        assertThat(answersTo(content, few, "faith")).as("nine people").isEmpty();
        var hungry = withTownHall(village(10, 14, 0));
        hungry.raiseLevel(VillageLevel.TOWN);
        assertThat(answersTo(content, hungry, "faith")).as("short of food").isEmpty();
        town.plan().add(new Lot(CHAPEL, new Position(-700, 64, -700), 21, 29));
        assertThat(answersTo(content, town, "faith")).as("one church is enough").isEmpty();

        var city = withTownHall(village(30, 40, 10_000));
        city.raiseLevel(VillageLevel.CITY);
        city.plan().add(new Lot(CHAPEL, new Position(-700, 64, -700), 21, 29));
        var smallCity = withTownHall(village(29, 40, 10_000));
        smallCity.raiseLevel(VillageLevel.CITY);
        smallCity.plan().add(new Lot(CHAPEL, new Position(-700, 64, -700), 21, 29));
        assertThat(answersTo(content, city, "faith")).containsExactly(CHURCH);
        assertThat(answersTo(content, smallCity, "faith")).isEmpty();

        var capital = withTownHall(village(50, 60, 10_000));
        capital.raiseLevel(VillageLevel.CAPITAL);
        capital.plan().add(new Lot(CHURCH, new Position(-700, 64, -700), 21, 29));
        assertThat(answersTo(content, capital, "faith")).containsExactly(CATHEDRAL);
        var crowned = withTownHall(village(50, 60, 10_000));
        crowned.raiseLevel(VillageLevel.CAPITAL);
        crowned.plan().add(new Lot(CATHEDRAL, new Position(-700, 64, -700), 21, 29));
        assertThat(answersTo(content, crowned, "faith")).isEmpty();
    }

    /**
     * What each grade of the church costs where it can be built, and what each improvement asks
     * for: the village pays only what the new grade has more of (the old church's stone goes into
     * the new one). None of these asks more of one material than a town with its hall and one
     * storehouse can hold, so the cathedral is never out of reach for want of room in the stock.
     */
    @Test
    void the_church_is_priced_grade_by_grade_and_every_step_fits_in_a_towns_stock() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var types = List.of(building(content, CHAPEL), building(content, CHURCH), building(content, CATHEDRAL));
        var town = withTownHall(village(10, 14, 0));
        town.plan().add(new Lot(STOREHOUSE, new Position(-100, 64, -100), 1, 1));
        long room = com.devscafe.citymustgrow.core.village.Storage.capacity(town);
        // {lowest, highest} of each grade, then of each improvement; outside and in the desert.
        long[][] whole = {{600, 900}, {2_000, 2_500}, {2_800, 3_300}};
        long[][] desertWhole = {{1_200, 1_600}, {3_300, 3_900}, {3_800, 4_300}};
        long[][] step = {{600, 900}, {1_300, 1_700}, {800, 1_000}};
        long[][] desertStep = {{1_200, 1_600}, {2_000, 2_500}, {350, 500}};
        for (var landscape : Landscape.values()) {
            for (long seed = 0; seed < 8; seed++) {
                java.util.Map<MaterialKey, Long> before = Map.of();
                for (int grade = 0; grade < types.size(); grade++) {
                    var asked = types.get(grade).generated().orElseThrow();
                    var palette = Palettes.forVillage(landscape, types.get(grade).level());
                    boolean desert = palette.startsWith(Palettes.SANDSTONE);
                    var recipe = new StructureRecipe(asked.type(), ChurchGenerator.VERSION, asked.minWidth(), asked.minDepth(),
                            asked.floors(), 0, palette, seed);
                    var bill = Structures.emit(recipe).orElseThrow(() -> new AssertionError("no " + recipe.id())).blueprint().bill();
                    assertThat(bill.keySet()).as("priced: " + recipe.id()).allMatch(content.materials().perItem()::containsKey);
                    var cost = content.materials().costOf(bill);
                    var had = before;
                    var owed = new java.util.TreeMap<String, Long>();
                    cost.forEach((material, amount) -> owed.put(material.toString(),
                            Math.max(0, amount - had.getOrDefault(material, 0L))));
                    long total = cost.values().stream().mapToLong(Long::longValue).sum();
                    long paid = owed.values().stream().mapToLong(Long::longValue).sum();

                    assertThat(total).as("price of " + recipe.id()).isBetween((desert ? desertWhole : whole)[grade][0],
                            (desert ? desertWhole : whole)[grade][1]);
                    assertThat(paid).as("what improving into " + recipe.id() + " asks for")
                            .isBetween((desert ? desertStep : step)[grade][0], (desert ? desertStep : step)[grade][1]);
                    assertThat(owed.values()).as("each material of " + recipe.id() + " fits in the stock")
                            .allMatch(amount -> amount <= room);
                    before = cost;
                }
            }
        }
    }

    /**
     * The town hall grows where it stands (docs/decisions/integracao-dos-geradores.md, step 2b): a
     * hall, then from level 4 a manor, the generator's hall of grade 2, never raised on new land but
     * improved from the hall. Each grade is wider than it is deep, as the hall, so it keeps the side
     * its door is on; it is priced in every palette, and never needs more of one material than a
     * village with its town hall and one storehouse has room for, or it could never save for it.
     */
    @Test
    void the_town_hall_grows_into_a_manor_at_a_fair_price() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var hall = building(content, TOWN_HALL);
        var manor = building(content, VillageLevel.MANOR);

        assertThat(hall.upgradesTo()).contains(VillageLevel.MANOR);
        assertThat(content.progression().improvedFrom(VillageLevel.MANOR)).containsExactly(TOWN_HALL);
        assertThat(manor.level()).isEqualTo(VillageLevel.WALLED_TOWN);
        assertThat(content.needs()).anyMatch(need -> need.answers().stream()
                .anyMatch(answer -> answer.id().equals(VillageLevel.MANOR)));
        var asked = manor.generated().orElseThrow();
        assertThat(asked.type()).isEqualTo(HallGenerator.TYPE);
        assertThat(asked.floors()).isEqualTo(2);
        assertThat(asked.minDepth()).isGreaterThanOrEqualTo(HallGenerator.minSide(2));
        assertThat(asked.minWidth()).isGreaterThan(asked.maxDepth());
        long room = Storage.BASE + Storage.TOWN_HALL + Storage.PER_STOREHOUSE;
        assertSeatPrices(content, asked, VillageLevel.WALLED_TOWN, 700L, 900L, 1_150L, room);
        // The hall is raised in the middle of a plot as large as the last grade it grows into.
        assertThat(LevelGrowth.grownSide(content.buildings(), TOWN_HALL)).isGreaterThanOrEqualTo(asked.maxSize());
        // A walled town fed for three days, with nothing else pressing, makes its hall a manor; a town does not.
        var town = withTownHall(withFarms(village(8, 12, 1_000), 2));
        town.raiseLevel(VillageLevel.TOWN);
        assertThat(answersTo(content, town, "seat")).isEmpty();
        town.raiseLevel(VillageLevel.WALLED_TOWN);
        assertThat(answersTo(content, town, "seat")).containsExactly(VillageLevel.MANOR);
    }

    /** Every size and palette of a grade of the seat costs within its band, and no material more than {@code room}. */
    private static void assertSeatPrices(WorldContent content, BuildingType.Generated asked, int fromLevel, long least,
                                         long most, long mostInTheDesert, long room) {
        for (var landscape : Landscape.values()) {
            for (int level = fromLevel; level <= VillageLevel.CAPITAL; level++) {
                var palette = Palettes.forVillage(landscape, level);
                boolean desert = palette.startsWith(Palettes.SANDSTONE);
                for (int wide = asked.minWidth(); wide <= asked.maxWidth(); wide++) {
                    for (int deep = asked.minDepth(); deep <= asked.maxDepth(); deep++) {
                        var recipe = new StructureRecipe(asked.type(), HallGenerator.VERSION, wide, deep, asked.floors(),
                                asked.beds(), palette, 37L * wide + deep + level);
                        var bill = Structures.emit(recipe).orElseThrow(() -> new AssertionError("no " + recipe.id()))
                                .blueprint().bill();
                        assertThat(bill.keySet()).as("priced: " + recipe.id())
                                .allMatch(content.materials().perItem()::containsKey);
                        var cost = content.materials().costOf(bill);
                        long raw = cost.values().stream().mapToLong(Long::longValue).sum();
                        assertThat(raw).as("price of " + recipe.id()).isBetween(least, desert ? mostInTheDesert : most);
                        assertThat(cost.values()).as("most of one material in " + recipe.id())
                                .allMatch(units -> units <= room);
                    }
                }
            }
        }
    }

    /**
     * The capital makes its manor a castle (step 2b): the hall's grade 3, a curtain round a
     * courtyard and a keep. It costs as much as eight to ten houses, nearly all of it stone, and
     * still no more of one material than a village with its town hall and one storehouse has room
     * for: the manor's stone goes back in, so the castle asks less than that.
     */
    @Test
    void the_capital_makes_its_manor_a_castle_at_a_fair_price() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var castle = building(content, VillageLevel.CASTLE);

        assertThat(building(content, VillageLevel.MANOR).upgradesTo()).contains(VillageLevel.CASTLE);
        assertThat(castle.upgradesTo()).isEmpty();
        assertThat(content.progression().grownFrom(VillageLevel.CASTLE)).containsExactly(VillageLevel.MANOR, TOWN_HALL);
        assertThat(VillageLevel.SEATS).containsExactly(TOWN_HALL, VillageLevel.MANOR, VillageLevel.CASTLE);
        assertThat(castle.level()).isEqualTo(VillageLevel.CAPITAL);
        var asked = castle.generated().orElseThrow();
        assertThat(asked.type()).isEqualTo(HallGenerator.TYPE);
        assertThat(asked.floors()).isEqualTo(3);
        assertThat(asked.minDepth()).isGreaterThanOrEqualTo(HallGenerator.minSide(3));
        assertThat(asked.minWidth()).isGreaterThan(asked.maxDepth());
        long room = Storage.BASE + Storage.TOWN_HALL + Storage.PER_STOREHOUSE;
        assertSeatPrices(content, asked, VillageLevel.CAPITAL, 3_100L, 3_600L, 3_800L, room);
        // The town hall's plot is set aside for the castle from the start.
        assertThat(LevelGrowth.grownSide(content.buildings(), TOWN_HALL)).isEqualTo(asked.maxSize());
        // A capital with a manor wants its castle; a city does not yet, and one with a castle wants nothing more.
        var city = withFarms(village(8, 12, 1_000), 2);
        city.plan().add(new Lot(VillageLevel.MANOR, new Position(-600, 64, -600), 1, 1));
        city.raiseLevel(VillageLevel.CITY);
        assertThat(answersTo(content, city, "seat")).isEmpty();
        city.raiseLevel(VillageLevel.CAPITAL);
        assertThat(answersTo(content, city, "seat")).containsExactly(VillageLevel.CASTLE);
        var crowned = withFarms(village(8, 12, 1_000), 2);
        crowned.plan().add(new Lot(VillageLevel.CASTLE, new Position(-600, 64, -600), 1, 1));
        crowned.raiseLevel(VillageLevel.CAPITAL);
        assertThat(answersTo(content, crowned, "seat")).isEmpty();
    }

    /**
     * Roads and main streets are dressed as the village can afford (docs/decisions/integracao-dos-geradores.md,
     * step 5): every block they take is priced, a hamlet's track costs nothing (a shovel's path, no
     * lamps), and sixteen blocks of cobbles or avenue cost about what a house does, no more.
     */
    @Test
    void a_dressed_road_costs_little_a_block_in_every_landscape_and_level() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var road = new Road(List.of(new RoadPoint(0, 0), new RoadPoint(63, 0)));
        RoadGround flat = (x, z) -> new RoadGround.Cell(64, RoadGround.Ground.OPEN);
        for (var landscape : Landscape.values()) {
            for (int level = VillageLevel.HAMLET; level <= VillageLevel.CAPITAL; level++) {
                var dressed = RoadDressings.road(road, 0, level, landscape, flat, RoadDressings.Allowed.EVERYWHERE);
                var bill = new java.util.TreeMap<ResourceId, Long>();
                dressed.works().forEach(work -> work.item().ifPresent(item -> bill.merge(item, 1L, Long::sum)));
                assertThat(bill.keySet()).as("priced: " + dressed.palette()).allMatch(content.materials().perItem()::containsKey);
                long raw = content.materials().costOf(bill).values().stream().mapToLong(Long::longValue).sum();
                // Per sixteen blocks of road, three wide between its edges.
                long per16 = Math.round(raw * 16.0 / 64);
                if (level < VillageLevel.TOWN) {
                    assertThat(per16).as("a track of " + dressed.palette()).isLessThanOrEqualTo(10L);
                } else {
                    // Cobbles about 100, an avenue about 140: a house's worth every sixteen blocks.
                    assertThat(per16).as("a road of " + dressed.palette()).isBetween(60L, 200L);
                }
            }
        }
    }

    /**
     * Where a road meets a river it bridges it (docs/decisions/integracao-dos-geradores.md, step 5b):
     * every block of the bridge is priced, in every landscape and level, over every river a road
     * may cross (a grand bridge spans no river that short: a city builds stone arches), and a bridge
     * costs what a house or two does.
     */
    @Test
    void a_bridge_on_a_road_is_priced_in_every_landscape_and_level() throws URISyntaxException {
        var content = loadShipped(new ArrayList<>());
        var road = new Road(List.of(new RoadPoint(0, 0), new RoadPoint(63, 0)));
        int most = RoadPlanner.Settings.defaults().maxBridge();
        for (int river = 1; river <= most; river++) {
            int wide = river;
            RoadGround ground = (x, z) -> x >= 30 && x < 30 + wide ? new RoadGround.Cell(63, RoadGround.Ground.WATER)
                    : new RoadGround.Cell(64, RoadGround.Ground.OPEN);
            for (var landscape : Landscape.values()) {
                for (int level = VillageLevel.HAMLET; level <= VillageLevel.CAPITAL; level++) {
                    var dressed = RoadDressings.road(road, 0, level, landscape, ground, RoadDressings.Allowed.EVERYWHERE);
                    var bridged = RoadBridges.bridged(dressed, level, landscape, 7L, most, ground, (x, z) -> 59);
                    assertThat(bridged.bridges()).as("a bridge over " + river + " in " + landscape + " " + level).hasSize(1);
                    var bill = new java.util.TreeMap<ResourceId, Long>();
                    bridged.bridges().getFirst().works().forEach(work -> work.item().ifPresent(item -> bill.merge(item, 1L, Long::sum)));
                    assertThat(bill.keySet()).as("priced: " + bridged.bridges().getFirst().recipe().id())
                            .allMatch(content.materials().perItem()::containsKey);
                    long raw = content.materials().costOf(bill).values().stream().mapToLong(Long::longValue).sum();
                    // A trestle 110 to 270, stone arches 190 to 370: a house or two, foundations included.
                    assertThat(raw).as("price of " + bridged.bridges().getFirst().recipe().id()).isBetween(100L, 400L);
                }
            }
        }
    }
}
