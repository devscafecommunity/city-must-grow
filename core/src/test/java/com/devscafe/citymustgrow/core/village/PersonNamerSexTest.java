package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.kernel.SimRandom;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** A person is a man or a woman by their given name, so the face they wear agrees with it (playtest 2026-12-19). */
class PersonNamerSexTest {

    @Test
    void the_names_of_women_and_men_are_told_apart() {
        assertThat(List.of("Ana", "Maria", "Rita", "Elisa", "Violante", "Inês", "Graça", "Isabel", "Alice", "Raquel"))
                .allMatch(PersonNamer::feminine);
        assertThat(List.of("Sancho", "Carlos", "Henrique", "João", "Tomás", "Nuno", "Lourenço", "Simão", "Duarte", "Vicente"))
                .noneMatch(PersonNamer::feminine);
    }

    @Test
    void every_given_name_drawn_is_one_or_the_other_and_both_are_drawn() {
        var names = PersonNamer.givenNames();
        long women = names.stream().filter(PersonNamer::feminine).count();
        assertThat(women).as("about half the names are women's").isBetween(names.size() / 3L, names.size() * 2L / 3);
        var namer = PersonNamer.defaults();
        var random = SimRandom.seeded(42);
        var drawn = java.util.stream.IntStream.range(0, 400).mapToObj(i -> namer.given(random)).toList();
        assertThat(drawn).anyMatch(PersonNamer::feminine).anyMatch(name -> !PersonNamer.feminine(name));
    }

    @Test
    void a_name_from_elsewhere_is_told_by_its_ending() {
        assertThat(PersonNamer.feminine("Urraca")).isTrue();
        assertThat(PersonNamer.feminine("Gertrudia")).isTrue();
        assertThat(PersonNamer.feminine("Bartolomeu")).isFalse();
        var ana = new Inhabitant(new InhabitantId(new UUID(1, 2)), "Ana", "Reis", List.of(), Optional.empty(), 0,
                Inhabitant.State.LIVING, 0, Optional.empty());
        assertThat(ana.feminine()).isTrue();
    }
}
