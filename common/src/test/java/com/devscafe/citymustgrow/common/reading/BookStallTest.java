package com.devscafe.citymustgrow.common.reading;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class BookStallTest {

    @Test
    void a_book_costs_its_price_at_least_one_emerald_and_at_most_a_stack() {
        assertThat(BookStall.price(0)).isEqualTo(1);
        assertThat(BookStall.price(18)).isEqualTo(18);
        assertThat(BookStall.price(500)).isEqualTo(64);
    }

    @Test
    void the_days_roll_is_the_same_for_a_world_and_a_day_and_another_the_next_day() {
        assertThat(BookStall.seed(42, 7)).isEqualTo(BookStall.seed(42, 7));
        assertThat(BookStall.seed(42, 8)).isNotEqualTo(BookStall.seed(42, 7));
        assertThat(BookStall.seed(43, 7)).isNotEqualTo(BookStall.seed(42, 7));
    }
}
