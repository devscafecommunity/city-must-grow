package com.devscafe.citymustgrow.core.network;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import com.devscafe.citymustgrow.core.village.Chronicle;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.InhabitantId;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.core.village.Wedding;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Marriages between villages (decision vida-social-e-gente-propria §8.7): kindred or friendly
 * villages marry their lonely and their houses of standing to each other; one of the two moves, the
 * same person, and both villages remember it.
 */
class IntermarriageTest {

    private static final NetworkSettings SETTINGS = NetworkSettings.defaults();
    private static final ResourceId GUARD = ResourceId.parse("citymustgrow:guard");

    /** A village at {@code (x, 64, 0)} of {@code wed} people all married (to someone from outside), and no single yet. */
    private static Village village(long bits, int x, int wed) {
        var village = Village.found(new VillageId(new UUID(11, bits)), VillageSite.at(new Position(x, 64, 0), Landscape.PLAINS),
                "V" + bits, 42L, 0L);
        for (int i = 0; i < wed; i++) {
            var person = village.census().arrive(0);
            village.census().wedOutsider(person.id(), new InhabitantId(new UUID(99, bits * 1000 + i)));
        }
        return village;
    }

    /** A single of a house of standing: their parent serves as a guard. */
    private static Inhabitant highborn(Village village) {
        var parent = village.census().arrive(0);
        village.census().enlist(parent.id(), GUARD, Optional.empty());
        return village.census().bornTo(List.of(parent.id()), -10);
    }

    private static long dueDay(Village a, Village b) {
        var link = Link.between(a.id(), b.id());
        for (long day = 0; ; day++) {
            if (Intermarriage.due(link, day)) {
                return day;
            }
        }
    }

    private static VillageNetwork friends(Village a, Village b, int affinity) {
        var network = new VillageNetwork();
        network.adjustAffinity(Link.between(a.id(), b.id()), affinity, SETTINGS.maxAffinity());
        return network;
    }

    private static List<String> keys(Village village) {
        return village.life().chronicle().entries().stream().map(Chronicle.Entry::key).toList();
    }

    @Test
    void lonely_singles_of_friendly_villages_marry_and_one_moves_keeping_their_name() {
        int married = 0;
        for (long seed = 0; seed < 30; seed++) {
            var a = village(seed, 0, 4);
            var b = village(1000 + seed, 100, 4);
            var x = a.census().arrive(0);
            var y = b.census().arrive(0);
            var network = friends(a, b, SETTINGS.roadAffinity());
            long day = dueDay(a, b);

            var unions = Intermarriage.run(network, NetworkFixture.byId(List.of(a, b)), SETTINGS, day);

            if (unions.isEmpty()) {
                continue;
            }
            married++;
            var union = unions.getFirst();
            var from = union.from().equals(a.id()) ? a : b;
            var to = from == a ? b : a;
            var before = union.mover().equals(x.id()) ? x : y;
            assertThat(union.mover()).isIn(x.id(), y.id());
            // Gone from home (and, with no body there and no one descending from them, forgotten by its census).
            assertThat(from.census().find(union.mover()).filter(Inhabitant::ofTheVillage)).isEmpty();
            var arrived = to.census().find(union.mover()).orElseThrow();
            assertThat(arrived.given()).isEqualTo(before.given());
            assertThat(arrived.family()).isEqualTo(before.family());
            assertThat(arrived.spouse()).contains(union.spouse());
            assertThat(to.census().find(union.spouse()).orElseThrow().spouse()).contains(union.mover());
            assertThat(from.population()).isEqualTo(4);
            assertThat(to.population()).isEqualTo(6);
            // Both registers have it, each telling the other village by name.
            assertThat(to.census().weddings()).contains(union.wedding());
            assertThat(union.wedding().abroad()).isEqualTo(from.name());
            assertThat(from.census().weddings()).contains(union.wedding().abroadIn(to.name()));
            assertThat(keys(a)).containsAnyOf(Intermarriage.ABROAD, Intermarriage.ALLIED, Intermarriage.FEUDING);
            assertThat(keys(b)).containsAnyOf(Intermarriage.ABROAD, Intermarriage.ALLIED, Intermarriage.FEUDING);
            assertThat(to.census().talkOfWeddings(day + 1)).anyMatch(told -> told.abroad().equals(from.name()));
            assertThat(from.census().talkOfWeddings(day + 1)).anyMatch(told -> told.abroad().equals(to.name()));
            // A marriage that took one away is told at home only while it is news.
            assertThat(from.census().talkOfWeddings(day + Wedding.RECENT_DAYS + 30)).isEmpty();
        }
        assertThat(married).as("most lonely pairs find each other").isGreaterThan(15);
    }

    @Test
    void the_same_villages_marry_the_same_people_on_the_same_day() {
        for (long seed = 0; seed < 10; seed++) {
            var unions = new java.util.ArrayList<List<Intermarriage.Union>>();
            for (int run = 0; run < 2; run++) {
                var a = village(seed, 0, 4);
                var b = village(1000 + seed, 100, 4);
                a.census().arrive(0);
                b.census().arrive(0);
                unions.add(Intermarriage.run(friends(a, b, 10), NetworkFixture.byId(List.of(a, b)), SETTINGS, dueDay(a, b)));
            }
            assertThat(unions.get(0)).isEqualTo(unions.get(1));
        }
    }

    @Test
    void a_pair_of_villages_is_weighed_once_a_week() {
        var a = village(1, 0, 4);
        var b = village(2, 100, 4);
        var link = Link.between(a.id(), b.id());
        long due = java.util.stream.LongStream.range(0, 70).filter(day -> Intermarriage.due(link, day)).count();
        assertThat(due).isEqualTo(10);
        a.census().arrive(0);
        b.census().arrive(0);
        long day = dueDay(a, b);
        assertThat(Intermarriage.run(friends(a, b, 10), NetworkFixture.byId(List.of(a, b)), SETTINGS, day + 1)).isEmpty();
    }

    @Test
    void strangers_do_not_marry_across_but_villages_of_one_line_do() {
        int kin = 0;
        for (long seed = 0; seed < 20; seed++) {
            var a = village(seed, 0, 4);
            var b = village(1000 + seed, 100, 4);
            a.census().arrive(0);
            b.census().arrive(0);
            long day = dueDay(a, b);
            var strangers = new VillageNetwork();
            assertThat(Intermarriage.run(strangers, NetworkFixture.byId(List.of(a, b)), SETTINGS, day)).isEmpty();
            var friendlyButFar = village(2000 + seed, SETTINGS.neighbourRadius() + 50, 4);
            friendlyButFar.census().arrive(0);
            var farNetwork = friends(a, friendlyButFar, 50);
            assertThat(Intermarriage.run(farNetwork, NetworkFixture.byId(List.of(a, friendlyButFar)), SETTINGS,
                    dueDay(a, friendlyButFar))).as("friends too far apart").isEmpty();

            var line = new VillageNetwork();
            line.colonies().enroll(a.id());
            line.colonies().adopt(b.id(), a.id());
            kin += Intermarriage.run(line, NetworkFixture.byId(List.of(a, b)), SETTINGS, day).size();
        }
        assertThat(kin).as("a colony and its mother village marry their people").isGreaterThan(10);
    }

    @Test
    void the_one_of_a_lesser_house_moves_to_the_house_of_standing() {
        int moved = 0;
        for (long seed = 0; seed < 30; seed++) {
            var a = village(seed, 0, 4);
            var b = village(1000 + seed, 100, 4);
            var noble = highborn(a);
            var plain = b.census().arrive(0);
            var unions = Intermarriage.run(friends(a, b, 10), NetworkFixture.byId(List.of(a, b)), SETTINGS, dueDay(a, b));
            for (var union : unions) {
                moved++;
                assertThat(union.mover()).isEqualTo(plain.id());
                assertThat(union.spouse()).isEqualTo(noble.id());
                assertThat(union.to()).isEqualTo(a.id());
                assertThat(union.alliance()).isFalse();
            }
        }
        assertThat(moved).isGreaterThan(10);
    }

    @Test
    void houses_of_standing_marry_across_for_an_alliance_and_the_villages_grow_closer() {
        int alliances = 0;
        for (long seed = 0; seed < 40; seed++) {
            var a = village(seed, 0, 4);
            var b = village(1000 + seed, 100, 4);
            highborn(a);
            highborn(b);
            // Others at home they could marry: they are not lonely, but an alliance is worth it.
            a.census().arrive(0);
            b.census().arrive(0);
            var network = friends(a, b, 10);
            var link = Link.between(a.id(), b.id());
            for (var union : Intermarriage.run(network, NetworkFixture.byId(List.of(a, b)), SETTINGS, dueDay(a, b))) {
                if (union.alliance()) {
                    alliances++;
                    assertThat(union.wedding().kind()).isIn(Wedding.Kind.NOBLE, Wedding.Kind.ARRANGED);
                    assertThat(network.affinity(link)).isEqualTo(10 + Intermarriage.ALLIANCE);
                    assertThat(keys(a)).contains(Intermarriage.ALLIED);
                    assertThat(keys(b)).contains(Intermarriage.ALLIED);
                }
            }
        }
        assertThat(alliances).isGreaterThan(5);
    }

    @Test
    void a_village_never_gives_away_people_it_cannot_spare() {
        for (long seed = 0; seed < 20; seed++) {
            var small = village(seed, 0, 2);
            var big = village(1000 + seed, 100, 6);
            var lonely = small.census().arrive(0);
            big.census().arrive(0);
            for (var union : Intermarriage.run(friends(small, big, 10), NetworkFixture.byId(List.of(small, big)), SETTINGS,
                    dueDay(small, big))) {
                assertThat(union.from()).isEqualTo(big.id());
                assertThat(union.spouse()).isEqualTo(lonely.id());
                assertThat(small.population()).isEqualTo(4);
            }
            var tiny = village(3000 + seed, 0, 2);
            var tinier = village(4000 + seed, 100, 2);
            tiny.census().arrive(0);
            tinier.census().arrive(0);
            assertThat(Intermarriage.run(friends(tiny, tinier, 10), NetworkFixture.byId(List.of(tiny, tinier)), SETTINGS,
                    dueDay(tiny, tinier))).isEmpty();
        }
    }

    @Test
    void lovers_of_feuding_houses_run_off_across_and_the_villages_fall_out() {
        Intermarriage.Union found = null;
        Village to = null;
        VillageNetwork network = null;
        Link link = null;
        for (long seed = 0; seed < 4000 && found == null; seed++) {
            var a = village(seed, 0, 4);
            var b = village(100_000 + seed, 100, 4);
            var x = a.census().arrive(0);
            var y = b.census().arrive(0);
            if (!com.devscafe.citymustgrow.core.village.Matchmaking.feud(x.family(), y.family())) {
                continue;
            }
            network = friends(a, b, 10);
            link = Link.between(a.id(), b.id());
            var unions = Intermarriage.run(network, NetworkFixture.byId(List.of(a, b)), SETTINGS, dueDay(a, b));
            if (!unions.isEmpty() && unions.getFirst().feud()) {
                found = unions.getFirst();
                to = found.to().equals(a.id()) ? a : b;
            }
        }
        assertThat(found).as("some lovers of feuding houses").isNotNull();
        assertThat(found.wedding().kind()).isEqualTo(Wedding.Kind.ELOPEMENT);
        assertThat(network.affinity(link)).isEqualTo(10 - Intermarriage.FEUD);
        assertThat(keys(to)).contains(Intermarriage.FEUDING);
        // They run off first, both, and come back wed to the village they will live in.
        var census = to.census();
        assertThat(census.find(found.mover()).orElseThrow().away()).isTrue();
        assertThat(census.find(found.spouse()).orElseThrow().away()).isTrue();
        assertThat(census.living()).isEqualTo(6);
        long back = found.wedding().backOn();
        assertThat(census.comeBack(back - 1)).isEmpty();
        assertThat(census.comeBack(back)).hasSize(2);
        assertThat(census.find(found.mover()).orElseThrow().living()).isTrue();
    }

    @Test
    void the_network_day_marries_across_too() {
        int married = 0;
        for (long seed = 0; seed < 10; seed++) {
            var a = village(seed, 0, 4);
            var b = village(1000 + seed, 100, 4);
            a.census().arrive(0);
            b.census().arrive(0);
            var network = friends(a, b, 10);
            new NetworkDay(NetworkFixture.needs(), SETTINGS).run(network, NetworkFixture.byId(List.of(a, b)), dueDay(a, b));
            married += a.population() + b.population() == 10 && a.population() != 5 ? 1 : 0;
        }
        assertThat(married).isGreaterThan(5);
    }

    @Test
    void the_draw_is_the_pairs_own_not_the_villages() {
        var a = village(5, 0, 4);
        var b = village(1005, 100, 4);
        a.census().arrive(0);
        b.census().arrive(0);
        long randomBefore = a.random().state();
        long serialBefore = a.census().state().serial();
        Intermarriage.match(a, b, SimRandom.seeded(1), dueDay(a, b));
        assertThat(a.random().state()).isEqualTo(randomBefore);
        assertThat(a.census().state().serial()).isEqualTo(serialBefore);
    }
}
