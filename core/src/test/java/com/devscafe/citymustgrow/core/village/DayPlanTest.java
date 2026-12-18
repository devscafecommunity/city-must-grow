package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DayPlanTest {

    @Test
    void the_day_goes_from_waking_to_work_to_the_bell_to_bed() {
        assertThat(DayPlan.at(0)).isEqualTo(DayPlan.Part.WAKING);
        assertThat(DayPlan.at(1_999)).isEqualTo(DayPlan.Part.WAKING);
        assertThat(DayPlan.at(2_000)).isEqualTo(DayPlan.Part.WORK);
        assertThat(DayPlan.at(9_000)).isEqualTo(DayPlan.Part.MEET);
        assertThat(DayPlan.at(11_500)).isEqualTo(DayPlan.Part.EVENING);
        assertThat(DayPlan.at(12_000)).isEqualTo(DayPlan.Part.SLEEP);
        assertThat(DayPlan.at(23_999)).isEqualTo(DayPlan.Part.SLEEP);
    }

    @Test
    void only_the_time_of_day_counts_and_no_trade_means_no_work() {
        assertThat(DayPlan.at(5 * DayPlan.DAY + 3_000)).isEqualTo(DayPlan.Part.WORK);
        assertThat(DayPlan.at(-1)).isEqualTo(DayPlan.Part.SLEEP);
        assertThat(DayPlan.forSomeoneOfNoTrade(3_000)).isEqualTo(DayPlan.Part.EVENING);
        assertThat(DayPlan.forSomeoneOfNoTrade(13_000)).isEqualTo(DayPlan.Part.SLEEP);
    }
}
