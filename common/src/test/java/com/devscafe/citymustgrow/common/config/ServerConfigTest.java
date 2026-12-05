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
}
