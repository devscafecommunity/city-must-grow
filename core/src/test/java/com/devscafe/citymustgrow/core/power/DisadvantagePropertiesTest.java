package com.devscafe.citymustgrow.core.power;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.List;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;

/** The disadvantage's laws (decision bandidos-e-desvantagem §2.3), for any two groups. */
class DisadvantagePropertiesTest {

    @Provide
    Arbitrary<Fighter> fighter() {
        return Combinators.combine(Arbitraries.doubles().between(0.5, 60), Arbitraries.doubles().between(0, 30),
                Arbitraries.doubles().between(0.5, 20), Arbitraries.doubles().between(0.5, 2)).as(Fighter::new);
    }

    @Provide
    Arbitrary<List<Fighter>> group() {
        return fighter().list().ofMinSize(1).ofMaxSize(12);
    }

    @Property(tries = 1000)
    void swapping_the_sides_swaps_the_sign(@ForAll("group") List<Fighter> us, @ForAll("group") List<Fighter> them) {
        assertThat(Disadvantage.of(Strength.of(us), Strength.of(them)))
                .isCloseTo(-Disadvantage.of(Strength.of(them), Strength.of(us)), within(1e-9));
    }

    @Property(tries = 1000)
    void another_on_their_side_never_lowers_it(@ForAll("group") List<Fighter> us, @ForAll("group") List<Fighter> them,
                                               @ForAll("fighter") Fighter joins) {
        var more = new ArrayList<>(them);
        more.add(joins);
        assertThat(Disadvantage.of(Strength.of(us), Strength.of(more)))
                .isGreaterThanOrEqualTo(Disadvantage.of(Strength.of(us), Strength.of(them)));
    }

    @Property(tries = 1000)
    void another_on_our_side_never_raises_it(@ForAll("group") List<Fighter> us, @ForAll("group") List<Fighter> them,
                                             @ForAll("fighter") Fighter joins) {
        var more = new ArrayList<>(us);
        more.add(joins);
        assertThat(Disadvantage.of(Strength.of(more), Strength.of(them)))
                .isLessThanOrEqualTo(Disadvantage.of(Strength.of(us), Strength.of(them)));
    }

    @Property(tries = 1000)
    void a_better_armed_enemy_never_lowers_it(@ForAll("group") List<Fighter> us, @ForAll("group") List<Fighter> them,
                                              @ForAll("fighter") Fighter enemy) {
        var plain = new ArrayList<>(them);
        plain.add(enemy);
        var armed = new ArrayList<>(them);
        armed.add(new Fighter(enemy.health(), enemy.armor() + 5, enemy.attack() + 2, enemy.skill()));
        assertThat(Disadvantage.of(Strength.of(us), Strength.of(armed)))
                .isGreaterThanOrEqualTo(Disadvantage.of(Strength.of(us), Strength.of(plain)));
    }

    @Property(tries = 1000)
    void it_stays_within_its_limits(@ForAll("group") List<Fighter> us, @ForAll("group") List<Fighter> them) {
        assertThat(Math.abs(Disadvantage.of(Strength.of(us), Strength.of(them)))).isLessThanOrEqualTo(Disadvantage.LIMIT);
    }

    @Property(tries = 300)
    void even_groups_are_even(@ForAll("group") List<Fighter> group) {
        assertThat(Disadvantage.of(Strength.of(group), Strength.of(List.copyOf(group)))).isCloseTo(0, within(1e-12));
    }
}
