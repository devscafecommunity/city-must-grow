package com.devscafe.citymustgrow.core.progression;

import static org.assertj.core.api.Assertions.assertThat;

import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.LongRange;
import org.junit.jupiter.api.Test;

class XpCurveTest {

    @Test
    void each_level_asks_for_more_than_the_last_as_the_decision_says() {
        // Decision ficha-do-jogador §3: 50 × L × (L + 3).
        assertThat(XpCurve.threshold(0)).isZero();
        assertThat(XpCurve.threshold(1)).isEqualTo(200);
        assertThat(XpCurve.threshold(2)).isEqualTo(500);
        assertThat(XpCurve.threshold(3)).isEqualTo(900);
        assertThat(XpCurve.threshold(5)).isEqualTo(2000);
        assertThat(XpCurve.threshold(10)).isEqualTo(6500);
        assertThat(XpCurve.threshold(20)).isEqualTo(23000);
    }

    @Test
    void the_level_is_the_last_threshold_reached_and_never_past_twenty() {
        assertThat(XpCurve.level(0)).isZero();
        assertThat(XpCurve.level(199)).isZero();
        assertThat(XpCurve.level(200)).isEqualTo(1);
        assertThat(XpCurve.level(499)).isEqualTo(1);
        assertThat(XpCurve.level(500)).isEqualTo(2);
        assertThat(XpCurve.level(23000)).isEqualTo(20);
        assertThat(XpCurve.level(Long.MAX_VALUE)).isEqualTo(20);
        assertThat(XpCurve.MAX_LEVEL).isEqualTo(20);
    }

    @Test
    void progress_is_what_was_done_of_the_level_under_way() {
        var progress = XpCurve.progress(650);
        assertThat(progress.level()).isEqualTo(2);
        assertThat(progress.into()).isEqualTo(150);
        assertThat(progress.span()).isEqualTo(400);
        assertThat(progress.fraction()).isEqualTo(150 / 400.0);
        var top = XpCurve.progress(99_999);
        assertThat(top.level()).isEqualTo(20);
        assertThat(top.span()).isZero();
        assertThat(top.fraction()).isEqualTo(1.0);
    }

    @Property
    void the_level_never_falls_as_experience_grows(@ForAll @LongRange(min = 0, max = 40_000) long xp,
                                                   @ForAll @LongRange(min = 0, max = 5_000) long more) {
        assertThat(XpCurve.level(xp + more)).isGreaterThanOrEqualTo(XpCurve.level(xp));
        int level = XpCurve.level(xp);
        assertThat(XpCurve.threshold(level)).isLessThanOrEqualTo(xp);
        if (level < XpCurve.MAX_LEVEL) {
            assertThat(XpCurve.threshold(level + 1)).isGreaterThan(xp);
        }
    }
}
