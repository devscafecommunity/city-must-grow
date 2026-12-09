package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

/**
 * Catalogue of in-game tests shared by both loaders.
 *
 * <p>Test bodies are plain vanilla {@code Consumer<GameTestHelper>} functions; each loader only
 * registers them in the vanilla {@code test_function} registry. The matching test instances are
 * data-driven ({@code data/citymustgrow/test_instance/*.json}), exactly as vanilla does it.
 * Nothing in this source set ships in the mod jar.
 */
public final class CityMustGrowGameTests {

    private record Entry(String name, Consumer<GameTestHelper> body) {
    }

    private static final List<Entry> TESTS = List.of(
            new Entry("runtime_answers_debug_command", RuntimeGameTests::runtimeAnswersDebugCommand),
            new Entry("found_command_stores_village", RuntimeGameTests::foundCommandStoresVillage),
            new Entry("simulation_follows_game_time", RuntimeGameTests::simulationFollowsGameTime),
            new Entry("villages_survive_disk_round_trip", PersistenceGameTests::villagesSurviveDiskRoundTrip),
            new Entry("bell_with_beds_becomes_named_village", DetectionGameTests::bellWithBedsBecomesNamedVillage),
            new Entry("villages_are_stored_per_dimension", DetectionGameTests::villagesAreStoredPerDimension),
            new Entry("shipped_content_is_loaded", RuntimeGameTests::shippedContentIsLoaded),
            new Entry("villagers_work_fields_and_forest_but_never_player_builds",
                    WorkGameTests::villagersWorkFieldsAndForestButNeverPlayerBuilds),
            new Entry("the_mine_digs_stone_stops_at_danger_and_lights_the_dark",
                    MineGameTests::theMineDigsStoneStopsAtDangerAndLightsTheDark),
            new Entry("the_smith_mends_the_golem_and_the_cleric_heals_the_wounded",
                    CareGameTests::theSmithMendsTheGolemAndTheClericHealsTheWounded),
            new Entry("the_village_chest_opens_onto_the_whole_stock_by_pages",
                    StorehouseGameTests::theVillageChestOpensOntoTheWholeStockByPages),
            new Entry("a_full_stock_turns_goods_away_until_a_storehouse_makes_room",
                    StorehouseGameTests::aFullStockTurnsGoodsAwayUntilAStorehouseMakesRoom),
            new Entry("a_vanilla_chest_a_village_kept_becomes_a_village_chest",
                    StorehouseGameTests::aVanillaChestAVillageKeptBecomesAVillageChest),
            new Entry("every_building_is_affordable_within_the_base_storage",
                    StorehouseGameTests::everyBuildingIsAffordableWithinTheBaseStorage),
            new Entry("lots_go_on_free_natural_ground", PlanningGameTests::lotsGoOnFreeNaturalGround),
            new Entry("terrain_tells_natural_ground_from_built_or_wet",
                    PlanningGameTests::terrainTellsNaturalGroundFromBuiltOrWet),
            new Entry("villagers_build_a_vanilla_house", BuildingGameTests::villagersBuildAVanillaHouse),
            new Entry("a_village_repairs_what_an_attack_took_from_a_house",
                    BuildingGameTests::aVillageRepairsWhatAnAttackTookFromAHouse),
            new Entry("a_builder_clears_a_wild_tree_from_its_lot", BuildingGameTests::aBuilderClearsAWildTreeFromItsLot),
            new Entry("construction_turns_blocks_and_respects_builds",
                    BuildingGameTests::constructionTurnsBlocksAndRespectsBuilds),
            new Entry("a_finished_house_gets_a_footpath_to_the_plaza", BuildingGameTests::aFinishedHouseGetsAFootpathToThePlaza),
            new Entry("foundations_hold_and_water_stays_where_it_was",
                    ConstructionCraftGameTests::foundationsHoldAndWaterStaysWhereItWas),
            new Entry("a_finished_house_is_looked_over", ConstructionCraftGameTests::aFinishedHouseIsLookedOver),
            new Entry("a_jungle_village_builds_in_its_own_style_and_it_ages",
                    ConstructionCraftGameTests::aJungleVillageBuildsInItsOwnStyleAndItAges),
            new Entry("the_spotter_marks_a_dark_spot_and_the_builder_lights_it",
                    LightingGameTests::theSpotterMarksADarkSpotAndTheBuilderLightsIt),
            new Entry("a_post_with_no_room_above_it_is_forgotten", LightingGameTests::aPostWithNoRoomAboveItIsForgotten),
            new Entry("a_villages_land_reaches_round_what_it_builds_and_its_homes_count",
                    LandGameTests::aVillagesLandReachesRoundWhatItBuildsAndItsHomesCount),
            new Entry("a_village_with_no_room_looks_again_only_when_its_lots_change",
                    GrowthGameTests::aVillageWithNoRoomLooksAgainOnlyWhenItsLotsChange),
            new Entry("a_hamlet_rises_to_a_village_and_then_to_a_town",
                    GrowthGameTests::aHamletRisesToAVillageAndThenToATown),
            new Entry("a_tree_against_a_house_is_cut_without_the_house",
                    PlaytestFourGameTests::aTreeAgainstAHouseIsCutWithoutTheHouse),
            new Entry("the_bell_and_chest_stand_in_a_corner_of_the_hall",
                    PlaytestFourGameTests::theBellAndChestStandInACornerOfTheHall),
            new Entry("the_warehouse_chest_follows_the_bell_into_the_hall",
                    PlaytestFourGameTests::theWarehouseChestFollowsTheBellIntoTheHall),
            new Entry("the_cartographer_walls_the_village_and_leaves_its_ways_open",
                    CartographyGameTests::theCartographerWallsTheVillageAndLeavesItsWaysOpen),
            new Entry("the_wall_is_reinforced_in_stone_and_raised_on_steps",
                    CartographyGameTests::theWallIsReinforcedInStoneAndRaisedOnSteps),
            new Entry("the_player_moves_the_wall_out_with_a_mark", CartographyGameTests::thePlayerMovesTheWallOutWithAMark),
            new Entry("the_cartographer_bridges_water_a_footpath_cannot_walk_round",
                    CartographyGameTests::theCartographerBridgesWaterAFootpathCannotWalkRound),
            new Entry("a_crowded_village_builds_a_house_of_its_style", GrowthGameTests::aCrowdedVillageBuildsAHouseOfItsStyle),
            new Entry("a_settled_village_builds_a_storehouse_once_fed_and_housed",
                    GrowthGameTests::aSettledVillageBuildsAStorehouseOnceFedAndHoused),
            new Entry("a_populous_village_builds_a_well_once_storehouse_is_secure",
                    GrowthGameTests::aPopulousVillageBuildsAWellOnceStorehouseIsSecure),
            new Entry("a_settled_village_builds_nothing", GrowthGameTests::aSettledVillageBuildsNothing),
            new Entry("a_hamlet_has_a_lectern_and_a_cartography_table_in_its_square",
                    LecternGameTests::aHamletHasALecternAndACartographyTableInItsSquare),
            new Entry("the_village_chest_moves_into_the_first_storehouse",
                    LecternGameTests::theVillageChestMovesIntoTheFirstStorehouse),
            new Entry("using_an_empty_lectern_opens_the_village_book",
                    LecternGameTests::usingAnEmptyLecternOpensTheVillageBook),
            new Entry("a_village_with_stock_and_nothing_pressing_builds_for_prosperity",
                    GrowthGameTests::aVillageWithStockAndNothingPressingBuildsForProsperity),
            new Entry("fast_growth_supplies_an_empty_village_and_starts_a_building",
                    GrowthGameTests::fastGrowthSuppliesAnEmptyVillageAndStartsABuilding),
            new Entry("shipped_templates_are_buildable_at_a_fair_price",
                    GrowthGameTests::shippedTemplatesAreBuildableAtAFairPrice),
            new Entry("a_bell_sounds_the_alarm", DefenseGameTests::aBellSoundsTheAlarm),
            new Entry("alarm_command_gathers_the_village", DefenseGameTests::alarmCommandGathersTheVillage),
            new Entry("the_cleric_heals_at_the_rally_point_under_alarm", DefenseGameTests::theClericHealsAtTheRallyPointUnderAlarm),
            new Entry("a_cleric_without_ingredients_heals_nobody", DefenseGameTests::aClericWithoutIngredientsHealsNobody),
            new Entry("an_archer_shoots_arrows_that_cannot_be_picked_up", DefenseGameTests::anArcherShootsArrowsThatCannotBePickedUp),
            new Entry("a_guard_raises_its_shield_at_a_nearing_target", DefenseGameTests::aGuardRaisesItsShieldAtANearingTarget),
            new Entry("a_found_village_gets_its_garrison", DefenseGameTests::aFoundVillageGetsItsGarrison),
            new Entry("civilians_flee_a_creeper_without_guards_engaging_it",
                    DefenseGameTests::civiliansFleeACreeperWithoutGuardsEngagingIt),
            new Entry("a_watchtower_warns_of_a_distant_hostile", DefenseGameTests::aWatchtowerWarnsOfADistantHostile),
            new Entry("an_archer_climbs_its_tower_and_holds_the_post", DefenseGameTests::anArcherClimbsItsTowerAndHoldsThePost),
            new Entry("a_guard_away_keeps_its_place_and_a_fallen_one_is_replaced_first",
                    DefenseGameTests::aGuardAwayKeepsItsPlaceAndAFallenOneIsReplacedFirst),
            new Entry("a_guard_whose_village_is_gone_is_taken_in", DefenseGameTests::aGuardWhoseVillageIsGoneIsTakenIn),
            new Entry("a_hurt_golem_guard_is_repaired_with_iron_from_the_stock",
                    DefenseGameTests::aHurtGolemGuardIsRepairedWithIronFromTheStock),
            new Entry("a_player_who_kills_a_hostile_earns_standing", DefenseGameTests::aPlayerWhoKillsAHostileEarnsStanding),
            new Entry("a_village_outlives_its_last_guard", DefenseGameTests::aVillageOutlivesItsLastGuard),
            new Entry("a_hired_actor_guard_answers_a_villagers_warning",
                    DefenseGameTests::aHiredActorGuardAnswersAVillagersWarning),
            new Entry("a_villager_takes_refuge_in_the_nearest_house", DefenseGameTests::aVillagerTakesRefugeInTheNearestHouse),
            new Entry("guards_walk_their_rounds_at_night", DefenseGameTests::guardsWalkTheirRoundsAtNight),
            new Entry("a_found_village_sets_its_town_hall_plot_aside", FoundingGameTests::aFoundVillageSetsItsTownHallPlotAside),
            new Entry("the_bell_moves_into_the_finished_town_hall", FoundingGameTests::theBellMovesIntoTheFinishedTownHall),
            new Entry("a_village_without_idle_villagers_gets_its_own_builder",
                    FoundingGameTests::aVillageWithoutIdleVillagersGetsItsOwnBuilder),
            new Entry("a_neighbour_lends_a_guard_to_a_village_in_trouble",
                    DefenseGameTests::aNeighbourLendsAGuardToAVillageInTrouble),
            new Entry("players_trade_in_bulk_with_the_village", MarketGameTests::playersTradeInBulkWithTheVillage),
            new Entry("funnels_feed_and_empty_a_contract", ContractGameTests::funnelsFeedAndEmptyAContract),
            new Entry("chained_contracts_make_no_profit", ContractGameTests::chainedContractsMakeNoProfit),
            new Entry("a_full_output_consumes_nothing_and_breaking_drops_the_contents",
                    ContractGameTests::aFullOutputConsumesNothingAndBreakingDropsTheContents),
            new Entry("a_copy_of_a_contract_is_inert", ContractGameTests::aCopyOfAContractIsInert),
            new Entry("contracts_per_owner_are_limited", ContractGameTests::contractsPerOwnerAreLimited),
            new Entry("daily_ceilings_hold", ContractGameTests::dailyCeilingsHold),
            new Entry("only_clean_payment_is_accepted", ContractGameTests::onlyCleanPaymentIsAccepted),
            new Entry("a_contract_buys_only_what_its_craftsmen_make_and_grows_under_them",
                    ContractGameTests::aContractBuysOnlyWhatItsCraftsmenMakeAndGrowsUnderThem),
            new Entry("a_broken_contract_is_suspended_and_its_item_recovers_it",
                    ContractGameTests::aBrokenContractIsSuspendedAndItsItemRecoversIt),
            new Entry("the_lease_is_paid_from_the_slots_or_the_contract_pauses",
                    ContractGameTests::theLeaseIsPaidFromTheSlotsOrTheContractPauses),
            new Entry("the_contract_screen_shows_what_the_server_decided",
                    ContractGameTests::theContractScreenShowsWhatTheServerDecided),
            new Entry("the_probe_reads_the_generator_without_loading_chunks",
                    ColonyGameTests::theProbeReadsTheGeneratorWithoutLoadingChunks),
            new Entry("a_cartographer_near_the_center_gives_the_village_its_level",
                    ColonyGameTests::aCartographerNearTheCenterGivesTheVillageItsLevel),
            new Entry("paper_trains_the_cartographer_to_level_two", ColonyGameTests::paperTrainsTheCartographerToLevelTwo),
            new Entry("a_colony_is_built_only_where_the_chunks_are_loaded_and_gets_a_bell_on_the_ground",
                    ColonyGameTests::aColonyIsBuiltOnlyWhereTheChunksAreLoadedAndGetsABellOnTheGround),
            new Entry("the_craftsmans_real_level_and_the_villages_needs_are_read_from_the_world",
                    CraftGameTests::theCraftsmansRealLevelAndTheVillagesNeedsAreReadFromTheWorld),
            new Entry("market_orders_never_create_items", MarketGameTests::marketOrdersNeverCreateItems),
            new Entry("trees_near_buildings_and_claims_are_left_alone", AntiGriefGameTests::treesNearBuildingsAndClaimsAreLeftAlone),
            new Entry("watered_farmland_is_sown_and_sugar_cane_cut", FieldsGameTests::wateredFarmlandIsSownAndSugarCaneCut),
            new Entry("a_square_tree_is_replanted_as_a_square_and_mangroves_are_left_alone",
                    FieldsGameTests::aSquareTreeIsReplantedAsASquareAndMangrovesAreLeftAlone),
            new Entry("farmers_leave_player_farms_and_claims_alone", AntiGriefGameTests::farmersLeavePlayerFarmsAndClaimsAlone),
            new Entry("sealed_in_hostiles_are_not_threats", AntiGriefGameTests::sealedInHostilesAreNotThreats),
            new Entry("a_penned_villager_hall_is_not_a_village", AntiGriefGameTests::aPennedVillagerHallIsNotAVillage),
            new Entry("a_boxed_in_bed_is_not_a_usable_home", AntiGriefGameTests::aBoxedInBedIsNotAUsableHome),
            new Entry("claimed_ground_is_not_buildable", AntiGriefGameTests::claimedGroundIsNotBuildable),
            new Entry("only_plain_items_are_traded", MarketGameTests::onlyPlainItemsAreTraded),
            new Entry("a_full_inventory_refuses_the_trade_instead_of_dropping_items",
                    MarketGameTests::aFullInventoryRefusesTheTradeInsteadOfDroppingItems),
            new Entry("market_orders_are_rate_limited", MarketGameTests::marketOrdersAreRateLimited),
            new Entry("taking_from_the_warehouse_is_theft", MarketGameTests::takingFromTheWarehouseIsTheft),
            new Entry("taking_from_the_warehouse_with_emeralds_pays_for_the_goods",
                    MarketGameTests::takingFromTheWarehouseWithEmeraldsPaysForTheGoods),
            new Entry("hurting_the_villages_people_costs_standing", MarketGameTests::hurtingTheVillagesPeopleCostsStanding),
            new Entry("several_players_at_one_market_lose_nothing", MarketGameTests::severalPlayersAtOneMarketLoseNothing),
            new Entry("a_market_post_has_a_merchant_who_opens_the_market", MarketGameTests::aMarketPostHasAMerchantWhoOpensTheMarket),
            new Entry("caravans_carry_surplus_to_a_hungry_neighbour", NetworkGameTests::caravansCarrySurplusToAHungryNeighbour),
            new Entry("roads_go_round_water_and_pave_only_natural_soil",
                    NetworkGameTests::roadsGoRoundWaterAndPaveOnlyNaturalSoil),
            new Entry("road_ground_tells_open_from_rough_or_wet", NetworkGameTests::roadGroundTellsOpenFromRoughOrWet),
            new Entry("roads_bridge_a_river_with_planks_paid_by_the_villages",
                    NetworkGameTests::roadsBridgeARiverWithPlanksPaidByTheVillages),
            new Entry("a_caravaneer_walks_the_road_and_delivers_early", CaravanGameTests::aCaravaneerWalksTheRoadAndDeliversEarly),
            new Entry("a_caravaneer_killed_on_the_road_robs_the_caravan", CaravanGameTests::aCaravaneerKilledOnTheRoadRobsTheCaravan),
            new Entry("a_guard_wears_its_persona", ActorGameTests::aGuardWearsItsPersona),
            new Entry("a_guard_kills_a_husk", ActorGameTests::aGuardKillsAHusk),
            new Entry("a_settler_never_picks_a_fight", ActorGameTests::aSettlerNeverPicksAFight),
            new Entry("a_hundred_actors_tick_within_budget", ActorGameTests::aHundredActorsTickWithinBudget),
            new Entry("a_request_consumes_materials_and_fee_and_delivers_an_enchanted_item",
                    RequestGameTests::aRequestConsumesMaterialsAndFeeAndDeliversAnEnchantedItem),
            new Entry("request_quality_never_exceeds_the_vanilla_max_for_the_level",
                    RequestGameTests::requestQualityNeverExceedsTheVanillaMaxForTheLevel),
            new Entry("mending_is_guaranteed_on_the_last_level_only", RequestGameTests::mendingIsGuaranteedOnTheLastLevelOnly),
            new Entry("queue_and_weekly_caps_refuse", RequestGameTests::queueAndWeeklyCapsRefuse),
            new Entry("a_forged_request_payload_is_rejected", RequestGameTests::aForgedRequestPayloadIsRejected));

    private CityMustGrowGameTests() {
    }

    public static void registerAll(BiConsumer<ResourceKey<Consumer<GameTestHelper>>, Consumer<GameTestHelper>> registrar) {
        TESTS.forEach(test -> registrar.accept(key(test.name()), helper -> {
            GameTestSupport.quietSquares(helper);
            test.body().accept(helper);
        }));
    }

    private static ResourceKey<Consumer<GameTestHelper>> key(String name) {
        return ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, name));
    }
}
