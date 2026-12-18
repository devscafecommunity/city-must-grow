package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Couples that run off leave the village for some days and come back wed (decision
 * vida-social-e-gente-propria §8.7): away, they are still the village's people (counted) but not in
 * it (no body, no couple for births, no single); the village talks of them; they come back on their
 * day.
 */
class ElopementTest {

    @Test
    void a_couple_that_runs_off_is_away_and_comes_back_wed() {
        var census = new Census(7);
        var a = census.arrive(0);
        var b = census.arrive(0);
        census.arrive(0);
        census.arrive(0);
        census.bind(a.id(), new UUID(1, 1));

        var wedding = census.elope(a.id(), b.id(), 10, 60);

        assertThat(wedding.awayDays()).isBetween(Wedding.AWAY_LEAST_DAYS, Wedding.AWAY_MOST_DAYS);
        assertThat(census.living()).as("away, still the village's people").isEqualTo(4);
        assertThat(census.livingPeople()).hasSize(2);
        assertThat(census.awayPeople()).extracting(Inhabitant::id).containsExactly(a.id(), b.id());
        assertThat(census.couples(11)).isEmpty();
        assertThat(census.single(census.find(b.id()).orElseThrow(), 11)).isFalse();
        assertThat(census.widowed(census.find(b.id()).orElseThrow())).as("a spouse away is no widow's").isFalse();
        assertThat(census.unbound()).extracting(Inhabitant::id).doesNotContain(a.id(), b.id());
        assertThat(census.talkOfWeddings(11)).singleElement().satisfies(told -> assertThat(told.away()).isTrue());
        // Away past the news, still talked of.
        assertThat(census.talkOfWeddings(10 + Wedding.RECENT_DAYS + 1)).singleElement()
                .satisfies(told -> assertThat(told.away()).isTrue());

        assertThat(census.comeBack(wedding.backOn() - 1)).isEmpty();
        var back = census.comeBack(wedding.backOn());

        assertThat(back).extracting(Inhabitant::id).containsExactly(a.id(), b.id());
        assertThat(census.livingPeople()).hasSize(4);
        assertThat(census.couples(wedding.backOn())).containsExactly(java.util.List.of(a.id(), b.id()));
        assertThat(census.find(a.id()).orElseThrow().since()).isEqualTo(wedding.backOn());
        assertThat(census.talkOfWeddings(wedding.backOn())).allMatch(told -> !told.away());
        assertThat(census.weddingOf(a.id()).orElseThrow().tale(wedding.backOn() + 1)).contains(Wedding.Tale.ESTRANGED);
    }

    @Test
    void those_away_are_saved_and_counted_again_on_restore() {
        var census = new Census(8);
        var a = census.arrive(0);
        var b = census.arrive(0);
        census.arrive(0);
        census.elope(a.id(), b.id(), 3, 50);

        var restored = new Census(8);
        restored.restore(census.state());

        assertThat(restored.living()).isEqualTo(3);
        assertThat(restored.awayPeople()).hasSize(2);
        assertThat(restored.talkOfWeddings(4)).singleElement().satisfies(told -> assertThat(told.away()).isTrue());
    }

    @Test
    void the_matchmaking_sends_eloping_couples_away_and_the_population_stays() {
        int eloped = 0;
        for (long seed = 0; seed < 300 && eloped < 3; seed++) {
            var village = Village.found(new VillageId(new UUID(seed, 31)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "Fuga",
                    seed, 30 * 24_000L);
            village.growPopulation(14);
            village.bear(4);
            var runaways = village.census().weddings().stream().filter(wedding -> wedding.kind() == Wedding.Kind.ELOPEMENT).toList();
            if (runaways.isEmpty()) {
                continue;
            }
            eloped++;
            assertThat(village.population()).isEqualTo(18);
            for (var wedding : runaways) {
                assertThat(village.census().find(wedding.first()).orElseThrow().away()).isTrue();
                assertThat(village.census().find(wedding.second()).orElseThrow().away()).isTrue();
            }
            assertThat(village.life().chronicle().entries()).anyMatch(entry -> entry.key().equals(Wedding.Kind.ELOPEMENT.chronicleKey()));
        }
        assertThat(eloped).as("some villages see a couple run off").isGreaterThan(0);
    }

    @Test
    void the_village_takes_them_back_on_their_day_and_writes_it_down() {
        var village = Village.found(new VillageId(new UUID(4, 4)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "Volta", 1L,
                10 * 24_000L);
        village.growPopulation(4);
        var people = village.census().livingPeople();
        var wedding = village.census().elope(people.get(0).id(), people.get(1).id(), village.day(), 70);

        village.markSimulatedUntil(wedding.backOn() * 24_000L);
        village.bear(0);

        assertThat(village.census().awayPeople()).isEmpty();
        assertThat(village.population()).isEqualTo(4);
        assertThat(village.life().chronicle().entries()).anyMatch(entry -> entry.key().equals(Village.ELOPED_BACK) && entry.amount() == 1);
    }

    @Test
    void someone_serving_an_office_does_not_run_off() {
        var census = new Census(9);
        var guard = census.arrive(0);
        var lover = census.arrive(0);
        census.enlist(guard.id(), com.devscafe.citymustgrow.api.ResourceId.parse("citymustgrow:guard"), Optional.empty());

        census.elope(guard.id(), lover.id(), 2, 80);

        assertThat(census.awayPeople()).isEmpty();
        assertThat(census.weddingOf(lover.id()).orElseThrow().kind()).isEqualTo(Wedding.Kind.ELOPEMENT);
    }
}
