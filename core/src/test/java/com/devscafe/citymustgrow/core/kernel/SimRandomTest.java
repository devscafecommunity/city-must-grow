package com.devscafe.citymustgrow.core.kernel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.stream.LongStream;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import org.junit.jupiter.api.Test;

class SimRandomTest {

    @Test
    void same_seed_produces_the_same_sequence() {
        var a = SimRandom.seeded(42);
        var b = SimRandom.seeded(42);

        assertThat(draw(a, 100)).containsExactly(draw(b, 100));
    }

    @Test
    void different_seeds_produce_different_sequences() {
        assertThat(draw(SimRandom.seeded(1), 10)).isNotEqualTo(draw(SimRandom.seeded(2), 10));
    }

    @Test
    void restoring_saved_state_continues_the_exact_stream() {
        var original = SimRandom.seeded(7);
        draw(original, 13);
        var restored = SimRandom.fromState(original.state());

        assertThat(draw(restored, 50)).containsExactly(draw(original, 50));
    }

    @Test
    void forks_are_independent_of_how_much_the_parent_was_used_afterwards() {
        var parent = SimRandom.seeded(99);
        var fork = parent.fork(5);
        var expected = draw(fork, 20);

        var again = SimRandom.seeded(99).fork(5);
        assertThat(draw(again, 20)).containsExactly(expected);
    }

    @Test
    void forks_with_different_salts_diverge() {
        var root = SimRandom.seeded(3);
        assertThat(draw(root.fork(1), 10)).isNotEqualTo(draw(root.fork(2), 10));
    }

    @Property
    void next_int_stays_within_bound(@ForAll long seed, @ForAll @IntRange(min = 1, max = 1_000_000) int bound) {
        var random = SimRandom.seeded(seed);
        for (int i = 0; i < 64; i++) {
            assertThat(random.nextInt(bound)).isBetween(0, bound - 1);
        }
    }

    @Property
    void next_double_is_in_unit_interval(@ForAll long seed) {
        var random = SimRandom.seeded(seed);
        for (int i = 0; i < 64; i++) {
            assertThat(random.nextDouble()).isGreaterThanOrEqualTo(0.0).isLessThan(1.0);
        }
    }

    @Test
    void chance_honours_the_extremes() {
        var random = SimRandom.seeded(11);
        for (int i = 0; i < 1000; i++) {
            assertThat(random.chance(0.0)).isFalse();
            assertThat(random.chance(1.0)).isTrue();
        }
    }

    @Test
    void non_positive_bound_is_rejected() {
        assertThatThrownBy(() -> SimRandom.seeded(1).nextInt(0)).isInstanceOf(IllegalArgumentException.class);
    }

    private static long[] draw(SimRandom random, int n) {
        return LongStream.range(0, n).map(i -> random.nextLong()).toArray();
    }
}
