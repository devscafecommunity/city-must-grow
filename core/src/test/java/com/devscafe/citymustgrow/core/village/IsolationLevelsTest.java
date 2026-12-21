package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.IntStream;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.LongRange;
import org.junit.jupiter.api.Test;

class IsolationLevelsTest {

    private static final IsolationLevels RULE = IsolationLevels.DEFAULT;

    /** The level drawn with no jitter: the middle of the jitter table. */
    private static final long STEADY = 50;

    @Test
    void theMoreRemoteTheHigherTheLevelFromHamletToKingdom() {
        assertThat(RULE.level(new Isolation(150, 6), STEADY)).isEqualTo(VillageLevel.HAMLET);
        assertThat(RULE.level(new Isolation(500, 3), STEADY)).isEqualTo(VillageLevel.VILLAGE);
        assertThat(RULE.level(new Isolation(650, 2), STEADY)).isEqualTo(VillageLevel.TOWN);
        assertThat(RULE.level(new Isolation(700, 1), STEADY)).isEqualTo(VillageLevel.WALLED_TOWN);
        assertThat(RULE.level(new Isolation(850, 0), STEADY)).isEqualTo(VillageLevel.CITY);
        // Nothing within 1200 blocks: the seat of a kingdom.
        assertThat(RULE.level(new Isolation(1_200, 0), STEADY)).isEqualTo(VillageLevel.CAPITAL);
        assertThat(RULE.level(new Isolation(1_199, 0), STEADY)).isEqualTo(VillageLevel.CITY);
    }

    @Test
    void theSeedNudgesALevelOneUpOrDownSometimes() {
        var town = new Isolation(650, 2);

        assertThat(RULE.level(town, 0)).isEqualTo(VillageLevel.VILLAGE);
        assertThat(RULE.level(town, 19)).isEqualTo(VillageLevel.VILLAGE);
        assertThat(RULE.level(town, 20)).isEqualTo(VillageLevel.TOWN);
        assertThat(RULE.level(town, 79)).isEqualTo(VillageLevel.TOWN);
        assertThat(RULE.level(town, 80)).isEqualTo(VillageLevel.WALLED_TOWN);
        assertThat(RULE.level(town, 99)).isEqualTo(VillageLevel.WALLED_TOWN);
        // The draw is any long: only its remainder by 100 counts.
        assertThat(RULE.level(town, -1)).isEqualTo(RULE.level(town, 99));
    }

    @Test
    void neverBelowAHamletNorAboveAKingdom() {
        assertThat(RULE.level(new Isolation(0, 20), 0)).isEqualTo(VillageLevel.HAMLET);
        assertThat(RULE.level(new Isolation(4_000, 0), 99)).isEqualTo(VillageLevel.CAPITAL);
    }

    /** Decision formula-das-vilas §6.2: a village never grows past half the way to its nearest neighbour. */
    @Test
    void aVillageNeverOutgrowsHalfTheWayToItsNeighbour() {
        // Remote by the crowd's measure (none round), but a neighbour 160 blocks off: a capital (85 blocks) does not fit.
        assertThat(RULE.level(new Isolation(160, 0), 99)).isLessThan(VillageLevel.CAPITAL);
        assertThat(IsolationLevels.fits(VillageLevel.CAPITAL, 170)).isTrue();
        assertThat(IsolationLevels.fits(VillageLevel.CAPITAL, 169)).isFalse();
        assertThat(IsolationLevels.fits(VillageLevel.HAMLET, 40)).isTrue();
        assertThat(IsolationLevels.fits(VillageLevel.HAMLET, 39)).isFalse();
        // Even a hamlet is born where nothing fits: there is a village there all the same.
        assertThat(RULE.level(new Isolation(10, 0), 99)).isEqualTo(VillageLevel.HAMLET);
    }

    @Test
    void theOddsOfEachLevelAddUpAndFollowTheBand() {
        var odds = RULE.odds(new Isolation(650, 2));

        assertThat(odds).containsExactly(0.0, 0.2, 0.6, 0.2, 0.0, 0.0);
        assertThat(RULE.expected(new Isolation(650, 2))).isEqualTo(3.0, org.assertj.core.data.Offset.offset(1e-9));
    }

    @Test
    void aWellSpreadWorldHasEveryLevel() {
        var seen = IntStream.rangeClosed(0, 60).map(step -> RULE.level(new Isolation(100 + step * 20, 1), step * 37L))
                .distinct().sorted().boxed().toList();

        assertThat(seen).containsExactly(1, 2, 3, 4, 5, 6);
    }

    @Test
    void aTableThatDoesNotRiseOrCoverEveryDrawIsRefused() {
        var jitter = IsolationLevels.DEFAULT.jitter();
        var bands = IsolationLevels.DEFAULT.bands();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new IsolationLevels(
                java.util.List.of(new IsolationLevels.Band(10, 1)), jitter)).isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new IsolationLevels(
                java.util.List.of(new IsolationLevels.Band(0, 3), new IsolationLevels.Band(100, 2)), jitter))
                .isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new IsolationLevels(
                java.util.List.of(new IsolationLevels.Band(0, 1), new IsolationLevels.Band(0, 2)), jitter))
                .isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new IsolationLevels(bands,
                java.util.List.of(new IsolationLevels.Nudge(50, 0)))).isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> new IsolationLevels(java.util.List.of(), jitter))
                .isInstanceOf(IllegalArgumentException.class);
    }

    /** The user's rule: the more isolated a village, the higher its chances; never a lower expected level. */
    @Property
    void moreIsolatedNeverExpectsALowerLevel(@ForAll @IntRange(min = 0, max = 2_000) int nearest,
                                             @ForAll @IntRange(min = 0, max = 400) int farther,
                                             @ForAll @IntRange(min = 0, max = 12) int crowd,
                                             @ForAll @IntRange(min = 0, max = 12) int fewer) {
        var near = new Isolation(nearest, crowd);
        var far = new Isolation(nearest + farther, Math.max(0, crowd - fewer));

        assertThat(RULE.expected(far)).isGreaterThanOrEqualTo(RULE.expected(near));
    }

    /** And not only on average: for the same draw of the seed, never a lower level. */
    @Property
    void forTheSameDrawMoreIsolatedIsNeverLower(@ForAll @IntRange(min = 0, max = 2_000) int nearest,
                                               @ForAll @IntRange(min = 0, max = 400) int farther,
                                               @ForAll @IntRange(min = 0, max = 12) int crowd,
                                               @ForAll @LongRange(min = Long.MIN_VALUE, max = Long.MAX_VALUE) long draw) {
        var near = new Isolation(nearest, crowd);
        var far = new Isolation(nearest + farther, crowd);
        int level = RULE.level(near, draw);

        assertThat(RULE.level(far, draw)).isGreaterThanOrEqualTo(level);
        assertThat(level).isBetween(VillageLevel.HAMLET, VillageLevel.CAPITAL);
    }
}
