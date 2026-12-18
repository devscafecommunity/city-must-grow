package com.devscafe.citymustgrow.common.worldgen;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.app.GrowthReplay;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.lifecycle.BeforeContainer;

/**
 * The formula is monotone (docs/decisions/formula-das-vilas.md §2): a village grown n steps is the
 * start of the same village grown further, so a hamlet is the beginning of the city it would be.
 */
class GrowthReplayPrefixProperties {

    static final int LONGEST = 30;
    static GrowthReplay.Result longest;

    @BeforeContainer
    static void grow() throws Exception {
        GrowthReplayTest.load();
        longest = GrowthReplayTest.replay(GrowthReplayTest.HILLS, GrowthReplay.Goal.steps(LONGEST));
    }

    @Property(tries = 6)
    void growing_n_steps_is_the_start_of_growing_further(@ForAll @IntRange(min = 1, max = LONGEST) int n) {
        var grown = GrowthReplayTest.replay(GrowthReplayTest.HILLS, GrowthReplay.Goal.steps(n));

        assertThat(grown.steps()).isEqualTo(longest.steps().subList(0, n));
        assertThat(grown.stop()).isEqualTo(GrowthReplay.Stop.STEPS);
    }
}
