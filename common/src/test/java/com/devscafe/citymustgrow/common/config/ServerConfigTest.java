package com.devscafe.citymustgrow.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.app.DetectionRules;
import com.devscafe.citymustgrow.core.app.Switches.System;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ServerConfigTest {

    private static JsonObject json(String text) {
        return net.minecraft.util.GsonHelper.parse(text);
    }

    @Test
    void the_defaults_round_trip_through_json() {
        var problems = new ArrayList<String>();

        var parsed = ServerConfig.parse(ServerConfig.DEFAULTS.toJson(), problems::add);

        assertThat(parsed).isEqualTo(ServerConfig.DEFAULTS);
        assertThat(problems).isEmpty();
    }

    @Test
    void a_config_with_other_switches_keeps_all_else_and_the_avenues_are_a_system_of_the_file() {
        var problems = new ArrayList<String>();
        var hidden = ServerConfig.parse(json("""
                {"map": {"show_players": false}, "decline": {"level_fall_after_days": 3}, "systems": {"avenues": false}}
                """), problems::add);
        assertThat(problems).isEmpty();
        assertThat(hidden.switches().enabled(System.AVENUES, "minecraft:overworld")).as("avenues, switched off in the file").isFalse();
        assertThat(ServerConfig.DEFAULTS.switches().enabled(System.AVENUES, "minecraft:overworld")).as("avenues, by default").isTrue();

        var on = hidden.with(ServerConfig.DEFAULTS.switches());

        assertThat(on.switches().enabled(System.AVENUES, "minecraft:overworld")).isTrue();
        assertThat(on.mapShowsPlayers()).isFalse();
        assertThat(on.decline().levelFallAfterDays()).isEqualTo(3);
        assertThat(on).isEqualTo(new ServerConfig(ServerConfig.DEFAULTS.switches(), hidden.detection(), hidden.maxConcurrentWorks(),
                hidden.lifecycle(), hidden.mergeWithinBlocks(), hidden.colonization(), hidden.cartographerRequired(), hidden.vanillaTrading(),
                hidden.decline(), hidden.boom(), hidden.mapShowsPlayers(), hidden.bandits(), hidden.governance(), hidden.orders()));
    }

    @Test
    void a_server_may_hide_the_players_from_the_kingdoms_map() {
        var problems = new ArrayList<String>();

        assertThat(ServerConfig.parse(json("{}"), problems::add).mapShowsPlayers()).isTrue();
        var hidden = ServerConfig.parse(json("""
                {"map": {"show_players": false}}"""), problems::add);

        assertThat(hidden.mapShowsPlayers()).isFalse();
        assertThat(ServerConfig.parse(hidden.toJson(), problems::add)).isEqualTo(hidden);
        assertThat(problems).isEmpty();
    }

    @Test
    void switches_and_minimums_are_read() {
        var problems = new ArrayList<String>();

        var config = ServerConfig.parse(json("""
                {"systems": {"trade": false, "defense": true},
                 "dimensions": {"minecraft:the_nether": false},
                 "villages": {"00000000-0000-0000-0000-000000000001": false},
                 "detection": {"min_homes": 5, "min_free_residents": 2}}"""), problems::add);

        assertThat(config.switches().enabled(System.TRADE, "minecraft:overworld")).isFalse();
        assertThat(config.switches().enabled(System.DEFENSE, "minecraft:overworld")).isTrue();
        assertThat(config.switches().enabled(System.ECONOMY, "minecraft:the_nether")).isFalse();
        assertThat(config.switches().offVillages()).hasSize(1);
        assertThat(config.detection()).isEqualTo(new DetectionRules(5, 2));
        assertThat(problems).isEmpty();
    }

    @Test
    void bad_values_are_reported_and_defaults_kept() {
        var problems = new ArrayList<String>();

        var config = ServerConfig.parse(json("""
                {"systems": {"magic": false}, "villages": {"nope": false}, "detection": {"min_homes": 0}}"""),
                problems::add);

        assertThat(config).isEqualTo(ServerConfig.DEFAULTS);
        assertThat(problems).hasSize(3);
    }

    @Test
    void a_missing_file_is_written_with_the_defaults_and_a_bad_one_keeps_the_config(@TempDir Path world) throws Exception {
        var file = new ConfigFile();
        var problems = new ArrayList<String>();

        assertThat(file.reload(world, problems::add)).isTrue();
        assertThat(world.resolve(ConfigFile.PATH)).exists();

        Files.writeString(world.resolve(ConfigFile.PATH), "{\"systems\": {\"trade\": false}}");
        assertThat(file.reload(world, problems::add)).isTrue();
        assertThat(file.config().switches().offSystems()).containsExactly(System.TRADE);

        Files.writeString(world.resolve(ConfigFile.PATH), "not json");
        assertThat(file.reload(world, problems::add)).isFalse();
        assertThat(file.config().switches().offSystems()).containsExactly(System.TRADE);
        assertThat(problems).hasSize(1);
    }

    @Test
    void only_the_overworld_is_on_by_default_and_a_server_can_turn_others_on() {
        var defaults = ServerConfig.parse(json("{}"), message -> { });

        assertThat(defaults.switches().dimensionEnabled("minecraft:overworld")).isTrue();
        assertThat(defaults.switches().dimensionEnabled("minecraft:the_nether")).isFalse();

        var nether = ServerConfig.parse(json("{\"dimensions\": {\"minecraft:the_nether\": true}}"), message -> { });
        assertThat(nether.switches().dimensionEnabled("minecraft:the_nether")).isTrue();
        assertThat(nether.switches().dimensionEnabled("minecraft:the_end")).isFalse();
        assertThat(ServerConfig.parse(nether.toJson(), message -> { })).isEqualTo(nether);
    }

    @Test
    void the_limit_of_works_is_read_and_must_be_at_least_one() {
        var problems = new ArrayList<String>();

        assertThat(ServerConfig.parse(json("{\"limits\": {\"max_concurrent_works\": 3}}"), problems::add)
                .maxConcurrentWorks()).isEqualTo(3);
        assertThat(ServerConfig.parse(json("{\"limits\": {\"max_concurrent_works\": 0}}"), problems::add)
                .maxConcurrentWorks()).isEqualTo(ServerConfig.DEFAULT_MAX_CONCURRENT_WORKS);
        assertThat(problems).hasSize(1);
    }

    @Test
    void the_lifecycle_deadlines_are_read_and_must_be_in_order() {
        var problems = new ArrayList<String>();

        var config = ServerConfig.parse(json("{\"lifecycle\": {\"abandon_after_days\": 3, \"dissolve_after_days\": 10, \"merge_within_blocks\": 0}}"),
                problems::add);
        assertThat(config.mergeWithinBlocks()).isZero();
        assertThat(config.lifecycle()).isEqualTo(new com.devscafe.citymustgrow.core.village.Lifecycle.Deadlines(3, 10));
        assertThat(ServerConfig.parse(config.toJson(), problems::add)).isEqualTo(config);
        assertThat(problems).isEmpty();

        var inverted = ServerConfig.parse(json("{\"lifecycle\": {\"abandon_after_days\": 20, \"dissolve_after_days\": 10}}"),
                problems::add);
        assertThat(inverted.lifecycle()).isEqualTo(com.devscafe.citymustgrow.core.village.Lifecycle.Deadlines.DEFAULT);
        assertThat(problems).hasSize(1);
    }

    @Test
    void how_villages_decline_is_read_written_back_and_can_be_turned_off() {
        var problems = new ArrayList<String>();

        assertThat(ServerConfig.parse(json("{}"), problems::add).decline())
                .isEqualTo(com.devscafe.citymustgrow.core.village.Decline.DEFAULT);
        var config = ServerConfig.parse(json("{\"decline\": {\"enabled\": false, \"level_fall_after_days\": 5, "
                + "\"hard_times_per_level\": 12, \"grace_days\": 2, \"leave_permille\": 50}}"), problems::add);

        assertThat(config.decline()).isEqualTo(new com.devscafe.citymustgrow.core.village.Decline(false, 5, 12, 2, 50));
        assertThat(ServerConfig.parse(config.toJson(), problems::add)).isEqualTo(config);
        assertThat(problems).isEmpty();

        var bad = ServerConfig.parse(json("{\"decline\": {\"level_fall_after_days\": 0, \"leave_permille\": 1001}}"),
                problems::add);
        assertThat(bad.decline()).isEqualTo(com.devscafe.citymustgrow.core.village.Decline.DEFAULT);
        assertThat(problems).hasSize(2);
    }

    @Test
    void the_founding_boom_is_read_written_back_and_can_be_turned_off() {
        var problems = new ArrayList<String>();

        assertThat(ServerConfig.parse(json("{}"), problems::add).boom())
                .isEqualTo(com.devscafe.citymustgrow.core.village.Boom.DEFAULT);
        var config = ServerConfig.parse(json("{\"boom\": {\"enabled\": false, \"pioneers\": 6, \"until_level\": 4, "
                + "\"arrival_permille\": 250, \"most_per_day\": 3, \"truce_days\": 2}}"), problems::add);

        assertThat(config.boom()).isEqualTo(new com.devscafe.citymustgrow.core.village.Boom(false, 6, 4, 250, 3, 2));
        assertThat(ServerConfig.parse(config.toJson(), problems::add)).isEqualTo(config);
        assertThat(problems).isEmpty();

        var bad = ServerConfig.parse(json("{\"boom\": {\"until_level\": 0, \"arrival_permille\": 2000}}"), problems::add);
        assertThat(bad.boom()).isEqualTo(com.devscafe.citymustgrow.core.village.Boom.DEFAULT);
        assertThat(problems).hasSize(2);
    }

    @Test
    void the_colonization_pace_is_read_and_written_back() {
        var problems = new ArrayList<String>();

        var config = ServerConfig.parse(json("{\"colonization\": {\"max_colonies\": 5, \"min_spawn_distance\": 300, "
                + "\"founding_cooldown_days\": 7, \"support_days\": 2}}"), problems::add);

        assertThat(config.colonization().pace()).isEqualTo(new com.devscafe.citymustgrow.core.colony.ColonySettings.Pace(5, 300, 7, 2));
        assertThat(ServerConfig.parse(config.toJson(), problems::add).colonization().pace()).isEqualTo(config.colonization().pace());
        assertThat(problems).isEmpty();
    }

    @Test
    void villagers_keep_their_vanilla_trades_only_if_the_config_says_so() {
        var problems = new ArrayList<String>();

        assertThat(ServerConfig.parse(json("{}"), problems::add).vanillaTrading()).isFalse();
        assertThat(ServerConfig.DEFAULTS.toJson().getAsJsonObject("trading").get("vanilla").getAsBoolean()).isFalse();
        var trading = ServerConfig.parse(json("{\"trading\": {\"vanilla\": true}}"), problems::add);

        assertThat(trading.vanillaTrading()).isTrue();
        assertThat(ServerConfig.parse(trading.toJson(), problems::add).vanillaTrading()).isTrue();
        assertThat(problems).isEmpty();
    }

    @Test
    void the_cartographer_rule_is_on_unless_the_config_turns_it_off() {
        var problems = new ArrayList<String>();

        assertThat(ServerConfig.parse(json("{}"), problems::add).cartographerRequired()).isTrue();
        var off = ServerConfig.parse(json("{\"cartography\": {\"required\": false}}"), problems::add);

        assertThat(off.cartographerRequired()).isFalse();
        assertThat(ServerConfig.parse(off.toJson(), problems::add).cartographerRequired()).isFalse();
        assertThat(problems).isEmpty();
    }

    @Test
    void the_colonization_limits_are_read_checked_and_written_back() {
        var problems = new ArrayList<String>();

        var config = ServerConfig.parse(json("{\"colonization\": {\"enabled\": true, \"ramp_start_generation\": 4, "
                + "\"lineage_budget\": 5, \"region_budget\": 3, \"max_children\": 1, \"isolation_radius\": 300}}"), problems::add);

        assertThat(config.colonization().enabled()).isTrue();
        assertThat(config.colonization().rampStartGeneration()).isEqualTo(4);
        assertThat(config.colonization().lineageBudget()).isEqualTo(5);
        assertThat(config.colonization().regionBudget()).isEqualTo(3);
        assertThat(config.colonization().maxChildren()).isEqualTo(1);
        assertThat(config.colonization().isolationRadius()).isEqualTo(300);
        assertThat(ServerConfig.parse(config.toJson(), problems::add)).isEqualTo(config);
        assertThat(problems).isEmpty();
    }

    @Test
    void colonization_is_off_by_default_and_bad_limits_keep_their_defaults() {
        var problems = new ArrayList<String>();

        assertThat(ServerConfig.parse(json("{}"), problems::add).colonization().enabled()).isFalse();
        var bad = ServerConfig.parse(json("{\"colonization\": {\"lineage_budget\": 0, \"max_children\": -1}}"), problems::add);

        assertThat(bad.colonization().lineageBudget()).isEqualTo(com.devscafe.citymustgrow.core.colony.ColonySettings.DEFAULT.lineageBudget());
        assertThat(bad.colonization().maxChildren()).isEqualTo(com.devscafe.citymustgrow.core.colony.ColonySettings.DEFAULT.maxChildren());
        assertThat(problems).hasSize(2);
    }

    @Test
    void the_expedition_and_the_foundation_are_configurable() {
        var problems = new ArrayList<String>();

        var config = ServerConfig.parse(json("{\"colonization\": {\"settlers\": 6, \"guards\": 2, \"llamas\": 3, "
                + "\"food_days\": 9, \"loss_permille\": 100, \"min_lots\": 3, \"return_after_days\": 5}}"), problems::add)
                .colonization();

        assertThat(config.settlers()).isEqualTo(6);
        assertThat(config.composition().guards()).isEqualTo(2);
        assertThat(config.people()).isEqualTo(8);
        assertThat(config.composition().llamas()).isEqualTo(3);
        assertThat(config.composition().foodDays()).isEqualTo(9);
        assertThat(config.lossPermille()).isEqualTo(100);
        assertThat(config.minLots()).isEqualTo(3);
        assertThat(config.returnAfterDays()).isEqualTo(5);
        assertThat(ServerConfig.parse(ServerConfig.parse(json("{\"colonization\": {\"settlers\": 6}}"), problems::add).toJson(),
                problems::add).colonization().settlers()).isEqualTo(6);
        assertThat(problems).isEmpty();
    }

    @Test
    void a_chance_above_one_thousandth_is_refused() {
        var problems = new ArrayList<String>();

        var config = ServerConfig.parse(json("{\"colonization\": {\"loss_permille\": 2000, \"settlers\": 0}}"), problems::add);

        assertThat(config.colonization().lossPermille())
                .isEqualTo(com.devscafe.citymustgrow.core.colony.ColonySettings.DEFAULT.lossPermille());
        assertThat(config.colonization().settlers())
                .isEqualTo(com.devscafe.citymustgrow.core.colony.ColonySettings.DEFAULT.settlers());
        assertThat(problems).hasSize(2);
    }

    @Test
    void how_villages_order_what_they_cannot_gather_is_read_written_back_and_can_be_turned_off() {
        var problems = new ArrayList<String>();

        assertThat(ServerConfig.parse(json("{}"), problems::add).orders())
                .isEqualTo(com.devscafe.citymustgrow.core.order.OrderSettings.DEFAULT);
        var config = ServerConfig.parse(json("{\"orders\": {\"enabled\": false, \"patience_days\": 5, \"reach_days\": 7, "
                + "\"travel_days\": 3, \"reserve_emeralds\": 64, \"weekly_units\": 256, \"weekly_emeralds\": 40, "
                + "\"markup_basis_points\": 2500, \"rise_basis_points\": 5000}}"), problems::add);

        assertThat(config.orders()).isEqualTo(new com.devscafe.citymustgrow.core.order.OrderSettings(false, 5, 7, 3, 64, 256, 40,
                2_500, 5_000));
        assertThat(ServerConfig.parse(config.toJson(), problems::add)).isEqualTo(config);
        assertThat(problems).isEmpty();

        var bad = ServerConfig.parse(json("{\"orders\": {\"travel_days\": 0, \"weekly_units\": 0}}"), problems::add);
        assertThat(bad.orders()).isEqualTo(com.devscafe.citymustgrow.core.order.OrderSettings.DEFAULT);
        assertThat(problems).hasSize(2);
    }
}
