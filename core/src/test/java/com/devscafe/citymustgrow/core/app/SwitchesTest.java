package com.devscafe.citymustgrow.core.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.app.Switches.System;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SwitchesTest {

    private static final VillageId SLEEPY = new VillageId(new UUID(0, 1));
    private static final VillageId BUSY = new VillageId(new UUID(0, 2));

    @Test
    void everything_is_on_by_default() {
        assertThat(Switches.ALL_ON.enabled(System.DEFENSE, "minecraft:overworld", SLEEPY)).isTrue();
    }

    @Test
    void a_system_can_be_off_everywhere() {
        var switches = new Switches(Set.of(System.TRADE), Set.of(), Set.of());

        assertThat(switches.enabled(System.TRADE, "minecraft:overworld")).isFalse();
        assertThat(switches.enabled(System.ECONOMY, "minecraft:overworld")).isTrue();
    }

    @Test
    void a_dimension_can_be_off_for_every_system() {
        var switches = new Switches(Set.of(), Set.of("minecraft:the_nether"), Set.of());

        assertThat(switches.enabled(System.ECONOMY, "minecraft:the_nether")).isFalse();
        assertThat(switches.enabled(System.ECONOMY, "minecraft:overworld")).isTrue();
    }

    @Test
    void a_village_can_be_off_without_touching_the_others() {
        var switches = new Switches(Set.of(), Set.of(), Set.of(SLEEPY));

        assertThat(switches.enabled(System.ECONOMY, "minecraft:overworld", SLEEPY)).isFalse();
        assertThat(switches.enabled(System.ECONOMY, "minecraft:overworld", BUSY)).isTrue();
    }
}
