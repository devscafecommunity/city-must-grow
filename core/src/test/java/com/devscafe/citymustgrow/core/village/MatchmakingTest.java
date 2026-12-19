package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.Matchmaking.Situation;
import com.devscafe.citymustgrow.core.village.Wedding.Kind;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The marriages of a village's people (decision vida-social-e-gente-propria §8): what kind each is,
 * who may marry whom, the register that remembers them, and how they fare later.
 */
class MatchmakingTest {

    private static final ResourceId GUARD = ResourceId.parse("citymustgrow:guard");

    private static Situation situation(int affection) {
        return new Situation(affection, false, false, false, false, false, false, false, false, true, false);
    }

    @Test
    void the_kind_follows_from_the_situation() {
        // Close kin never; cousins only with a cleric to give the dispensation.
        assertThat(Matchmaking.kind(new Situation(90, true, false, true, false, false, false, false, false, true, false))).isEmpty();
        assertThat(Matchmaking.kind(new Situation(10, false, true, false, false, false, false, false, false, true, false))).isEmpty();
        assertThat(Matchmaking.kind(new Situation(10, false, true, true, false, false, false, false, false, true, false)))
                .contains(Kind.DISPENSATION);
        // A widow marries again only after mourning: for love, or for convenience.
        assertThat(Matchmaking.kind(new Situation(60, false, false, false, false, false, false, true, false, false, false))).isEmpty();
        assertThat(Matchmaking.kind(new Situation(60, false, false, false, false, false, false, true, false, true, false)))
                .contains(Kind.REMARRIAGE);
        assertThat(Matchmaking.kind(new Situation(0, false, false, false, false, false, false, false, true, true, false)))
                .contains(Kind.CONVENIENCE);
        // Lovers of feuding houses run off; without enough love they give each other up.
        assertThat(Matchmaking.kind(new Situation(50, false, false, false, true, false, false, false, false, true, false)))
                .contains(Kind.ELOPEMENT);
        assertThat(Matchmaking.kind(new Situation(20, false, false, false, true, true, true, false, false, true, false))).isEmpty();
        // A defender with little fondness offers protection.
        assertThat(Matchmaking.kind(new Situation(0, false, false, false, false, false, false, false, false, true, true)))
                .contains(Kind.CONVENIENCE);
        // Houses of standing marry for love or arrange it.
        assertThat(Matchmaking.kind(new Situation(40, false, false, false, false, true, true, false, false, true, false)))
                .contains(Kind.NOBLE);
        assertThat(Matchmaking.kind(new Situation(0, false, false, false, false, true, true, false, false, true, false)))
                .contains(Kind.ARRANGED);
        assertThat(Matchmaking.kind(new Situation(0, false, false, false, false, true, false, false, false, true, false)))
                .contains(Kind.ARRANGED);
        assertThat(Matchmaking.kind(new Situation(30, false, false, false, false, false, true, false, false, true, false)))
                .contains(Kind.VILLAGE);
        // Plain folk marry for love, or the elder matches them; rivals at heart do not marry.
        assertThat(Matchmaking.kind(situation(20))).contains(Kind.VILLAGE);
        assertThat(Matchmaking.kind(situation(-10))).contains(Kind.ARRANGED);
        assertThat(Matchmaking.kind(situation(-60))).isEmpty();
    }

    @Test
    void fondness_is_the_couples_own_and_the_same_either_way_round() {
        for (int i = 0; i < 50; i++) {
            var a = new InhabitantId(new UUID(i, 17));
            var b = new InhabitantId(new UUID(31, i * 7L));
            assertThat(Matchmaking.affection(a, b)).isEqualTo(Matchmaking.affection(b, a)).isBetween(-Wedding.MOST, Wedding.MOST);
            assertThat(Matchmaking.feud("Silva" + i, "Costa")).isEqualTo(Matchmaking.feud("Costa", "Silva" + i));
        }
        assertThat(Matchmaking.feud("Silva", "Silva")).isFalse();
    }

    private static Census crowd(long seed) {
        var census = new Census(seed);
        for (int i = 0; i < 16; i++) {
            census.arrive(0);
        }
        var people = census.livingPeople();
        for (int i = 0; i < 3; i++) {
            census.enlist(people.get(i).id(), GUARD, Optional.empty());
        }
        return census;
    }

    @Test
    void the_same_village_matches_the_same_couples_and_registers_them() {
        var first = crowd(11);
        var second = crowd(11);

        first.bear(4, 30);
        second.bear(4, 30);

        assertThat(first.weddings()).isEqualTo(second.weddings()).isNotEmpty();
        assertThat(first.lastMatched()).isEqualTo(first.weddings());
        for (var wedding : first.weddings()) {
            var a = first.find(wedding.first()).orElseThrow();
            var b = first.find(wedding.second()).orElseThrow();
            assertThat(a.spouse()).contains(b.id());
            assertThat(b.spouse()).contains(a.id());
            assertThat(first.kin(a, b)).isFalse();
            assertThat(wedding.firstName()).isEqualTo(a.given());
            assertThat(wedding.day()).isEqualTo(30);
            assertThat(wedding.affection()).isEqualTo(Matchmaking.affection(a.id(), b.id()));
            assertThat(wedding.lasting()).isTrue();
        }
    }

    @Test
    void villages_know_many_kinds_of_marriage_not_only_one() {
        var kinds = new TreeSet<Kind>();
        for (long seed = 0; seed < 60; seed++) {
            var census = crowd(seed);
            census.bear(6, 30);
            census.weddings().forEach(wedding -> kinds.add(wedding.kind()));
        }
        assertThat(kinds).as("kinds seen: " + kinds).contains(Kind.VILLAGE, Kind.ARRANGED).hasSizeGreaterThanOrEqualTo(4);
    }

    @Test
    void the_matchmaking_runs_only_when_the_births_lack_couples() {
        var census = crowd(5);
        census.bear(1, 30);
        int couples = census.couples(30).size();
        assertThat(census.weddings()).isNotEmpty();

        census.bear(couples, 31);

        assertThat(census.lastMatched()).isEmpty();
        assertThat(census.couples(31)).hasSize(couples);
    }

    @Test
    void cousins_marry_only_by_a_clerics_dispensation() {
        for (long seed = 0; seed < 12; seed++) {
            for (boolean cleric : new boolean[] {false, true}) {
                var census = new Census(seed);
                var grandmother = census.arrive(0);
                var grandfather = census.arrive(0);
                census.marry(grandmother.id(), grandfather.id());
                var aunt = census.bornTo(List.of(grandmother.id(), grandfather.id()), 1);
                var father = census.bornTo(List.of(grandmother.id(), grandfather.id()), 1);
                var uncle = census.arrive(2);
                var mother = census.arrive(2);
                census.marry(aunt.id(), uncle.id());
                census.marry(father.id(), mother.id());
                var cousin = census.bornTo(List.of(aunt.id(), uncle.id()), 3);
                var other = census.bornTo(List.of(father.id(), mother.id()), 3);
                if (cleric) {
                    // The grandmother serves as the cleric: married, so no single herself.
                    census.enlist(grandmother.id(), Inhabitant.CLERIC, Optional.empty());
                }
                assertThat(census.cousins(cousin, other)).isTrue();

                census.bear(4, 10);

                var wed = census.find(cousin.id()).orElseThrow().spouse();
                if (cleric && Matchmaking.affection(cousin.id(), other.id()) >= Matchmaking.COUSINS_LOVE) {
                    assertThat(wed).contains(other.id());
                    assertThat(census.weddingOf(cousin.id()).orElseThrow().kind()).isEqualTo(Kind.DISPENSATION);
                } else {
                    assertThat(wed).as("seed " + seed + ", cleric " + cleric).isEmpty();
                }
            }
        }
    }

    @Test
    void a_widow_marries_again_only_after_the_mourning() {
        var census = new Census(21);
        var widow = census.arrive(0);
        var husband = census.arrive(0);
        census.arrive(0);
        census.marry(widow.id(), husband.id(), Kind.VILLAGE, 1, 40);

        census.die(husband.id(), 10);
        census.bear(1, 12);
        var mourning = census.find(widow.id()).orElseThrow();

        assertThat(census.widowed(mourning)).isTrue();
        assertThat(census.mourned(mourning, 12)).isFalse();
        assertThat(mourning.spouse()).contains(husband.id());
        assertThat(census.weddings().getFirst().ended()).isEqualTo(10);
        assertThat(census.weddings().getFirst().tale(12)).contains(Wedding.Tale.MOURNED);

        census.bear(1, 10 + Matchmaking.MOURNING_DAYS);

        // The suitor, or the child born the day of the first try (grown in a day, as vanilla babies are).
        var again = census.weddingOf(widow.id()).orElseThrow();
        var partner = again.first().equals(widow.id()) ? again.second() : again.first();
        assertThat(partner).isNotEqualTo(husband.id());
        assertThat(again.kind()).isIn(Kind.REMARRIAGE, Kind.CONVENIENCE);
        assertThat(again.kind() == Kind.REMARRIAGE).isEqualTo(Matchmaking.affection(widow.id(), partner) >= Matchmaking.REMARRY_LOVE);
        assertThat(census.find(widow.id()).orElseThrow().spouse()).contains(partner);
    }

    @Test
    void the_register_is_saved_restored_and_tells_the_village_what_is_news() {
        var census = crowd(3);
        census.bear(4, 30);
        var state = census.state();

        var restored = new Census(3);
        restored.restore(state);

        assertThat(restored.weddings()).isEqualTo(census.weddings());
        assertThat(restored.talkOfWeddings(31)).hasSameSizeAs(census.weddings()).allMatch(Wedding.Told::recent);
        assertThat(new Census.State(state.people(), state.serial()).weddings()).isEmpty();
    }

    @Test
    void someone_wed_to_a_player_is_in_the_register_as_an_outsider() {
        var census = new Census(4);
        var bride = census.arrive(0);
        var player = new InhabitantId(new UUID(9, 9));

        var wedding = census.wedOutsider(bride.id(), player, "Steve", Kind.ELOPEMENT, 5, 70);

        assertThat(wedding.outsider()).isTrue();
        assertThat(census.weddingOf(bride.id())).contains(wedding);
        assertThat(census.single(census.find(bride.id()).orElseThrow(), 6)).isFalse();
        assertThat(census.talkOfWeddings(6)).containsExactly(new Wedding.Told(bride.given(), "Steve", Kind.ELOPEMENT, Optional.empty(),
                true, true));
    }

    @Test
    void a_marriage_fares_as_its_kind_and_the_couple_make_it() {
        var a = new InhabitantId(new UUID(1, 2));
        var b = new InhabitantId(new UUID(3, 4));
        var arranged = new Wedding(a, "Ana", b, "Rui", Kind.ARRANGED, 0, 5, false, -1);
        int drift = Kind.ARRANGED.drift() + arranged.ownDrift();

        assertThat(arranged.harmony(0)).isEqualTo(5);
        assertThat(arranged.harmony(10 * Wedding.DRIFT_DAYS)).isEqualTo(Math.clamp(5 + 10L * drift, -100, 100));
        assertThat(arranged.recent(3)).isTrue();
        assertThat(arranged.told(3).tale()).isEmpty();
        if (drift > 0) {
            assertThat(arranged.tale(400)).contains(Wedding.Tale.GREW_FOND);
        } else if (drift < 0) {
            assertThat(arranged.tale(400)).contains(Wedding.Tale.COLD);
        }

        var eloped = new Wedding(a, "Ana", b, "Rui", Kind.ELOPEMENT, 0, 70, false, -1);
        assertThat(eloped.tale(Wedding.FORGIVEN_AFTER_DAYS - 1)).contains(Wedding.Tale.ESTRANGED);
        assertThat(eloped.tale(Wedding.FORGIVEN_AFTER_DAYS)).contains(eloped.fate(Wedding.FORGIVEN_AFTER_DAYS) == Wedding.Fate.UNHAPPY
                ? Wedding.Tale.ESTRANGED : Wedding.Tale.FORGIVEN);

        var sour = new Wedding(a, "Ana", b, "Rui", Kind.VILLAGE, 0, -10, false, -1);
        assertThat(sour.tale(0)).contains(Wedding.Tale.SOURED);
        var ended = sour.endedOn(20);
        assertThat(ended.harmony(1000)).isEqualTo(sour.harmony(20));
        assertThat(ended.tale(25)).contains(Wedding.Tale.MOURNED);
    }

    @Test
    void weddings_of_note_go_into_the_village_chronicle() {
        var noted = new TreeSet<String>();
        var plain = new TreeSet<String>();
        for (long seed = 0; seed < 30; seed++) {
            var village = Village.found(new VillageId(new UUID(seed, 8)), VillageSite.at(Position.ORIGIN, Landscape.PLAINS), "Boda",
                    seed, 30 * 24_000L);
            village.growPopulation(12);
            village.bear(4);
            var keys = village.life().chronicle().entries().stream().map(Chronicle.Entry::key).toList();
            for (var wedding : village.census().weddings()) {
                (wedding.kind().noted() ? noted : plain).add(wedding.kind().chronicleKey());
                assertThat(keys.contains(wedding.kind().chronicleKey())).isEqualTo(wedding.kind().noted());
            }
        }
        assertThat(noted).isNotEmpty();
        assertThat(plain).contains(Kind.VILLAGE.chronicleKey());
    }

    @Test
    void matchmaking_weds_no_one_twice_and_no_kin() {
        var singles = new java.util.ArrayList<Matchmaking.Single>();
        for (int i = 0; i < 12; i++) {
            var person = new Inhabitant(new InhabitantId(new UUID(100 + i, i)), "P" + i, i % 2 == 0 ? "Silva" : "Costa", List.of(),
                    Optional.empty(), 0, Inhabitant.State.LIVING, 0, Optional.empty());
            singles.add(new Matchmaking.Single(person, false, false, true));
        }
        Matchmaking.Kin siblings = (a, b) -> a.family().equals(b.family());
        var matches = Matchmaking.match(singles, 6, false, (a, b) -> false, siblings,
                com.devscafe.citymustgrow.core.kernel.SimRandom.seeded(7));
        var wed = new java.util.ArrayList<InhabitantId>();
        for (var match : matches) {
            assertThat(match.first().family()).isNotEqualTo(match.second().family());
            wed.add(match.first().id());
            wed.add(match.second().id());
        }
        assertThat(wed).doesNotHaveDuplicates();
        assertThat(Matchmaking.match(singles, 6, false, (a, b) -> false, siblings,
                com.devscafe.citymustgrow.core.kernel.SimRandom.seeded(7))).as("the same stream matches the same couples").isEqualTo(matches);
    }

    @Test
    void runaways_are_forgiven_in_time_unless_the_marriage_is_unhappy() {
        var a = new InhabitantId(new UUID(5, 6));
        var b = new InhabitantId(new UUID(7, 8));
        var happy = new Wedding(a, "Ana", b, "Bento", Kind.ELOPEMENT, 0, 90, false, -1);
        assertThat(happy.tale(Wedding.FORGIVEN_AFTER_DAYS - 1)).contains(Wedding.Tale.ESTRANGED);
        assertThat(happy.tale(Wedding.FORGIVEN_AFTER_DAYS)).contains(Wedding.Tale.FORGIVEN);
        var bitter = new Wedding(a, "Ana", b, "Bento", Kind.ELOPEMENT, 0, -90, false, -1);
        assertThat(bitter.tale(Wedding.FORGIVEN_AFTER_DAYS)).contains(Wedding.Tale.ESTRANGED);
    }
}
