package com.devscafe.citymustgrow.core.commerce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/** The horse dealer (decision comercios §2): graded horses, the same all day, better for a rider. */
class HorseDealingTest {

    private static final long SEED = 1234L;

    @Test
    void the_dealer_has_the_same_horses_all_day_for_everyone_and_others_the_next() {
        var morning = HorseDealing.today(SEED, 10, 0, 0);
        var evening = HorseDealing.today(SEED, 10, 0, 0);
        var tomorrow = HorseDealing.today(SEED, 11, 0, 0);
        var elsewhere = HorseDealing.today(SEED + 1, 10, 0, 0);

        assertThat(evening).isEqualTo(morning);
        assertThat(tomorrow).isNotEqualTo(morning);
        assertThat(elsewhere).isNotEqualTo(morning);
    }

    @Test
    void a_novice_sees_three_common_horses_a_rider_more_and_better_grades() {
        assertThat(HorseDealing.lots(0)).isEqualTo(3);
        assertThat(HorseDealing.lots(5)).isEqualTo(4);
        assertThat(HorseDealing.lots(20)).isEqualTo(7);
        assertThat(HorseDealing.shown(0)).containsExactly(HorseGrade.NAG, HorseGrade.HACKNEY);
        assertThat(HorseDealing.shown(3)).contains(HorseGrade.COURSER).doesNotContain(HorseGrade.DESTRIER);
        assertThat(HorseDealing.shown(6)).contains(HorseGrade.DESTRIER);

        for (long day = 0; day < 200; day++) {
            assertThat(HorseDealing.today(SEED, day, 0, 0)).allSatisfy(lot ->
                    assertThat(lot.grade()).isIn(HorseGrade.NAG, HorseGrade.HACKNEY));
        }
        var seen = IntStream.range(0, 200).boxed().flatMap(day -> HorseDealing.today(SEED, day, 10, 0).stream())
                .map(HorseLot::grade).distinct().toList();
        assertThat(seen).contains(HorseGrade.COURSER, HorseGrade.DESTRIER);
    }

    @Test
    void every_horse_has_its_grades_numbers_and_a_coat_vanilla_has() {
        for (long day = 0; day < 300; day++) {
            for (var lot : HorseDealing.today(SEED, day, 20, 0)) {
                assertThat(lot.stats().within(lot.grade())).as(lot.toString()).isTrue();
                assertThat(lot.coat()).isBetween(0, HorseDealing.COATS - 1);
                assertThat(lot.stats().health()).isEqualTo(Math.rint(lot.stats().health()));
            }
        }
    }

    @Test
    void a_keen_eye_finds_horses_nearer_the_top_of_their_grade() {
        double novice = meanQuality(0);
        double master = meanQuality(14);

        // Two more looks at each number: the best of three averages 0.75 against 0.5.
        assertThat(novice).isBetween(0.42, 0.58);
        assertThat(master).isGreaterThan(novice + 0.15);
    }

    private static double meanQuality(int riding) {
        return IntStream.range(0, 400).boxed().flatMap(day -> HorseDealing.today(SEED, day, riding, 0).stream())
                .mapToDouble(lot -> lot.stats().quality(lot.grade())).average().orElseThrow();
    }

    @Test
    void the_price_follows_the_horse_and_falls_with_riding_and_trade_perks() {
        var grade = HorseGrade.HACKNEY;
        var worst = new HorseStats(grade.speed().low(), grade.jump().low(), grade.health().low());
        var best = new HorseStats(grade.speed().high(), grade.jump().high(), grade.health().high());

        assertThat(worst.quality(grade)).isZero();
        assertThat(best.quality(grade)).isEqualTo(1.0);
        // 16 x 0.75 = 12 for its worst, 16 x 1.25 = 20 for its best.
        assertThat(HorseDealing.price(grade, worst, 0, 0)).isEqualTo(12);
        assertThat(HorseDealing.price(grade, best, 0, 0)).isEqualTo(20);
        // Ten Riding levels: ten percent off; past fifteen no more.
        assertThat(HorseDealing.price(grade, best, 10, 0)).isEqualTo(18);
        assertThat(HorseDealing.price(grade, best, 20, 0)).isEqualTo(HorseDealing.price(grade, best, 15, 0)).isEqualTo(17);
        // Trade perks (basis points), within their bound.
        assertThat(HorseDealing.price(grade, best, 0, 500)).isEqualTo(19);
        assertThat(HorseDealing.price(grade, best, 0, 50_000)).isEqualTo(HorseDealing.price(grade, best, 0, 1_000));
        assertThat(HorseDealing.price(HorseGrade.DESTRIER, best, 0, 0)).isGreaterThan(HorseDealing.price(grade, best, 0, 0));
    }

    @Test
    void the_dealer_buys_back_for_half_and_never_more_than_anyone_pays() {
        var grade = HorseGrade.COURSER;
        var horse = new HorseStats(0.28, 0.8, 23);

        assertThat(HorseDealing.buyBack(grade, horse, 0)).isEqualTo((long) Math.floor(HorseDealing.worth(grade, horse) / 2));
        for (int perks : List.of(0, 300, 1_000, 99_999)) {
            assertThat(HorseDealing.buyBack(grade, horse, perks)).as("perks " + perks)
                    .isLessThan(HorseDealing.price(grade, horse, 99, perks));
        }
    }

    @Test
    void a_horse_brought_in_reads_as_the_best_grade_it_reaches_in_speed_and_health() {
        assertThat(HorseDealing.gradeOf(new HorseStats(0.30, 0.7, 28))).isEqualTo(HorseGrade.DESTRIER);
        // Fast but frail: a courser, not a warhorse.
        assertThat(HorseDealing.gradeOf(new HorseStats(0.30, 0.7, 22))).isEqualTo(HorseGrade.COURSER);
        assertThat(HorseDealing.gradeOf(new HorseStats(0.22, 0.7, 30))).isEqualTo(HorseGrade.HACKNEY);
        assertThat(HorseDealing.gradeOf(new HorseStats(0.12, 0.4, 15))).isEqualTo(HorseGrade.NAG);
    }

    @Test
    void a_riders_reading_of_the_numbers_is_in_blocks() {
        var horse = new HorseStats(0.225, 0.7, 20);
        assertThat(horse.blocksPerSecond()).isBetween(9.0, 10.0);
        assertThat(horse.jumpBlocks()).isBetween(2.6, 3.0);
        assertThat(HorseGrade.of("destrier")).isEqualTo(HorseGrade.DESTRIER);
        assertThat(HorseGrade.of("unicorn")).isEqualTo(HorseGrade.NAG);
    }
}
