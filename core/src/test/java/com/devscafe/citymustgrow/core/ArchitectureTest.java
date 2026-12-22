package com.devscafe.citymustgrow.core;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import java.security.SecureRandom;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Guards the dependency rules from docs/architecture.md for the pure Java modules. */
@AnalyzeClasses(
        packages = {"com.devscafe.citymustgrow.api", "com.devscafe.citymustgrow.core"},
        importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final String API = "com.devscafe.citymustgrow.api..";
    private static final String KERNEL = "com.devscafe.citymustgrow.core.kernel..";
    private static final String VILLAGE = "com.devscafe.citymustgrow.core.village..";
    private static final String SIM = "com.devscafe.citymustgrow.core.sim..";
    private static final String PORT = "com.devscafe.citymustgrow.core.port..";
    private static final String APP = "com.devscafe.citymustgrow.core.app..";
    private static final String NAMING = "com.devscafe.citymustgrow.core.naming..";
    private static final String ECONOMY = "com.devscafe.citymustgrow.core.economy..";
    private static final String RULES = "com.devscafe.citymustgrow.core.rules..";
    private static final String WORK = "com.devscafe.citymustgrow.core.work..";
    private static final String PLANNING = "com.devscafe.citymustgrow.core.planning..";
    private static final String BUILDING = "com.devscafe.citymustgrow.core.building..";
    private static final String DEFENSE = "com.devscafe.citymustgrow.core.defense..";
    private static final String TRADE = "com.devscafe.citymustgrow.core.trade..";
    private static final String NETWORK = "com.devscafe.citymustgrow.core.network..";
    private static final String STRUCTURE = "com.devscafe.citymustgrow.core.structure..";
    private static final String PROGRESSION = "com.devscafe.citymustgrow.core.progression..";

    @ArchTest
    static final ArchRule pure_java_modules_never_touch_minecraft_or_loaders = noClasses()
            .should().dependOnClassesThat()
            .resideInAnyPackage("net.minecraft..", "com.mojang..", "net.fabricmc..", "net.neoforged..");

    @ArchTest
    static final ArchRule api_never_depends_on_implementation = noClasses()
            .that().resideInAPackage(API)
            .should().dependOnClassesThat()
            .resideInAnyPackage("com.devscafe.citymustgrow.core..", "com.devscafe.citymustgrow.common..");

    // Determinism: randomness only via SimRandom, time only via ports.

    @ArchTest
    static final ArchRule no_hidden_randomness = noClasses()
            .should().dependOnClassesThat().areAssignableTo(Random.class)
            .orShould().dependOnClassesThat().areAssignableTo(ThreadLocalRandom.class)
            .orShould().dependOnClassesThat().areAssignableTo(SecureRandom.class)
            .orShould().callMethod(Math.class, "random")
            .orShould().callMethod(UUID.class, "randomUUID");

    /**
     * Iteration order must not depend on hash codes (they change from run to run): no hash
     * collections in the core, ordered ones instead ({@code LinkedHash*}, {@code Tree*},
     * {@link com.devscafe.citymustgrow.core.kernel.Ordered}). Iterating an immutable
     * {@code Set.of}/{@code Map.of} is not caught here: sort before iterating those.
     */
    @ArchTest
    static final ArchRule no_hash_ordered_collections = noClasses()
            .should().callConstructor(HashMap.class)
            .orShould().callConstructor(HashMap.class, int.class)
            .orShould().callConstructor(HashSet.class)
            .orShould().callConstructor(HashSet.class, int.class)
            .orShould().callConstructor(HashSet.class, Collection.class)
            .orShould().callConstructor(HashMap.class, Map.class)
            .orShould().callMethod(Collectors.class, "toSet")
            .orShould().callMethod(Collectors.class, "toMap", Function.class, Function.class)
            .orShould().callMethod(Collectors.class, "groupingBy", Function.class);

    @ArchTest
    static final ArchRule no_hidden_clock = noClasses()
            .should().callMethod(System.class, "currentTimeMillis")
            .orShould().callMethod(System.class, "nanoTime")
            .orShould().dependOnClassesThat().resideInAPackage("java.time..");

    // Layers inside core: kernel <- village <- economy <- rules <- (sim, port, naming, work, planning, defense) <- building <- structure <- app.

    @ArchTest
    static final ArchRule kernel_is_the_bottom_layer = noClasses()
            .that().resideInAPackage(KERNEL)
            .should().dependOnClassesThat().resideInAnyPackage(VILLAGE, SIM, PORT, APP, NAMING, ECONOMY, RULES, WORK, PLANNING, BUILDING, DEFENSE);

    @ArchTest
    static final ArchRule domain_does_not_depend_on_simulation = noClasses()
            .that().resideInAPackage(VILLAGE)
            .should().dependOnClassesThat().resideInAnyPackage(SIM, PORT, APP, NAMING, ECONOMY, RULES, WORK, PLANNING, BUILDING, DEFENSE);

    @ArchTest
    static final ArchRule economy_is_pure_data_and_math = noClasses()
            .that().resideInAPackage(ECONOMY)
            .should().dependOnClassesThat().resideInAnyPackage(SIM, PORT, APP, NAMING, RULES);

    @ArchTest
    static final ArchRule rules_do_not_know_the_simulation_pipeline = noClasses()
            .that().resideInAPackage(RULES)
            .should().dependOnClassesThat().resideInAnyPackage(SIM, PORT, APP, NAMING);

    @ArchTest
    static final ArchRule work_tasks_only_see_their_ports_and_the_domain = noClasses()
            .that().resideInAPackage(WORK)
            .should().dependOnClassesThat().resideInAnyPackage(SIM, PORT, APP, NAMING, RULES, ECONOMY, BUILDING);

    @ArchTest
    static final ArchRule planning_only_sees_the_domain = noClasses()
            .that().resideInAPackage(PLANNING)
            .should().dependOnClassesThat().resideInAnyPackage(SIM, PORT, APP, NAMING, RULES, ECONOMY, WORK, BUILDING);

    @ArchTest
    static final ArchRule building_sees_domain_economy_rules_and_worker_ports_only = noClasses()
            .that().resideInAPackage(BUILDING)
            .should().dependOnClassesThat().resideInAnyPackage(SIM, PORT, APP, NAMING, PLANNING);

    /**
     * The structure generator is pure geometry: it draws from the kernel's random streams and hands
     * a blueprint to the building layer, and knows nothing of the village that asked.
     */
    @ArchTest
    static final ArchRule the_structure_generator_only_sees_the_kernel_the_domain_and_blueprints = noClasses()
            .that().resideInAPackage(STRUCTURE)
            .should().dependOnClassesThat().resideInAnyPackage(SIM, PORT, APP, NAMING, RULES, ECONOMY, WORK, PLANNING,
                    DEFENSE, TRADE, NETWORK);

    @ArchTest
    static final ArchRule nothing_below_the_application_depends_on_the_structure_generator = noClasses()
            .that().resideInAnyPackage(KERNEL, VILLAGE, ECONOMY, RULES, SIM, PORT, NAMING, WORK, PLANNING, BUILDING, DEFENSE,
                    TRADE, NETWORK)
            .should().dependOnClassesThat().resideInAPackage(STRUCTURE);

    @ArchTest
    static final ArchRule defense_decides_from_the_domain_alone = noClasses()
            .that().resideInAPackage(DEFENSE)
            .should().dependOnClassesThat().resideInAnyPackage(SIM, PORT, APP, NAMING, RULES, ECONOMY, WORK, PLANNING, BUILDING);

    @ArchTest
    static final ArchRule the_village_network_sees_domain_and_economy_only = noClasses()
            .that().resideInAPackage(NETWORK)
            .should().dependOnClassesThat().resideInAnyPackage(SIM, PORT, NAMING, RULES, WORK, PLANNING, BUILDING, DEFENSE,
                    TRADE);

    @ArchTest
    static final ArchRule nothing_below_the_application_depends_on_the_network = noClasses()
            .that().resideInAnyPackage(KERNEL, VILLAGE, ECONOMY, RULES, SIM, PORT, NAMING, WORK, PLANNING, BUILDING, DEFENSE,
                    TRADE)
            .should().dependOnClassesThat().resideInAPackage(NETWORK);

    @ArchTest
    static final ArchRule only_the_application_layer_orchestrates = noClasses()
            .that().resideInAnyPackage(SIM, PORT, NAMING, ECONOMY, RULES, WORK, PLANNING, BUILDING, DEFENSE, NETWORK,
                    STRUCTURE)
            .should().dependOnClassesThat().resideInAPackage(APP);

    // Trade: pricing and reputation are pure math over the domain; only the application layer uses them.

    @ArchTest
    static final ArchRule trade_only_sees_the_kernel_and_the_domain = noClasses()
            .that().resideInAPackage(TRADE)
            .should().dependOnClassesThat().resideInAnyPackage(SIM, PORT, APP, NAMING, ECONOMY, RULES, WORK, PLANNING, BUILDING,
                    DEFENSE, NETWORK);

    @ArchTest
    static final ArchRule only_the_application_layer_trades = noClasses()
            .that().resideInAnyPackage(KERNEL, VILLAGE, ECONOMY, RULES, SIM, PORT, NAMING, WORK, PLANNING, BUILDING, DEFENSE)
            .should().dependOnClassesThat().resideInAPackage(TRADE);

    // The player's sheet: pure rules over its own records; the villages and the systems it changes ask it.

    @ArchTest
    static final ArchRule the_players_sheet_stands_alone = noClasses()
            .that().resideInAPackage(PROGRESSION)
            .should().dependOnClassesThat().resideInAnyPackage(KERNEL, VILLAGE, SIM, PORT, APP, NAMING, ECONOMY, RULES, WORK,
                    PLANNING, BUILDING, DEFENSE, TRADE, NETWORK, STRUCTURE);

    // Taverns: who is for hire and what it costs, over the troop trees, the villages' ids and the sheet.

    private static final String TAVERN = "com.devscafe.citymustgrow.core.tavern..";

    @ArchTest
    static final ArchRule the_taverns_see_only_the_troops_the_villages_and_the_sheet = noClasses()
            .that().resideInAPackage(TAVERN)
            .should().dependOnClassesThat().resideInAnyPackage(SIM, PORT, APP, NAMING, ECONOMY, RULES, WORK, PLANNING, BUILDING,
                    TRADE, NETWORK, STRUCTURE);

    @ArchTest
    static final ArchRule nothing_below_the_application_hires = noClasses()
            .that().resideInAnyPackage(KERNEL, VILLAGE, ECONOMY, RULES, SIM, PORT, NAMING, WORK, PLANNING, BUILDING, DEFENSE,
                    TRADE, NETWORK, STRUCTURE, PROGRESSION)
            .should().dependOnClassesThat().resideInAPackage(TAVERN);

    // Skill books: their rules over the kernel's random streams and the player's sheet, nothing else.

    private static final String READING = "com.devscafe.citymustgrow.core.reading..";

    @ArchTest
    static final ArchRule books_see_only_the_kernel_and_the_sheet = noClasses()
            .that().resideInAPackage(READING)
            .should().dependOnClassesThat().resideInAnyPackage(VILLAGE, SIM, PORT, APP, NAMING, ECONOMY, RULES, WORK, PLANNING,
                    BUILDING, DEFENSE, TRADE, NETWORK, STRUCTURE, TAVERN, "com.devscafe.citymustgrow.core.arms..");

    // Weapons and the two hands: only the sheet's experience curve, and nothing else of the game.

    private static final String ARMS = "com.devscafe.citymustgrow.core.arms..";

    @ArchTest
    static final ArchRule the_arms_see_only_the_sheets_curve = noClasses()
            .that().resideInAPackage(ARMS)
            .should().dependOnClassesThat().resideInAnyPackage(KERNEL, VILLAGE, SIM, PORT, APP, NAMING, ECONOMY, RULES, WORK, PLANNING,
                    BUILDING, DEFENSE, TRADE, NETWORK, STRUCTURE, TAVERN, READING);
    // Power and bandits: the disadvantage knows nothing but fighters; the bandits see the kernel, the
    // villages' landscapes and the power comparison.

    private static final String POWER = "com.devscafe.citymustgrow.core.power..";
    private static final String BANDIT = "com.devscafe.citymustgrow.core.bandit..";

    @ArchTest
    static final ArchRule the_power_comparison_is_agnostic = noClasses()
            .that().resideInAPackage(POWER)
            .should().dependOnClassesThat().resideOutsideOfPackages(POWER, "java..");

    @ArchTest
    static final ArchRule the_bandits_see_only_the_kernel_the_landscapes_and_the_power = noClasses()
            .that().resideInAPackage(BANDIT)
            .should().dependOnClassesThat().resideInAnyPackage(SIM, PORT, APP, NAMING, ECONOMY, RULES, WORK, PLANNING, BUILDING,
                    DEFENSE, TRADE, NETWORK, STRUCTURE, PROGRESSION, TAVERN, READING, ARMS);

    @ArchTest
    static final ArchRule nothing_below_the_application_reaches_the_bandits = noClasses()
            .that().resideInAnyPackage(KERNEL, VILLAGE, ECONOMY, RULES, SIM, PORT, NAMING, WORK, PLANNING, BUILDING, DEFENSE,
                    TRADE, NETWORK, STRUCTURE, PROGRESSION, TAVERN, POWER)
            .should().dependOnClassesThat().resideInAPackage(BANDIT);
    // The chronicle's prose: pure wording over the kernel's random streams and the village's own log.

    private static final String CHRONICLE = "com.devscafe.citymustgrow.core.chronicle..";

    @ArchTest
    static final ArchRule the_chronicle_tells_only_the_villages_own_facts = noClasses()
            .that().resideInAPackage(CHRONICLE)
            .should().dependOnClassesThat().resideInAnyPackage(SIM, PORT, APP, NAMING, ECONOMY, RULES, WORK, PLANNING, BUILDING,
                    DEFENSE, TRADE, NETWORK, STRUCTURE, PROGRESSION, TAVERN, READING, ARMS, POWER, BANDIT);

    // Governance: who governs a village and how a royal village takes its king's rule, over the
    // kernel, the village and its diet; nothing below the application reaches it.

    private static final String GOVERNANCE = "com.devscafe.citymustgrow.core.governance..";

    @ArchTest
    static final ArchRule governance_sees_only_the_kernel_the_village_and_its_diet = noClasses()
            .that().resideInAPackage(GOVERNANCE)
            .should().dependOnClassesThat().resideInAnyPackage(SIM, PORT, APP, NAMING, RULES, WORK, PLANNING, BUILDING,
                    DEFENSE, TRADE, NETWORK, STRUCTURE, PROGRESSION, TAVERN, READING, ARMS, POWER, BANDIT, CHRONICLE);

    @ArchTest
    static final ArchRule nothing_below_the_application_reaches_governance = noClasses()
            .that().resideInAnyPackage(KERNEL, VILLAGE, ECONOMY, RULES, SIM, PORT, NAMING, WORK, PLANNING, BUILDING, DEFENSE,
                    TRADE, NETWORK, STRUCTURE, PROGRESSION, TAVERN, POWER, BANDIT, CHRONICLE)
            .should().dependOnClassesThat().resideInAPackage(GOVERNANCE);
    // The Cartographer's Hand: a governor's orders over the village's land and lots, nothing else.

    private static final String CARTOGRAPHY = "com.devscafe.citymustgrow.core.cartography..";

    @ArchTest
    static final ArchRule the_governor_s_orders_see_only_the_village_s_land_and_lots = noClasses()
            .that().resideInAPackage(CARTOGRAPHY)
            .should().dependOnClassesThat().resideInAnyPackage(SIM, PORT, APP, NAMING, ECONOMY, RULES, WORK, PLANNING, BUILDING,
                    DEFENSE, TRADE, NETWORK, STRUCTURE, PROGRESSION, TAVERN, READING, ARMS, POWER, BANDIT, CHRONICLE);

    @ArchTest
    static final ArchRule nothing_below_the_application_takes_the_governor_s_orders = noClasses()
            .that().resideInAnyPackage(KERNEL, VILLAGE, ECONOMY, RULES, SIM, PORT, NAMING, WORK, PLANNING, BUILDING, DEFENSE,
                    TRADE, NETWORK, STRUCTURE, PROGRESSION, TAVERN, POWER, BANDIT)
            .should().dependOnClassesThat().resideInAPackage(CARTOGRAPHY);
    // The caravan master's party: over the taverns' retinue, the troop trees, the sheet's skills and the kernel.

    private static final String PARTY = "com.devscafe.citymustgrow.core.party..";

    @ArchTest
    static final ArchRule the_party_sees_only_the_retinue_the_troops_and_the_skills = noClasses()
            .that().resideInAPackage(PARTY)
            .should().dependOnClassesThat().resideInAnyPackage(SIM, PORT, APP, NAMING, ECONOMY, RULES, WORK, PLANNING, BUILDING,
                    TRADE, NETWORK, STRUCTURE, READING, ARMS, POWER, BANDIT, CHRONICLE);

    @ArchTest
    static final ArchRule nothing_below_the_application_reaches_the_party = noClasses()
            .that().resideInAnyPackage(KERNEL, VILLAGE, ECONOMY, RULES, SIM, PORT, NAMING, WORK, PLANNING, BUILDING, DEFENSE,
                    TRADE, NETWORK, STRUCTURE, PROGRESSION, TAVERN, POWER, BANDIT)
            .should().dependOnClassesThat().resideInAPackage(PARTY);
    // Trades beyond the market (decision comercios): goods and horses over the kernel, the villages
    // and the daily system's interface; the application wires them, nothing below it knows them.

    private static final String COMMERCE = "com.devscafe.citymustgrow.core.commerce..";

    @ArchTest
    static final ArchRule the_trades_see_only_the_kernel_the_villages_and_the_days = noClasses()
            .that().resideInAPackage(COMMERCE)
            .should().dependOnClassesThat().resideInAnyPackage(PORT, APP, NAMING, ECONOMY, RULES, WORK, PLANNING, BUILDING,
                    DEFENSE, TRADE, NETWORK, STRUCTURE, PROGRESSION, TAVERN, READING, ARMS, POWER, BANDIT, CHRONICLE);

    @ArchTest
    static final ArchRule nothing_below_the_application_reaches_the_trades = noClasses()
            .that().resideInAnyPackage(KERNEL, VILLAGE, ECONOMY, RULES, SIM, PORT, NAMING, WORK, PLANNING, BUILDING, DEFENSE,
                    TRADE, NETWORK, STRUCTURE, PROGRESSION, TAVERN, POWER, BANDIT)
            .should().dependOnClassesThat().resideInAPackage(COMMERCE);
    // Material orders (village-progression §15): rules over the domain, the economy's payment and the market's prices.

    private static final String ORDER = "com.devscafe.citymustgrow.core.order..";

    @ArchTest
    static final ArchRule orders_see_the_domain_the_economy_and_the_market_only = noClasses()
            .that().resideInAPackage(ORDER)
            .should().dependOnClassesThat().resideInAnyPackage(SIM, PORT, APP, NAMING, RULES, WORK, PLANNING, BUILDING, DEFENSE,
                    NETWORK, STRUCTURE);

    @ArchTest
    static final ArchRule nothing_below_the_application_places_orders = noClasses()
            .that().resideInAnyPackage(KERNEL, VILLAGE, ECONOMY, RULES, SIM, PORT, NAMING, WORK, PLANNING, BUILDING, DEFENSE,
                    TRADE, NETWORK, STRUCTURE)
            .should().dependOnClassesThat().resideInAPackage(ORDER);
}
