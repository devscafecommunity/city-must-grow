package com.devscafe.citymustgrow.core.social;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class TastesTest {

    private static final ResourceId FARMER = ResourceId.parse("minecraft:farmer");

    @Test
    void a_person_always_has_the_same_tastes() {
        var person = new InhabitantId(new UUID(7, 9));
        assertThat(Tastes.of(person, Optional.of(FARMER))).isEqualTo(Tastes.of(person, Optional.of(FARMER)));
    }

    @Test
    void people_differ_in_what_they_love() {
        var loved = IntStream.range(0, 60)
                .mapToObj(i -> Tastes.of(new InhabitantId(new UUID(i, i * 13L)), Optional.empty()).loved())
                .distinct().count();
        assertThat(loved).isGreaterThanOrEqualTo(4);
    }

    @Test
    void a_gift_is_worth_what_they_think_of_it() {
        var tastes = new Tastes(Tastes.Kind.FLOWERS, Tastes.Kind.SWEETS, Tastes.Kind.GEMS,
                Tastes.TRADES.get(FARMER));
        assertThat(tastes.worth(ResourceId.parse("minecraft:poppy"))).isEqualTo(Tastes.LOVED);
        assertThat(tastes.worth(ResourceId.parse("minecraft:cake"))).isEqualTo(Tastes.LIKED);
        assertThat(tastes.worth(ResourceId.parse("minecraft:diamond"))).isEqualTo(Tastes.DISLIKED);
        assertThat(tastes.worth(ResourceId.parse("minecraft:bread"))).isEqualTo(Tastes.PLAIN);
        assertThat(tastes.worth(ResourceId.parse("minecraft:iron_hoe"))).as("the things of their trade").isEqualTo(Tastes.LIKED);
        assertThat(tastes.worth(ResourceId.parse("minecraft:dirt"))).as("no gift").isZero();
        assertThat(Tastes.kindOf(ResourceId.parse("minecraft:book"))).contains(Tastes.Kind.BOOKS);
    }

    @Test
    void the_three_kinds_differ() {
        assertThatThrownBy(() -> new Tastes(Tastes.Kind.FOOD, Tastes.Kind.FOOD, Tastes.Kind.GEMS, Set.of()))
                .isInstanceOf(IllegalArgumentException.class);
        var drawn = Tastes.of(new InhabitantId(new UUID(1, 2)), Optional.of(ResourceId.parse("minecraft:nitwit")));
        assertThat(drawn.trade()).isEmpty();
    }
}
