package com.devscafe.citymustgrow.core.defense.cavalry;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** A blow struck from a horse on the move hits harder: a trot +2, a gallop +4. */
class ChargeTest {

    @ParameterizedTest(name = "{0} blocks a tick -> +{1}")
    @CsvSource({
            "0.0, 0",
            "0.10, 0",
            "0.2499, 0",
            "0.25, 2",
            "0.40, 2",
            "0.4499, 2",
            "0.45, 4",
            "0.9, 4",
    })
    void bonusByTheHorsesPace(double blocksPerTick, double bonus) {
        assertThat(Charge.bonus(blocksPerTick)).isEqualTo(bonus);
    }
}
