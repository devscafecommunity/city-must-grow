package com.devscafe.citymustgrow.common.config;

import com.devscafe.citymustgrow.core.app.DetectionRules;
import com.devscafe.citymustgrow.core.app.Switches;
import com.devscafe.citymustgrow.core.app.VillageMerger;
import com.devscafe.citymustgrow.core.colony.ColonySettings;
import com.devscafe.citymustgrow.core.colony.Composition;
import com.devscafe.citymustgrow.core.order.OrderSettings;
import com.devscafe.citymustgrow.core.village.Boom;
import com.devscafe.citymustgrow.core.village.Decline;
import com.devscafe.citymustgrow.core.village.Lifecycle;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The server config, one file for every loader ({@code serverconfig/citymustgrow.json} in the
 * world folder): switches per system, dimension and village, the detection minimums, the days an empty village waits before it is abandoned and dissolved, the colonization limits, whether villagers keep their vanilla trades ({@code vanillaTrading}: on, they open from the villager's card; off, a village trades at its merchant or its board), how villages decline and how young ones boom, whether the kingdom's map shows the other players, the bandits' numbers and governance (the Right to Rule and the royal villages). Read
 * leniently: a bad value is reported and its default kept, never a crash.
 */
public record ServerConfig(Switches switches, DetectionRules detection, int maxConcurrentWorks,
                           Lifecycle.Deadlines lifecycle, int mergeWithinBlocks, ColonySettings colonization,
                           boolean cartographerRequired, boolean vanillaTrading, Decline decline, Boom boom,
                           boolean mapShowsPlayers, com.devscafe.citymustgrow.core.bandit.BanditSettings bandits,
                           com.devscafe.citymustgrow.core.governance.GovernanceSettings governance, OrderSettings orders) {

    /** Villages order what they cannot gather as the mod ships it ({@link OrderSettings#DEFAULT}). */
    public ServerConfig(Switches switches, DetectionRules detection, int maxConcurrentWorks,
                        Lifecycle.Deadlines lifecycle, int mergeWithinBlocks, ColonySettings colonization,
                        boolean cartographerRequired, boolean vanillaTrading, Decline decline, Boom boom,
                        boolean mapShowsPlayers, com.devscafe.citymustgrow.core.bandit.BanditSettings bandits,
                        com.devscafe.citymustgrow.core.governance.GovernanceSettings governance) {
        this(switches, detection, maxConcurrentWorks, lifecycle, mergeWithinBlocks, colonization, cartographerRequired,
                vanillaTrading, decline, boom, mapShowsPlayers, bandits, governance, OrderSettings.DEFAULT);
    }

    /** Governance as the mod ships it (decision direito-de-reinar §6). */
    public ServerConfig(Switches switches, DetectionRules detection, int maxConcurrentWorks,
                        Lifecycle.Deadlines lifecycle, int mergeWithinBlocks, ColonySettings colonization,
                        boolean cartographerRequired, boolean vanillaTrading, Decline decline, Boom boom,
                        boolean mapShowsPlayers, com.devscafe.citymustgrow.core.bandit.BanditSettings bandits) {
        this(switches, detection, maxConcurrentWorks, lifecycle, mergeWithinBlocks, colonization, cartographerRequired,
                vanillaTrading, decline, boom, mapShowsPlayers, bandits, com.devscafe.citymustgrow.core.governance.GovernanceSettings.DEFAULT);
    }

    /** Bandits as the mod ships them (decision bandidos-e-desvantagem §6). */
    public ServerConfig(Switches switches, DetectionRules detection, int maxConcurrentWorks,
                        Lifecycle.Deadlines lifecycle, int mergeWithinBlocks, ColonySettings colonization,
                        boolean cartographerRequired, boolean vanillaTrading, Decline decline, Boom boom,
                        boolean mapShowsPlayers) {
        this(switches, detection, maxConcurrentWorks, lifecycle, mergeWithinBlocks, colonization, cartographerRequired,
                vanillaTrading, decline, boom, mapShowsPlayers, com.devscafe.citymustgrow.core.bandit.BanditSettings.DEFAULT);
    }

    /** The kingdom's map shows the other players (decision mapa-do-reino §6). */
    public ServerConfig(Switches switches, DetectionRules detection, int maxConcurrentWorks,
                        Lifecycle.Deadlines lifecycle, int mergeWithinBlocks, ColonySettings colonization,
                        boolean cartographerRequired, boolean vanillaTrading, Decline decline, Boom boom) {
        this(switches, detection, maxConcurrentWorks, lifecycle, mergeWithinBlocks, colonization, cartographerRequired,
                vanillaTrading, decline, boom, true);
    }

    /** Young villages boom as the mod ships it ({@link Boom#DEFAULT}). */
    public ServerConfig(Switches switches, DetectionRules detection, int maxConcurrentWorks,
                        Lifecycle.Deadlines lifecycle, int mergeWithinBlocks, ColonySettings colonization,
                        boolean cartographerRequired, boolean vanillaTrading, Decline decline) {
        this(switches, detection, maxConcurrentWorks, lifecycle, mergeWithinBlocks, colonization, cartographerRequired,
                vanillaTrading, decline, Boom.DEFAULT);
    }

    /** Villages decline as the mod ships it ({@link Decline#DEFAULT}). */
    public ServerConfig(Switches switches, DetectionRules detection, int maxConcurrentWorks,
                        Lifecycle.Deadlines lifecycle, int mergeWithinBlocks, ColonySettings colonization,
                        boolean cartographerRequired, boolean vanillaTrading) {
        this(switches, detection, maxConcurrentWorks, lifecycle, mergeWithinBlocks, colonization, cartographerRequired,
                vanillaTrading, Decline.DEFAULT);
    }

    /** Villagers do not trade on their own (decision villagers-oficios-e-governacao §6). */
    public ServerConfig(Switches switches, DetectionRules detection, int maxConcurrentWorks,
                        Lifecycle.Deadlines lifecycle, int mergeWithinBlocks, ColonySettings colonization,
                        boolean cartographerRequired) {
        this(switches, detection, maxConcurrentWorks, lifecycle, mergeWithinBlocks, colonization, cartographerRequired, false);
    }

    /** Without the cartographer rule (the legacy mode, R2.21). */
    public ServerConfig(Switches switches, DetectionRules detection, int maxConcurrentWorks,
                        Lifecycle.Deadlines lifecycle, int mergeWithinBlocks, ColonySettings colonization) {
        this(switches, detection, maxConcurrentWorks, lifecycle, mergeWithinBlocks, colonization, true, false);
    }

    public static final int FORMAT = 1;
    /** Only the overworld by default (R2.16): the nether and the end are off until a server turns them on. */
    public static final Switches OVERWORLD_ONLY = new Switches(Set.of(), Set.of("minecraft:the_nether", "minecraft:the_end"), Set.of());
    /** Works going at once across the server, at most. */
    public static final int DEFAULT_MAX_CONCURRENT_WORKS = 8;
    public static final ServerConfig DEFAULTS = new ServerConfig(OVERWORLD_ONLY, DetectionRules.DEFAULT,
            DEFAULT_MAX_CONCURRENT_WORKS, Lifecycle.Deadlines.DEFAULT, VillageMerger.DEFAULT_DISTANCE,
            ColonySettings.DEFAULT, true, false, Decline.DEFAULT, Boom.DEFAULT, true,
            com.devscafe.citymustgrow.core.bandit.BanditSettings.DEFAULT, com.devscafe.citymustgrow.core.governance.GovernanceSettings.DEFAULT,
            OrderSettings.DEFAULT);

    /** This config with other switches. */
    public ServerConfig with(Switches others) {
        return new ServerConfig(others, detection, maxConcurrentWorks, lifecycle, mergeWithinBlocks, colonization, cartographerRequired,
                vanillaTrading, decline, boom, mapShowsPlayers, bandits, governance, orders);
    }

    /** Reads the config from JSON; problems (unknown system, bad number, bad id) are reported and skipped. */
    public static ServerConfig parse(JsonObject json, Consumer<String> problems) {
        var offSystems = EnumSet.noneOf(Switches.System.class);
        var systems = object(json, "systems");
        if (systems != null) {
            systems.entrySet().forEach(entry -> {
                try {
                    var system = Switches.System.valueOf(entry.getKey().toUpperCase(Locale.ROOT));
                    if (!flag(entry.getValue(), true)) {
                        offSystems.add(system);
                    }
                } catch (IllegalArgumentException unknown) {
                    problems.accept("config: unknown system '" + entry.getKey() + "' in systems");
                }
            });
        }
        // Dimensions not mentioned keep their default (the overworld on, the others off).
        var offDimensions = new TreeSet<String>(OVERWORLD_ONLY.offDimensions());
        var dimensions = object(json, "dimensions");
        if (dimensions != null) {
            dimensions.entrySet().forEach(entry -> {
                if (flag(entry.getValue(), true)) {
                    offDimensions.remove(entry.getKey());
                } else {
                    offDimensions.add(entry.getKey());
                }
            });
        }
        var offVillages = new ArrayList<VillageId>();
        var villages = object(json, "villages");
        if (villages != null) {
            villages.entrySet().forEach(entry -> {
                try {
                    if (!flag(entry.getValue(), true)) {
                        offVillages.add(new VillageId(UUID.fromString(entry.getKey())));
                    }
                } catch (IllegalArgumentException bad) {
                    problems.accept("config: '" + entry.getKey() + "' in villages is not a village id");
                }
            });
        }
        var detection = object(json, "detection");
        int minHomes = whole(detection, "min_homes", DetectionRules.DEFAULT.minHomes(), 1, problems);
        int minFree = whole(detection, "min_free_residents", DetectionRules.DEFAULT.minFreeResidents(), 0, problems);
        var limits = object(json, "limits");
        int works = whole(limits, "max_concurrent_works", DEFAULT_MAX_CONCURRENT_WORKS, 1, problems);
        var lifecycle = object(json, "lifecycle");
        int abandon = whole(lifecycle, "abandon_after_days", Lifecycle.Deadlines.DEFAULT.abandonAfterDays(), 1, problems);
        int dissolve = whole(lifecycle, "dissolve_after_days", Lifecycle.Deadlines.DEFAULT.dissolveAfterDays(), 1, problems);
        if (dissolve < abandon) {
            problems.accept("config: lifecycle.dissolve_after_days must not be less than abandon_after_days; using the defaults");
            abandon = Lifecycle.Deadlines.DEFAULT.abandonAfterDays();
            dissolve = Lifecycle.Deadlines.DEFAULT.dissolveAfterDays();
        }
        return new ServerConfig(new Switches(offSystems, offDimensions, Set.copyOf(offVillages)),
                new DetectionRules(minHomes, minFree), works, new Lifecycle.Deadlines(abandon, dissolve),
                whole(lifecycle, "merge_within_blocks", VillageMerger.DEFAULT_DISTANCE, 0, problems),
                colonization(object(json, "colonization"), problems),
                flag(object(json, "cartography") == null ? null : object(json, "cartography").get("required"), true),
                flag(object(json, "trading") == null ? null : object(json, "trading").get("vanilla"), false),
                decline(object(json, "decline"), problems),
                boom(object(json, "boom"), problems),
                flag(object(json, "map") == null ? null : object(json, "map").get("show_players"), true),
                bandits(object(json, "bandits"), problems),
                governance(object(json, "governance"), problems),
                orders(object(json, "orders"), problems));
    }

    /** The governance section (decision direito-de-reinar §6): the switch and its numbers. */
    private static com.devscafe.citymustgrow.core.governance.GovernanceSettings governance(JsonObject json, Consumer<String> problems) {
        var d = com.devscafe.citymustgrow.core.governance.GovernanceSettings.DEFAULT;
        return new com.devscafe.citymustgrow.core.governance.GovernanceSettings(json == null || flag(json.get("enabled"), d.enabled()),
                whole(json, "grace_days", d.graceDays(), 0, problems),
                whole(json, "founding_distance", d.foundingDistance(), 0, problems),
                whole(json, "realms_per_player", d.realmsPerPlayer(), 0, problems),
                whole(json, "start_contentment", d.startContentment(), 0, 100, problems),
                whole(json, "famine_after_days", d.famineAfterDays(), 1, problems),
                whole(json, "riot_permille", d.riotPermille(), 0, 1000, problems),
                whole(json, "riot_cooldown_days", d.riotCooldownDays(), 0, problems),
                whole(json, "riot_loss_percent", d.riotLossPercent(), 0, 100, problems),
                whole(json, "revolt_days", d.revoltDays(), 1, problems),
                whole(json, "desert_after_days", d.desertAfterDays(), 1, problems),
                whole(json, "wage_permille", d.wagePerMille(), 0, problems));
    }

    /** The bandits section (decision bandidos-e-desvantagem §6): the switch and its numbers. */
    private static com.devscafe.citymustgrow.core.bandit.BanditSettings bandits(JsonObject json, Consumer<String> problems) {
        var d = com.devscafe.citymustgrow.core.bandit.BanditSettings.DEFAULT;
        return new com.devscafe.citymustgrow.core.bandit.BanditSettings(json == null || flag(json.get("enabled"), d.enabled()),
                whole(json, "grace_days", d.graceDays(), 0, problems),
                whole(json, "cooldown_ticks", (int) d.cooldownTicks(), 0, problems),
                whole(json, "most_per_day", d.mostPerDay(), 0, problems),
                whole(json, "base_permille", d.basePermille(), 0, 1000, problems),
                whole(json, "max_chance_permille", d.maxChancePermille(), 0, 1000, problems),
                whole(json, "hut_radius", d.hutRadius(), 1, problems),
                whole(json, "raid_radius", d.raidRadius(), 1, problems),
                whole(json, "raid_permille", d.raidPermille(), 0, 1000, problems),
                whole(json, "village_grace_days", d.villageGraceDays(), 0, problems));
    }

    /** The orders section (decision village-progression §15): the switch and its numbers. */
    private static OrderSettings orders(JsonObject json, Consumer<String> problems) {
        var d = OrderSettings.DEFAULT;
        return new OrderSettings(json == null || flag(json.get("enabled"), d.enabled()),
                whole(json, "patience_days", d.patienceDays(), 0, problems),
                whole(json, "reach_days", d.reachDays(), 0, problems),
                whole(json, "travel_days", d.travelDays(), 1, problems),
                whole(json, "reserve_emeralds", (int) d.reserveEmeralds(), 0, problems),
                whole(json, "weekly_units", (int) d.weeklyUnits(), 1, problems),
                whole(json, "weekly_emeralds", (int) d.weeklyEmeralds(), 0, problems),
                whole(json, "markup_basis_points", d.markupBasisPoints(), 0, problems),
                whole(json, "rise_basis_points", d.riseBasisPoints(), 0, problems));
    }

    /** The boom section (decision geracao-de-vilas §10): the switch and its numbers. */
    private static Boom boom(JsonObject json, Consumer<String> problems) {
        var d = Boom.DEFAULT;
        return new Boom(json == null || flag(json.get("enabled"), d.enabled()),
                whole(json, "pioneers", d.pioneers(), 0, problems),
                whole(json, "until_level", d.untilLevel(), 1, problems),
                whole(json, "arrival_permille", d.arrivalPermille(), 0, 1000, problems),
                whole(json, "most_per_day", d.mostPerDay(), 0, problems),
                whole(json, "truce_days", d.truceDays(), 0, problems));
    }

    /** The decline section (decision historia-das-vilas §4): the switch and its numbers. */
    private static Decline decline(JsonObject json, Consumer<String> problems) {
        var d = Decline.DEFAULT;
        return new Decline(json == null || flag(json.get("enabled"), d.enabled()),
                whole(json, "level_fall_after_days", d.levelFallAfterDays(), 1, problems),
                whole(json, "hard_times_per_level", d.hardTimesPerLevel(), 0, problems),
                whole(json, "grace_days", d.graceDays(), 0, problems),
                whole(json, "leave_permille", d.leavePermille(), 0, 1000, problems));
    }

    /** The colonization section (R2.20): the switch and the limits; the rest of the settings keep their defaults. */
    private static ColonySettings colonization(JsonObject json, Consumer<String> problems) {
        var d = ColonySettings.DEFAULT;
        boolean on = json != null && flag(json.get("enabled"), d.enabled());
        return new ColonySettings(on, whole(json, "isolation_radius", d.isolationRadius(), 0, problems),
                whole(json, "ramp_start_generation", d.rampStartGeneration(), 0, problems),
                whole(json, "lineage_budget", d.lineageBudget(), 1, problems), d.regionSize(),
                whole(json, "region_budget", d.regionBudget(), 1, problems),
                whole(json, "max_children", d.maxChildren(), 0, problems),
                whole(json, "settlers", d.settlers(), 1, problems), d.originMinimum(), d.base(),
                d.step(), d.site(), d.spacing(), d.minDistance(), d.maxDistance(), d.maxCandidates(),
                new Composition(whole(json, "guards", d.composition().guards(), 0, problems),
                        whole(json, "llamas", d.composition().llamas(), 0, problems),
                        whole(json, "food_days", d.composition().foodDays(), 0, problems), d.composition().materials()),
                whole(json, "loss_permille", d.lossPermille(), 0, 1000, problems),
                whole(json, "min_lots", d.minLots(), 1, problems), d.shiftRadius(), d.shiftStep(),
                whole(json, "return_after_days", d.returnAfterDays(), 0, problems))
                .withPace(new ColonySettings.Pace(whole(json, "max_colonies", d.pace().maxColonies(), 0, problems),
                        whole(json, "min_spawn_distance", d.pace().minSpawnDistance(), 0, problems),
                        whole(json, "founding_cooldown_days", d.pace().foundingCooldownDays(), 0, problems),
                        whole(json, "support_days", d.pace().supportDays(), 0, problems)));
    }

    /** The config as JSON (what is written for a new server: every switch on, every value shown). */
    public JsonObject toJson() {
        var json = new JsonObject();
        json.addProperty("format", FORMAT);
        var systems = new JsonObject();
        for (var system : Switches.System.values()) {
            systems.addProperty(system.name().toLowerCase(Locale.ROOT), !switches.offSystems().contains(system));
        }
        json.add("systems", systems);
        var dimensions = new JsonObject();
        // Written in full: the dimensions that are on (a default-off one turned on) and the ones that are off.
        OVERWORLD_ONLY.offDimensions().stream().filter(dimension -> !switches.offDimensions().contains(dimension))
                .sorted().forEach(dimension -> dimensions.addProperty(dimension, true));
        switches.offDimensions().stream().sorted().forEach(dimension -> dimensions.addProperty(dimension, false));
        json.add("dimensions", dimensions);
        var villages = new JsonObject();
        switches.offVillages().stream().map(id -> id.value().toString()).sorted()
                .forEach(id -> villages.addProperty(id, false));
        json.add("villages", villages);
        var detectionJson = new JsonObject();
        detectionJson.addProperty("min_homes", detection.minHomes());
        detectionJson.addProperty("min_free_residents", detection.minFreeResidents());
        json.add("detection", detectionJson);
        var limits = new JsonObject();
        limits.addProperty("max_concurrent_works", maxConcurrentWorks);
        json.add("limits", limits);
        var lifecycleJson = new JsonObject();
        lifecycleJson.addProperty("abandon_after_days", lifecycle.abandonAfterDays());
        lifecycleJson.addProperty("dissolve_after_days", lifecycle.dissolveAfterDays());
        lifecycleJson.addProperty("merge_within_blocks", mergeWithinBlocks);
        json.add("lifecycle", lifecycleJson);
        var colonyJson = new JsonObject();
        colonyJson.addProperty("enabled", colonization.enabled());
        colonyJson.addProperty("isolation_radius", colonization.isolationRadius());
        colonyJson.addProperty("ramp_start_generation", colonization.rampStartGeneration());
        colonyJson.addProperty("lineage_budget", colonization.lineageBudget());
        colonyJson.addProperty("region_budget", colonization.regionBudget());
        colonyJson.addProperty("max_children", colonization.maxChildren());
        colonyJson.addProperty("settlers", colonization.settlers());
        colonyJson.addProperty("guards", colonization.composition().guards());
        colonyJson.addProperty("llamas", colonization.composition().llamas());
        colonyJson.addProperty("food_days", colonization.composition().foodDays());
        colonyJson.addProperty("loss_permille", colonization.lossPermille());
        colonyJson.addProperty("min_lots", colonization.minLots());
        colonyJson.addProperty("return_after_days", colonization.returnAfterDays());
        colonyJson.addProperty("max_colonies", colonization.pace().maxColonies());
        colonyJson.addProperty("min_spawn_distance", colonization.pace().minSpawnDistance());
        colonyJson.addProperty("founding_cooldown_days", colonization.pace().foundingCooldownDays());
        colonyJson.addProperty("support_days", colonization.pace().supportDays());
        json.add("colonization", colonyJson);
        var cartographyJson = new JsonObject();
        cartographyJson.addProperty("required", cartographerRequired);
        json.add("cartography", cartographyJson);
        var tradingJson = new JsonObject();
        tradingJson.addProperty("vanilla", vanillaTrading);
        json.add("trading", tradingJson);
        var declineJson = new JsonObject();
        declineJson.addProperty("enabled", decline.enabled());
        declineJson.addProperty("level_fall_after_days", decline.levelFallAfterDays());
        declineJson.addProperty("hard_times_per_level", decline.hardTimesPerLevel());
        declineJson.addProperty("grace_days", decline.graceDays());
        declineJson.addProperty("leave_permille", decline.leavePermille());
        json.add("decline", declineJson);
        var boomJson = new JsonObject();
        boomJson.addProperty("enabled", boom.enabled());
        boomJson.addProperty("pioneers", boom.pioneers());
        boomJson.addProperty("until_level", boom.untilLevel());
        boomJson.addProperty("arrival_permille", boom.arrivalPermille());
        boomJson.addProperty("most_per_day", boom.mostPerDay());
        boomJson.addProperty("truce_days", boom.truceDays());
        json.add("boom", boomJson);
        var mapJson = new JsonObject();
        mapJson.addProperty("show_players", mapShowsPlayers);
        json.add("map", mapJson);
        var banditsJson = new JsonObject();
        banditsJson.addProperty("enabled", bandits.enabled());
        banditsJson.addProperty("grace_days", bandits.graceDays());
        banditsJson.addProperty("cooldown_ticks", bandits.cooldownTicks());
        banditsJson.addProperty("most_per_day", bandits.mostPerDay());
        banditsJson.addProperty("base_permille", bandits.basePermille());
        banditsJson.addProperty("max_chance_permille", bandits.maxChancePermille());
        banditsJson.addProperty("hut_radius", bandits.hutRadius());
        banditsJson.addProperty("raid_radius", bandits.raidRadius());
        banditsJson.addProperty("raid_permille", bandits.raidPermille());
        banditsJson.addProperty("village_grace_days", bandits.villageGraceDays());
        json.add("bandits", banditsJson);
        var governanceJson = new JsonObject();
        governanceJson.addProperty("enabled", governance.enabled());
        governanceJson.addProperty("grace_days", governance.graceDays());
        governanceJson.addProperty("founding_distance", governance.foundingDistance());
        governanceJson.addProperty("realms_per_player", governance.realmsPerPlayer());
        governanceJson.addProperty("start_contentment", governance.startContentment());
        governanceJson.addProperty("famine_after_days", governance.famineAfterDays());
        governanceJson.addProperty("riot_permille", governance.riotPermille());
        governanceJson.addProperty("riot_cooldown_days", governance.riotCooldownDays());
        governanceJson.addProperty("riot_loss_percent", governance.riotLossPercent());
        governanceJson.addProperty("revolt_days", governance.revoltDays());
        governanceJson.addProperty("desert_after_days", governance.desertAfterDays());
        governanceJson.addProperty("wage_permille", governance.wagePerMille());
        json.add("governance", governanceJson);
        var ordersJson = new JsonObject();
        ordersJson.addProperty("enabled", orders.enabled());
        ordersJson.addProperty("patience_days", orders.patienceDays());
        ordersJson.addProperty("reach_days", orders.reachDays());
        ordersJson.addProperty("travel_days", orders.travelDays());
        ordersJson.addProperty("reserve_emeralds", orders.reserveEmeralds());
        ordersJson.addProperty("weekly_units", orders.weeklyUnits());
        ordersJson.addProperty("weekly_emeralds", orders.weeklyEmeralds());
        ordersJson.addProperty("markup_basis_points", orders.markupBasisPoints());
        ordersJson.addProperty("rise_basis_points", orders.riseBasisPoints());
        json.add("orders", ordersJson);
        return json;
    }

    private static JsonObject object(JsonObject parent, String key) {
        return parent != null && parent.get(key) instanceof JsonObject object ? object : null;
    }

    private static boolean flag(com.google.gson.JsonElement value, boolean fallback) {
        return value instanceof JsonPrimitive primitive && primitive.isBoolean() ? primitive.getAsBoolean() : fallback;
    }

    private static int whole(JsonObject parent, String key, int fallback, int min, int max, Consumer<String> problems) {
        int value = whole(parent, key, fallback, min, problems);
        if (value > max) {
            problems.accept("config: " + key + " must be at most " + max + "; using " + fallback);
            return fallback;
        }
        return value;
    }

    private static int whole(JsonObject parent, String key, int fallback, int min, Consumer<String> problems) {
        if (parent == null || !parent.has(key)) {
            return fallback;
        }
        if (parent.get(key) instanceof JsonPrimitive primitive && primitive.isNumber()
                && primitive.getAsDouble() == Math.rint(primitive.getAsDouble()) && primitive.getAsInt() >= min) {
            return primitive.getAsInt();
        }
        problems.accept("config: " + key + " must be a whole number of at least " + min + "; using " + fallback);
        return fallback;
    }
}
