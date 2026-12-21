package com.devscafe.citymustgrow.client.figure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

class FigureSizeTest {

    @Test
    void someone_standing_takes_their_height_and_a_little_over_and_rests_a_little_turned() {
        var size = FigureSize.standing(1.95f);

        assertThat(size.height()).isCloseTo(1.95f + FigureSize.HEADROOM, within(0.001f));
        assertThat(size.width()).isEqualTo(FigureSize.PERSON_WIDTH);
        assertThat(size.rest()).isEqualTo(FigureSize.PERSON_REST);
    }

    @Test
    void a_rider_stands_as_high_as_his_head_on_the_saddle_and_as_wide_as_the_horse_is_long() {
        // A horse: 1.6 tall, 1.4 wide, the saddle 0.84 up.
        var size = FigureSize.riding(0.84f, 1.95f, 1.6f, 1.4f);

        assertThat(size.height()).isCloseTo(0.84f + 1.95f + FigureSize.HEADROOM, within(0.001f));
        assertThat(size.width()).isCloseTo(1.4f * FigureSize.LENGTH_PER_WIDTH, within(0.001f));
        assertThat(size.rest()).as("the horse shows its flank").isEqualTo(FigureSize.RIDER_REST);
        assertThat(Math.abs(size.rest())).isGreaterThan(Math.abs(FigureSize.standing(1.95f).rest()));
    }

    @Test
    void a_child_on_a_tall_beast_is_as_tall_as_the_beast_and_a_pony_no_narrower_than_a_person() {
        var size = FigureSize.riding(0.5f, 0.9f, 2.0f, 0.5f);

        assertThat(size.height()).isCloseTo(2.0f + FigureSize.HEADROOM, within(0.001f));
        assertThat(size.width()).isEqualTo(FigureSize.PERSON_WIDTH);
    }
}
