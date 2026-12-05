package com.devscafe.citymustgrow.core.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.kernel.SimRandom;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;
import org.junit.jupiter.api.Test;

class RequestDeskTest {

    private static final ResourceId SMITH = ResourceId.parse("toolsmith");
    private static final ResourceId IRON = ResourceId.parse("iron_ingot");
    private static final ResourceId STICK = ResourceId.parse("stick");
    private static final ResourceId PICKAXE = ResourceId.parse("iron_pickaxe");
    private static final ResourceId DIAMOND_PICKAXE = ResourceId.parse("diamond_pickaxe");
    private static final RequestOption IRON_PICKAXE = new RequestOption(PICKAXE, Map.of(IRON, 3, STICK, 2), 1, 1);
    private static final RequestOption DIAMOND = new RequestOption(DIAMOND_PICKAXE, Map.of(ResourceId.parse("diamond"), 3, STICK, 2), 4, 13);
    private static final RareEnchant MENDING = new RareEnchant(RareEnchant.MENDING, 5, 1, 24);

    private static final RequestRules RULES = new RequestRules(Map.of(SMITH, List.of(IRON_PICKAXE, DIAMOND)), List.of(MENDING),
            RequestRules.DEFAULT_WINDOW_TOPS, 1100, 1, 300, RequestRules.Limits.defaults());

    private static long milli(ResourceId material) {
        return material.equals(IRON) ? 250 : material.equals(STICK) ? 10 : 1000;
    }

    @Test
    void windows_never_leave_the_vanilla_range_even_if_the_data_pack_asks() {
        var wild = new RequestRules(Map.of(), List.of(), List.of(0, 3, 50, 99, 1000), 10, 1, 0, RequestRules.Limits.defaults());

        for (int level = 1; level <= 5; level++) {
            assertThat(wild.window(level).min()).isEqualTo(Quality.VANILLA_MIN);
            assertThat(wild.window(level).max()).isBetween(Quality.VANILLA_MIN, Quality.VANILLA_MAX);
        }
        assertThat(wild.window(5).max()).isEqualTo(Quality.VANILLA_MAX);
        assertThat(wild.premiumPermille()).as("a premium below the vanilla route is lifted to it").isEqualTo(1000);
        assertThat(wild.window(0)).as("a nonsense level is clamped").isEqualTo(wild.window(1));
        assertThat(wild.window(9)).isEqualTo(wild.window(5));
    }

    @Test
    void a_range_outside_vanilla_cannot_exist() {
        assertThatThrownBy(() -> new Quality.Range(4, 10)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Quality.Range(5, 20)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Quality.slice(new Quality.Range(5, 19), 4)).isInstanceOf(IllegalArgumentException.class);
    }

    @Property
    void a_roll_stays_inside_its_slice_inside_the_window(@ForAll long seed, @ForAll @IntRange(min = 1, max = 5) int level,
                                                          @ForAll @IntRange(min = 0, max = 3) int grade) {
        var window = RULES.window(level);
        var slice = Quality.slice(window, grade);

        int levels = Quality.roll(SimRandom.seeded(seed), window, grade);

        assertThat(slice.contains(levels)).isTrue();
        assertThat(window.contains(levels)).isTrue();
        assertThat(levels).isBetween(Quality.VANILLA_MIN, Math.min(Quality.VANILLA_MAX, window.max()));
    }

    @Test
    void paying_for_a_higher_grade_moves_the_average_up_inside_the_window() {
        var window = RULES.window(5);
        double previous = -1;
        for (int grade = 0; grade < Quality.GRADES; grade++) {
            double mean = mean(window, grade);
            assertThat(mean).as("grade %d", grade).isGreaterThan(previous);
            previous = mean;
        }
        assertThat(Quality.slice(window, 0).min()).isEqualTo(window.min());
        assertThat(Quality.slice(window, Quality.GRADES - 1).max()).isEqualTo(window.max());
    }

    @Test
    void the_distribution_is_truncated_not_piled_up_at_the_edges() {
        var window = RULES.window(5);
        var counts = new TreeMap<Integer, Integer>();
        var random = SimRandom.seeded(7);
        for (int i = 0; i < 20_000; i++) {
            counts.merge(Quality.roll(random, window, 3), 1, Integer::sum);
        }

        var slice = Quality.slice(window, 3);
        assertThat(counts.firstKey()).isGreaterThanOrEqualTo(slice.min());
        assertThat(counts.lastKey()).isLessThanOrEqualTo(slice.max());
        int middle = counts.get((slice.min() + slice.max()) / 2);
        assertThat(counts.get(slice.max())).as("no spike at the cap").isLessThan(middle);
        assertThat(counts.get(slice.min())).as("no spike at the floor").isLessThan(middle);
    }

    @Test
    void rolls_are_deterministic_for_a_seed() {
        var window = RULES.window(3);

        var first = SimRandom.seeded(99).fork(4);
        var second = SimRandom.seeded(99).fork(4);

        for (int i = 0; i < 50; i++) {
            assertThat(Quality.roll(first, window, 2)).isEqualTo(Quality.roll(second, window, 2));
        }
    }

    @Test
    void a_young_villager_cannot_make_what_needs_a_master() {
        var young = RequestDesk.quote(RULES, SMITH, 2, DIAMOND_PICKAXE, 0, Optional.empty(), RequestDeskTest::milli);
        var elsewhere = RequestDesk.quote(RULES, ResourceId.parse("farmer"), 5, PICKAXE, 0, Optional.empty(), RequestDeskTest::milli);

        assertThat(young.refusal()).contains(RequestDesk.Refusal.LEVEL_TOO_LOW);
        assertThat(elsewhere.refusal()).contains(RequestDesk.Refusal.NOT_OFFERED);
        assertThat(RequestDesk.quote(RULES, SMITH, 4, DIAMOND_PICKAXE, 0, Optional.empty(), RequestDeskTest::milli).quote()).isPresent();
    }

    @Test
    void bad_grades_and_unknown_or_unearned_rare_enchantments_are_refused() {
        assertThat(RequestDesk.quote(RULES, SMITH, 5, PICKAXE, 4, Optional.empty(), RequestDeskTest::milli).refusal())
                .contains(RequestDesk.Refusal.BAD_GRADE);
        assertThat(RequestDesk.quote(RULES, SMITH, 5, PICKAXE, -1, Optional.empty(), RequestDeskTest::milli).refusal())
                .contains(RequestDesk.Refusal.BAD_GRADE);
        assertThat(RequestDesk.quote(RULES, SMITH, 5, PICKAXE, 0, Optional.of(ResourceId.parse("sharpness")), RequestDeskTest::milli)
                .refusal()).contains(RequestDesk.Refusal.RARE_UNKNOWN);
        assertThat(RequestDesk.quote(RULES, SMITH, 4, PICKAXE, 0, Optional.of(RareEnchant.MENDING), RequestDeskTest::milli)
                .refusal()).contains(RequestDesk.Refusal.RARE_LEVEL_TOO_LOW);
    }

    @Test
    void mending_is_only_for_the_last_villager_level_and_costs_extra() {
        var plain = RequestDesk.quote(RULES, SMITH, 5, PICKAXE, 3, Optional.empty(), RequestDeskTest::milli).quote().orElseThrow();
        var mending = RequestDesk.quote(RULES, SMITH, 5, PICKAXE, 3, Optional.of(RareEnchant.MENDING), RequestDeskTest::milli)
                .quote().orElseThrow();

        assertThat(mending.rare()).contains(MENDING);
        assertThat(mending.fee()).isEqualTo(plain.fee() + MENDING.surcharge());
    }

    @Test
    void a_better_grade_never_costs_less() {
        for (int level = 1; level <= 5; level++) {
            long previous = 0;
            for (int grade = 0; grade < Quality.GRADES; grade++) {
                long fee = RequestDesk.quote(RULES, SMITH, level, PICKAXE, grade, Optional.empty(), RequestDeskTest::milli)
                        .quote().orElseThrow().fee();
                assertThat(fee).isGreaterThanOrEqualTo(previous);
                previous = fee;
            }
        }
    }

    @Property
    void a_request_is_never_cheaper_than_the_vanilla_route(@ForAll @IntRange(min = 1, max = 5) int level,
                                                           @ForAll @IntRange(min = 0, max = 3) int grade,
                                                           @ForAll @IntRange(min = 0, max = 64) int base,
                                                           @ForAll @IntRange(min = 1000, max = 4000) int premium,
                                                           @ForAll @LongRange(min = 0, max = 5000) long materialMilli,
                                                           @ForAll long seed) {
        var option = new RequestOption(PICKAXE, Map.of(IRON, 3), 1, base);
        var rules = new RequestRules(Map.of(SMITH, List.of(option)), List.of(), RequestRules.DEFAULT_WINDOW_TOPS, premium, 1, 0,
                RequestRules.Limits.defaults());
        var quote = RequestDesk.quote(rules, SMITH, level, PICKAXE, grade, Optional.empty(), material -> materialMilli)
                .quote().orElseThrow();

        int levels = Quality.roll(SimRandom.seeded(seed), quote.window(), grade);

        long materials = 3 * materialMilli / 1000;
        assertThat(quote.fee() + materials)
                .as("fee %d + materials %d against the vanilla route for %d levels", quote.fee(), materials, levels)
                .isGreaterThanOrEqualTo(RequestDesk.vanillaRoute(option, levels));
    }

    @Test
    void the_fee_is_derived_from_the_materials_and_never_below_the_minimum() {
        var rich = RequestDesk.quote(RULES, SMITH, 1, PICKAXE, 0, Optional.empty(), material -> 100_000).quote().orElseThrow();
        var poor = RequestDesk.quote(RULES, SMITH, 1, PICKAXE, 0, Optional.empty(), material -> 0).quote().orElseThrow();

        assertThat(rich.fee()).as("materials worth more than the route leave the minimum").isEqualTo(RULES.minFee());
        assertThat(poor.fee()).as("worthless materials: the whole vanilla route plus premium")
                .isEqualTo(Math.ceilDiv(RequestDesk.vanillaRoute(IRON_PICKAXE, poor.slice().max()) * 1100L, 1000L));
    }

    private static double mean(Quality.Range window, int grade) {
        var random = SimRandom.seeded(31).fork(grade);
        long sum = 0;
        int rolls = 10_000;
        for (int i = 0; i < rolls; i++) {
            sum += Quality.roll(random, window, grade);
        }
        return sum / (double) rolls;
    }
}
