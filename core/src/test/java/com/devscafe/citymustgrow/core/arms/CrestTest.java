package com.devscafe.citymustgrow.core.arms;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The crest a shield can carry (armas-e-maos: village/family coats of arms). */
class CrestTest {

    @Test
    void sameOwnerAlwaysGetsTheSameCrest() {
        assertThat(Crest.of("Alder's Reach")).isEqualTo(Crest.of("Alder's Reach"));
    }

    @Test
    void differentOwnersUsuallyGetDifferentCrests() {
        Set<Crest> crests = new HashSet<>();
        for (int i = 0; i < 40; i++) {
            crests.add(Crest.of("village-" + i));
        }
        assertThat(crests.size()).isGreaterThan(20);
    }

    @Test
    void neverPicksAnEmptyPatternOrColour() {
        Crest crest = Crest.of("");
        assertThat(crest.pattern()).isNotBlank();
        assertThat(crest.dyeColor()).isNotBlank();
    }
}
