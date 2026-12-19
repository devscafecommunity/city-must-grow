package com.devscafe.citymustgrow.ui.layout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

/** How a figure is fitted into its box and turned (decision ui-kit §figuras). */
class StageTest {

    private static final float PERSON_HEIGHT = 1.8f;
    private static final float PERSON_WIDTH = 1.0f;

    @Test
    void a_person_in_a_tall_box_is_as_tall_as_the_box_less_its_margins() {
        var fit = Stage.fit(150, 200, PERSON_HEIGHT, PERSON_WIDTH);

        assertThat(fit.scale() * PERSON_HEIGHT).isCloseTo(200 - 2 * Stage.MARGIN, within(0.01f));
        assertThat(fit.lift()).as("its middle on the box's middle").isCloseTo(PERSON_HEIGHT / 2, within(0.001f));
    }

    @Test
    void a_rider_in_a_low_wide_box_is_fitted_by_its_width_when_the_horse_is_longer_than_the_box_allows() {
        float height = 2.6f;
        float width = 2.4f;

        var fit = Stage.fit(80, 200, height, width);

        assertThat(fit.scale() * width).as("the horse turns inside the box").isCloseTo(80 - 2 * Stage.MARGIN, within(0.01f));
        assertThat(fit.scale() * height).isLessThan(200 - 2 * Stage.MARGIN);
    }

    @Test
    void a_box_too_small_or_a_model_of_no_size_draws_nothing() {
        assertThat(Stage.fit(4, 4, PERSON_HEIGHT, PERSON_WIDTH).scale()).isZero();
        assertThat(Stage.fit(100, 100, 0, PERSON_WIDTH).scale()).isZero();
        assertThat(Stage.fit(100, 100, PERSON_HEIGHT, 0).scale()).isZero();
        assertThat(Stage.fit(100, 100, PERSON_HEIGHT, PERSON_WIDTH).shown()).isTrue();
        assertThat(Stage.fit(4, 4, PERSON_HEIGHT, PERSON_WIDTH).shown()).isFalse();
    }

    @Test
    void left_alone_it_sways_gently_about_its_rest() {
        var turn = new Turn(30, 0);

        assertThat(turn.yaw(0)).isCloseTo(30, within(0.001f));
        assertThat(turn.yaw(Turn.PERIOD_MS / 4)).as("a quarter of the way: furthest one side")
                .isCloseTo(30 + Turn.SWAY, within(0.01f));
        assertThat(turn.yaw(3 * Turn.PERIOD_MS / 4)).isCloseTo(30 - Turn.SWAY, within(0.01f));
        for (long t = 0; t < 2 * Turn.PERIOD_MS; t += 97) {
            assertThat(turn.yaw(t)).isBetween(30 - Turn.SWAY, 30 + Turn.SWAY);
        }
    }

    @Test
    void dragged_it_turns_with_the_pointer_and_stops_swaying() {
        var turn = new Turn(30, 0);

        turn.drag(10);

        float held = turn.yaw(Turn.PERIOD_MS / 4);
        assertThat(held).isCloseTo(30 + 10 * Turn.DEGREES_PER_PIXEL, within(0.001f));
        assertThat(turn.yaw(3 * Turn.PERIOD_MS / 4)).as("the player turned it: it stays").isEqualTo(held);
        turn.drag(-20);
        assertThat(turn.yaw(0)).isCloseTo(30 - 10 * Turn.DEGREES_PER_PIXEL, within(0.001f));
        assertThat(turn.dragged()).isTrue();
        assertThat(new Turn(0, 0).dragged()).isFalse();
    }

    @Test
    void turned_all_the_way_round_it_comes_back_to_where_it_was() {
        var turn = new Turn(0, 0);

        turn.drag(360 / Turn.DEGREES_PER_PIXEL);

        assertThat(turn.yaw(0)).isCloseTo(0, within(0.01f));
        turn.drag(-90 / Turn.DEGREES_PER_PIXEL);
        assertThat(turn.yaw(0)).isCloseTo(-90, within(0.01f));
        turn.drag(1090 / Turn.DEGREES_PER_PIXEL);
        assertThat(turn.yaw(0)).as("three turns and 280 degrees on: 80 short of where it was").isCloseTo(-80, within(0.01f));
    }
}
