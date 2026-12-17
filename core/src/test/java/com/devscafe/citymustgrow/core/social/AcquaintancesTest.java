package com.devscafe.citymustgrow.core.social;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Census;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AcquaintancesTest {

    private static final UUID PLAYER = new UUID(1, 1);
    private static final UUID OTHER = new UUID(2, 2);
    private static final ResourceId PLANKS = ResourceId.parse("minecraft:oak_planks");

    private final Census census = new Census(42);
    private final Acquaintances acquaintances = new Acquaintances();

    @Test
    void each_player_is_known_apart() {
        var person = census.arrive(0).id();
        acquaintances.gift(person, PLAYER, 10, 1);

        assertThat(acquaintances.of(person, PLAYER).value()).isEqualTo(10);
        assertThat(acquaintances.of(person, OTHER)).isEqualTo(Relation.STRANGER);
        assertThat(acquaintances.talk(person, PLAYER, 1).value()).isEqualTo(11);
    }

    @Test
    void what_is_done_to_one_is_remembered_by_the_family_and_the_village() {
        var mother = census.arrive(0);
        var father = census.arrive(0);
        census.marry(mother.id(), father.id());
        var child = census.bornTo(List.of(mother.id(), father.id()), 1);
        var neighbour = census.arrive(0);

        acquaintances.deed(census, mother.id(), PLAYER, Deed.HURT);
        assertThat(acquaintances.of(mother.id(), PLAYER).value()).isEqualTo(-15);
        assertThat(acquaintances.of(father.id(), PLAYER).value()).as("the spouse").isEqualTo(-7);
        assertThat(acquaintances.of(child.id(), PLAYER).value()).as("the child").isEqualTo(-7);
        assertThat(acquaintances.of(neighbour.id(), PLAYER).value()).isZero();

        acquaintances.deed(census, child.id(), PLAYER, Deed.KILLED);
        assertThat(acquaintances.of(mother.id(), PLAYER).band()).isEqualTo(Band.HOSTILE);
        assertThat(acquaintances.of(neighbour.id(), PLAYER).value()).isEqualTo(-10);
    }

    @Test
    void a_favour_done_is_gone_and_raises_the_relation() {
        var person = census.arrive(0).id();
        acquaintances.ask(person, PLAYER, new Favour(PLANKS, 10, 0, 3));

        assertThat(acquaintances.bring(person, PLAYER, ResourceId.parse("minecraft:dirt"), 5)).isZero();
        assertThat(acquaintances.bring(person, PLAYER, PLANKS, 6)).isEqualTo(6);
        assertThat(acquaintances.favour(person, PLAYER).orElseThrow().remaining()).isEqualTo(4);
        assertThat(acquaintances.bring(person, PLAYER, PLANKS, 64)).as("only what is still asked").isEqualTo(4);
        assertThat(acquaintances.favour(person, PLAYER)).isEmpty();
        assertThat(acquaintances.of(person, PLAYER).value()).isEqualTo(Deed.FAVOUR);
    }

    @Test
    void a_favour_left_undone_is_given_up() {
        var person = census.arrive(0).id();
        acquaintances.ask(person, PLAYER, new Favour(PLANKS, 10, 0, 3));
        acquaintances.expire(3 + Favour.LASTS_DAYS);
        assertThat(acquaintances.favour(person, PLAYER)).isPresent();
        acquaintances.expire(4 + Favour.LASTS_DAYS);
        assertThat(acquaintances.favour(person, PLAYER)).isEmpty();
    }

    @Test
    void it_is_saved_and_restored_whole_and_forgets_whom_it_is_told_to() {
        var kept = census.arrive(0).id();
        var gone = census.arrive(0).id();
        acquaintances.gift(kept, PLAYER, 5, 1);
        acquaintances.ask(kept, OTHER, new Favour(PLANKS, 3, 1, 2));
        acquaintances.gift(gone, PLAYER, 5, 1);
        acquaintances.retain(id -> !id.equals(gone));

        var restored = new Acquaintances();
        restored.restore(acquaintances.entries());

        assertThat(restored.entries()).isEqualTo(acquaintances.entries()).hasSize(2);
        assertThat(restored.of(gone, PLAYER)).isEqualTo(Relation.STRANGER);
        assertThat(restored.favour(kept, OTHER).orElseThrow().brought()).isEqualTo(1);
    }
}
