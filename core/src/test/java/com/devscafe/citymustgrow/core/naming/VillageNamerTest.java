package com.devscafe.citymustgrow.core.naming;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.village.Landscape;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class VillageNamerTest {

    private final VillageNamer namer = VillageNamer.defaults();

    @Test
    void same_random_state_gives_the_same_name() {
        assertThat(namer.name(Landscape.PLAINS, SimRandom.seeded(5), Set.of()))
                .isEqualTo(namer.name(Landscape.PLAINS, SimRandom.seeded(5), Set.of()));
    }

    @ParameterizedTest
    @EnumSource(Landscape.class)
    void every_landscape_has_names(Landscape landscape) {
        assertThat(namer.name(landscape, SimRandom.seeded(1), Set.of())).isNotBlank();
    }

    @Test
    void names_reflect_the_landscape() {
        var desert = namer.name(Landscape.DESERT, SimRandom.seeded(3), Set.of());
        var snowy = namer.name(Landscape.SNOWY, SimRandom.seeded(3), Set.of());

        assertThat(namer.vocabulary(Landscape.DESERT).prefixes()).anyMatch(desert::startsWith);
        assertThat(namer.vocabulary(Landscape.SNOWY).prefixes()).anyMatch(snowy::startsWith);
    }

    @Test
    void never_repeats_a_taken_name() {
        var taken = new HashSet<String>();
        var random = SimRandom.seeded(9);

        for (int i = 0; i < 200; i++) {
            assertThat(taken.add(namer.name(Landscape.PLAINS, random, taken))).isTrue();
        }
    }
}
