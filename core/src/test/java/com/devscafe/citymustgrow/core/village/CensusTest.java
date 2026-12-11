package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CensusTest {

    private static final long DAY = 100;

    private static Village village() {
        return Village.found(new VillageId(new UUID(4, 2)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS),
                "Porto Névoa", 77L, DAY * 24_000L);
    }

    @Test
    void every_newcomer_has_a_name_and_counts_in_the_population() {
        var village = village();

        village.growPopulation(5);

        assertThat(village.population()).isEqualTo(5);
        assertThat(village.census().livingPeople()).hasSize(5).allSatisfy(person -> {
            assertThat(person.given()).isNotBlank();
            assertThat(person.family()).isNotBlank();
            assertThat(person.adult(DAY)).isTrue();
        });
        assertThat(village.census().livingPeople().stream().map(Inhabitant::fullName).distinct()).hasSize(5);
    }

    @Test
    void children_are_born_to_a_couple_and_take_one_of_their_family_names() {
        var village = village();
        village.growPopulation(4);

        village.bear(2);

        var census = village.census();
        var children = census.livingPeople().stream().filter(person -> !person.parents().isEmpty()).toList();
        assertThat(village.population()).isEqualTo(6);
        assertThat(children).hasSize(2).allSatisfy(child -> {
            assertThat(child.parents()).hasSize(2);
            var mother = census.find(child.parents().get(0)).orElseThrow();
            var father = census.find(child.parents().get(1)).orElseThrow();
            assertThat(mother.spouse()).contains(father.id());
            assertThat(List.of(mother.family(), father.family())).contains(child.family());
            assertThat(child.born()).isEqualTo(DAY);
            assertThat(child.adult(DAY)).isFalse();
        });
    }

    @Test
    void brothers_and_sisters_never_marry() {
        var census = new Census(9);
        var mother = census.arrive(0);
        var father = census.arrive(0);
        census.marry(mother.id(), father.id());
        var first = census.bornTo(List.of(mother.id(), father.id()), 1);
        var second = census.bornTo(List.of(mother.id(), father.id()), 1);

        census.die(mother.id(), 30);
        census.die(father.id(), 30);
        census.bear(1, 30);

        assertThat(census.find(first.id()).orElseThrow().spouse()).isEmpty();
        assertThat(census.find(second.id()).orElseThrow().spouse()).isEmpty();
        assertThat(census.kin(first, second)).isTrue();
    }

    @Test
    void the_people_not_yet_in_the_world_leave_first() {
        var village = village();
        village.growPopulation(3);
        var census = village.census();
        var walking = census.livingPeople().get(0);
        census.bind(walking.id(), new UUID(1, 1));

        var left = village.shrinkPopulation(2);

        assertThat(left).extracting(Inhabitant::id).doesNotContain(walking.id());
        assertThat(village.population()).isEqualTo(1);
        assertThat(census.livingPeople()).extracting(Inhabitant::id).containsExactly(walking.id());
    }

    @Test
    void a_village_taking_in_another_keeps_their_names_families_and_bodies() {
        var survivor = village();
        var absorbed = Village.found(new VillageId(new UUID(5, 3)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS),
                "Vale Verde", 77L, DAY * 24_000L);
        absorbed.growPopulation(2);
        var body = new UUID(7, 7);
        absorbed.census().bind(absorbed.census().livingPeople().get(0).id(), body);
        var names = absorbed.census().livingPeople().stream().map(Inhabitant::fullName).toList();

        survivor.receive(absorbed.shrinkPopulation(absorbed.population()));

        assertThat(survivor.population()).isEqualTo(2);
        assertThat(survivor.census().livingPeople()).extracting(Inhabitant::fullName).containsExactlyElementsOf(names);
        assertThat(survivor.census().byBody(body)).isPresent();
    }

    @Test
    void the_dead_are_remembered_while_they_are_an_ancestor_of_the_living() {
        var census = new Census(3);
        var greatGrandmother = census.arrive(0);
        var stranger = census.arrive(0);
        var grandmother = census.bornTo(List.of(greatGrandmother.id()), 1);
        var mother = census.bornTo(List.of(grandmother.id()), 2);
        var child = census.bornTo(List.of(mother.id()), 3);

        census.die(stranger.id(), 4);
        census.die(greatGrandmother.id(), 4);
        census.die(grandmother.id(), 4);

        assertThat(census.find(stranger.id())).isEmpty();
        assertThat(census.find(greatGrandmother.id())).hasValueSatisfying(person ->
                assertThat(person.state()).isEqualTo(Inhabitant.State.DEAD));
        assertThat(census.find(grandmother.id())).isPresent();
        assertThat(census.living()).isEqualTo(2);
        assertThat(child.parents()).containsExactly(mother.id());
    }

    @Test
    void a_cured_villager_is_who_they_were() {
        var census = new Census(3);
        var person = census.arrive(0);
        var child = census.bornTo(List.of(person.id()), 1);
        census.die(person.id(), 2);

        census.revive(person.id(), new UUID(2, 2), 3);

        assertThat(census.living()).isEqualTo(2);
        assertThat(census.byBody(new UUID(2, 2))).hasValueSatisfying(back -> {
            assertThat(back.fullName()).isEqualTo(person.fullName());
            assertThat(back.living()).isTrue();
        });
        assertThat(child.parents()).containsExactly(person.id());
    }

    @Test
    void the_census_is_deterministic_and_survives_a_save() {
        var first = village();
        var second = village();
        for (var village : List.of(first, second)) {
            village.growPopulation(4);
            village.bear(2);
            village.shrinkPopulation(1);
        }

        var restored = Village.restore(first.snapshot());

        assertThat(second.snapshot()).isEqualTo(first.snapshot());
        assertThat(restored.snapshot()).isEqualTo(first.snapshot());
        restored.bear(1);
        first.bear(1);
        assertThat(restored.snapshot()).isEqualTo(first.snapshot());
    }

    @Test
    void a_village_saved_before_the_census_gets_its_people_named() {
        var old = village();
        old.growPopulation(3);
        var snapshot = old.snapshot().withCensus(Census.State.EMPTY);

        var restored = Village.restore(snapshot);

        assertThat(restored.population()).isEqualTo(3);
        assertThat(new HashSet<>(restored.census().livingPeople().stream().map(Inhabitant::fullName).toList())).hasSize(3);
    }

    @Test
    void the_census_never_touches_the_villages_random_stream() {
        var plain = village();
        var counted = village();

        counted.growPopulation(10);
        counted.bear(3);

        assertThat(counted.random().nextLong()).isEqualTo(plain.random().nextLong());
    }

    private static final ResourceId GUARD = ResourceId.parse("citymustgrow:guard");
    private static final ResourceId FARMER = ResourceId.parse("minecraft:farmer");

    @Test
    void an_enlisted_villager_still_counts_keeps_their_name_and_goes_back_to_their_trade() {
        var village = village();
        village.growPopulation(3);
        var census = village.census();
        census.livingPeople().forEach(person -> census.bind(person.id(), UUID.randomUUID()));
        var recruit = census.enlistable(DAY).getFirst();

        var guard = census.enlist(recruit.id(), GUARD, Optional.of(FARMER));
        census.bind(guard.id(), UUID.randomUUID());

        assertThat(village.population()).isEqualTo(3);
        assertThat(census.serving()).extracting(Inhabitant::fullName).containsExactly(recruit.fullName());
        assertThat(census.enlistable(DAY)).hasSize(2).noneMatch(person -> person.id().equals(recruit.id()));

        var back = census.discharge(recruit.id());

        assertThat(back.serving()).isFalse();
        assertThat(back.trade()).contains(FARMER);
        assertThat(back.fullName()).isEqualTo(recruit.fullName());
        assertThat(census.serving()).isEmpty();
        assertThat(village.population()).isEqualTo(3);
    }

    @Test
    void those_serving_have_no_children_and_leave_last() {
        var village = village();
        village.growPopulation(2);
        var census = village.census();
        census.livingPeople().forEach(person -> census.bind(person.id(), UUID.randomUUID()));
        var people = census.livingPeople();
        census.marry(people.get(0).id(), people.get(1).id());
        assertThat(census.couples(DAY + 2)).hasSize(1);

        census.enlist(people.get(1).id(), GUARD, Optional.empty());

        assertThat(census.couples(DAY + 2)).isEmpty();
        assertThat(census.depart(1, DAY + 2)).extracting(Inhabitant::id).containsExactly(people.get(0).id());
        assertThat(census.serving()).hasSize(1);
    }

    @Test
    void one_serving_is_never_waiting_for_a_villager() {
        var village = village();
        village.growPopulation(1);
        var census = village.census();
        var person = census.livingPeople().getFirst();
        census.bind(person.id(), UUID.randomUUID());
        census.enlist(person.id(), GUARD, Optional.empty());
        census.unbind(person.id());

        assertThat(census.unbound()).isEmpty();
        assertThat(census.enlistable(DAY)).isEmpty();
    }

    @Test
    void gatherers_and_the_cleric_still_have_children_and_only_the_defense_counts_as_defense() {
        var village = village();
        village.growPopulation(4);
        var census = village.census();
        census.livingPeople().forEach(person -> census.bind(person.id(), UUID.randomUUID()));
        var people = census.livingPeople();
        census.marry(people.get(0).id(), people.get(1).id());

        census.enlist(people.get(0).id(), ResourceId.parse("citymustgrow:woodcutter"), Optional.empty());
        census.enlist(people.get(1).id(), Inhabitant.CLERIC, Optional.empty());
        census.enlist(people.get(2).id(), GUARD, Optional.empty());

        assertThat(census.couples(DAY + 2)).hasSize(1);
        assertThat(census.inDefense()).isEqualTo(2);
        assertThat(census.find(people.get(2).id()).orElseThrow().soldier()).isTrue();
        assertThat(census.find(people.get(1).id()).orElseThrow().soldier()).isFalse();
    }

    @Test
    void a_gatherer_given_another_trade_changes_office_and_keeps_its_former_trade() {
        var village = village();
        village.growPopulation(1);
        var census = village.census();
        var person = census.livingPeople().getFirst();
        census.bind(person.id(), UUID.randomUUID());
        census.enlist(person.id(), ResourceId.parse("citymustgrow:woodcutter"), Optional.of(FARMER));

        var changed = census.changeOffice(person.id(), ResourceId.parse("citymustgrow:miner"));

        assertThat(changed.office()).contains(ResourceId.parse("citymustgrow:miner"));
        assertThat(changed.trade()).contains(FARMER);
        assertThat(census.serving()).hasSize(1);
    }
}
