package com.devscafe.citymustgrow.core.tavern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

/**
 * Who is in a tavern today («taberna viva»): faces that come and go by the day, never by level, some
 * days nobody, never a crowd; travellers who come for a few days now and then.
 */
class PresenceTest {

    private static final VillageId TAVERN = new VillageId(new UUID(1, 1));
    private static final VillageId OTHER = new VillageId(new UUID(2, 2));
    private static final long SEED = 42L;
    private static final List<MercenaryBand> BANDS = List.of(
            new MercenaryBand(0, ResourceId.parse("citymustgrow:troop/plains/man_at_arms"), 4, 3),
            new MercenaryBand(1, ResourceId.parse("citymustgrow:troop/desert/spearman"), 2, 5),
            new MercenaryBand(2, ResourceId.parse("citymustgrow:troop/taiga/archer"), 3, 4));
    private static final List<Companion> SEATED = List.of(TavernRulesTest.companion("osk", 60, 3, List.of()),
            TavernRulesTest.companion("zarifa", 30, 1, List.of()));
    private static final Visitor BARD = new Visitor(ResourceId.parse("citymustgrow:bard"), Visitor.Kind.BARD,
            ResourceId.parse("citymustgrow:visitor/bard"), 8, 60, 1, 3);
    private static final Visitor MERCHANT = new Visitor(ResourceId.parse("citymustgrow:travelling_merchant"), Visitor.Kind.MERCHANT,
            ResourceId.parse("citymustgrow:visitor/travelling_merchant"), 10, 70, 2, 4);
    private static final int DAYS = 600;

    private static Presence.Today on(long day) {
        return Presence.of(SEED, TAVERN, day, BANDS, SEATED, List.of(BARD, MERCHANT));
    }

    @Test
    void the_same_tavern_on_the_same_day_holds_the_same_faces() {
        for (long day = 0; day < 50; day++) {
            assertThat(on(day)).isEqualTo(on(day));
        }
    }

    @Test
    void faces_change_from_day_to_day_and_from_tavern_to_tavern() {
        var days = LongStream.range(0, 30).mapToObj(PresenceTest::on).distinct().count();
        assertThat(days).isGreaterThan(5);
        var here = LongStream.range(0, 30).mapToObj(PresenceTest::on).toList();
        var there = LongStream.range(0, 30).mapToObj(day -> Presence.of(SEED, OTHER, day, BANDS, SEATED, List.of(BARD, MERCHANT)))
                .toList();
        assertThat(here).isNotEqualTo(there);
    }

    @Test
    void some_days_no_one_for_hire_is_in_and_most_days_someone_is() {
        int quiet = 0;
        for (long day = 0; day < DAYS; day++) {
            var today = on(day);
            quiet += today.bands().isEmpty() && today.companions().isEmpty() ? 1 : 0;
        }
        // A sixth of the days are quiet, and some others by the dice: never always, never never.
        assertThat(quiet).isBetween(DAYS / 10, DAYS / 3);
    }

    @Test
    void one_man_stands_for_each_band_and_never_more_than_two_bands_at_once() {
        boolean sawTwo = false;
        for (long day = 0; day < DAYS; day++) {
            var bands = on(day).bands();
            assertThat(bands).hasSizeLessThanOrEqualTo(2).doesNotHaveDuplicates();
            assertThat(BANDS.stream().map(MercenaryBand::index).toList()).containsAll(bands);
            sawTwo |= bands.size() == 2;
        }
        assertThat(sawTwo).isTrue();
    }

    @Test
    void a_band_hired_is_not_in_and_only_companions_seated_there_sit_there() {
        for (long day = 0; day < 100; day++) {
            var today = Presence.of(SEED, TAVERN, day, BANDS.subList(1, 3), SEATED.subList(0, 1), List.of());
            assertThat(today.bands()).doesNotContain(0);
            assertThat(today.companions()).allMatch("osk"::equals);
            assertThat(today.visitors()).isEmpty();
        }
    }

    @Test
    void who_else_is_for_hire_changes_no_one_s_day() {
        // A band hired since, or a companion taken, sends no one else home (playtest of the slice: hiring
        // a band sent the companion one had come to ask away).
        for (long day = 0; day < 200; day++) {
            var all = on(day);
            var fewer = Presence.of(SEED, TAVERN, day, BANDS.subList(0, 1), SEATED.subList(1, 2), List.of(BARD, MERCHANT));
            assertThat(all.companions().contains("zarifa")).isEqualTo(fewer.companions().contains("zarifa"));
            assertThat(all.bands().contains(0)).isEqualTo(fewer.bands().contains(0));
        }
    }

    @Test
    void each_one_for_hire_is_in_on_about_their_share_of_days() {
        int band = 0;
        int osk = 0;
        for (long day = 0; day < DAYS; day++) {
            var today = on(day);
            band += today.bands().contains(2) ? 1 : 0;
            osk += today.companions().contains("osk") ? 1 : 0;
        }
        assertThat(osk).isBetween(DAYS * 45 / 100, DAYS * 70 / 100);
        assertThat(band).isBetween(DAYS * 15 / 100, DAYS * 55 / 100);
    }

    @Test
    void a_visitor_stays_a_few_days_in_a_row_then_leaves_within_their_round() {
        var stays = new ArrayList<Integer>();
        int run = 0;
        for (long day = 0; day < DAYS; day++) {
            boolean in = Presence.visiting(MERCHANT, SEED, TAVERN, day);
            assertThat(on(day).visitors().contains(MERCHANT)).isEqualTo(in);
            if (in) {
                run++;
                continue;
            }
            if (run > 0) {
                stays.add(run);
            }
            run = 0;
        }
        assertThat(stays).isNotEmpty().allMatch(stay -> stay >= 2 && stay <= 4 + 4);
        // Rounds of ten days at 70 %: some rounds without them, most with.
        assertThat(stays.size()).isBetween(DAYS / 10 * 4 / 10, DAYS / 10);
        for (long round = 0; round < DAYS / 10; round++) {
            long first = round * 10;
            long days = LongStream.range(first, first + 10).filter(day -> Presence.visiting(MERCHANT, SEED, TAVERN, day)).count();
            assertThat(days).isIn(0L, 2L, 3L, 4L);
        }
    }

    @Test
    void a_quiet_day_does_not_keep_a_traveller_out() {
        boolean quietWithAGuest = false;
        for (long day = 0; day < DAYS; day++) {
            var today = on(day);
            quietWithAGuest |= today.bands().isEmpty() && today.companions().isEmpty() && !today.visitors().isEmpty();
        }
        assertThat(quietWithAGuest).isTrue();
        assertThat(Presence.Today.NOBODY.empty()).isTrue();
        assertThat(new Presence.Today(List.of(), List.of(), List.of(BARD)).empty()).isFalse();
        assertThat(new Presence.Today(List.of(1), List.of(), List.of()).empty()).isFalse();
        assertThat(new Presence.Today(List.of(), List.of("osk"), List.of()).empty()).isFalse();
    }

    @Test
    void a_visitor_who_never_comes_is_never_in_and_one_who_always_comes_comes_every_round() {
        var never = new Visitor(BARD.id(), BARD.kind(), BARD.persona(), 5, 0, 1, 2);
        var always = new Visitor(BARD.id(), BARD.kind(), BARD.persona(), 5, 100, 5, 5);
        for (long day = 0; day < 100; day++) {
            assertThat(Presence.visiting(never, SEED, TAVERN, day)).isFalse();
            assertThat(Presence.visiting(always, SEED, TAVERN, day)).isTrue();
        }
    }

    @Test
    void a_visitor_must_fit_their_round() {
        assertThatThrownBy(() -> new Visitor(BARD.id(), BARD.kind(), BARD.persona(), 3, 50, 2, 4))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Visitor(BARD.id(), BARD.kind(), BARD.persona(), 3, 101, 1, 2))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Visitor(BARD.id(), BARD.kind(), BARD.persona(), 3, 50, 0, 2))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Visitor(BARD.id(), BARD.kind(), BARD.persona(), 3, 50, 2, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Visitor(BARD.id(), BARD.kind(), BARD.persona(), 0, 50, 1, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Visitor(BARD.id(), BARD.kind(), BARD.persona(), 3, -1, 1, 1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(Visitor.Kind.BOOKSELLER.key()).isEqualTo("bookseller");
    }
}
