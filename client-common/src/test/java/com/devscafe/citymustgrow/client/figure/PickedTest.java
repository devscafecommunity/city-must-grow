package com.devscafe.citymustgrow.client.figure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class PickedTest {

    record Person(String name, int health) {
    }

    private static final Person ANA = new Person("Ana", 100);
    private static final Person RUI = new Person("Rui", 80);
    private static final Person BRAS = new Person("Brás", 50);

    @Test
    void until_a_row_is_clicked_the_first_shown_is_on_the_stage() {
        var picked = new Picked<Person>(Person::name);

        assertThat(picked.in(List.of(ANA, RUI))).contains(ANA);
        assertThat(picked.is(ANA, List.of(ANA, RUI))).isTrue();
        assertThat(picked.is(RUI, List.of(ANA, RUI))).isFalse();
        assertThat(picked.in(List.of())).as("nobody shown: nobody on the stage").isEmpty();
    }

    @Test
    void the_clicked_one_stays_picked_by_who_they_are_even_when_the_list_is_sent_again() {
        var picked = new Picked<Person>(Person::name);

        picked.pick(RUI);

        var resent = List.of(ANA, new Person("Rui", 40), BRAS);
        assertThat(picked.in(resent)).as("the fresh entry of the same person").contains(new Person("Rui", 40));
        assertThat(picked.is(new Person("Rui", 40), resent)).isTrue();
        assertThat(picked.is(ANA, resent)).isFalse();
    }

    @Test
    void one_filtered_out_gives_the_stage_to_the_first_shown_and_comes_back_with_the_filter() {
        var picked = new Picked<Person>(Person::name);
        picked.pick(BRAS);

        assertThat(picked.in(List.of(ANA, RUI))).contains(ANA);
        assertThat(picked.in(List.of(ANA, RUI, BRAS))).as("still the one the player clicked").contains(BRAS);
    }
}
