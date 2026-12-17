package com.devscafe.citymustgrow.core.social;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class RelationTest {

    @Test
    void a_stranger_is_neutral() {
        assertThat(Relation.STRANGER.value()).isZero();
        assertThat(Relation.STRANGER.band()).isEqualTo(Band.NEUTRAL);
    }

    @Test
    void the_bands_follow_the_value() {
        assertThat(Band.of(-51)).isEqualTo(Band.HOSTILE);
        assertThat(Band.of(-50)).isEqualTo(Band.WARY);
        assertThat(Band.of(-11)).isEqualTo(Band.WARY);
        assertThat(Band.of(-10)).isEqualTo(Band.NEUTRAL);
        assertThat(Band.of(10)).isEqualTo(Band.NEUTRAL);
        assertThat(Band.of(11)).isEqualTo(Band.FRIENDLY);
        assertThat(Band.of(41)).isEqualTo(Band.FRIEND);
        assertThat(Band.of(76)).isEqualTo(Band.CONFIDANT);
        assertThat(Band.FRIEND.atLeast(Band.FRIENDLY)).isTrue();
        assertThat(Band.WARY.atLeast(Band.NEUTRAL)).isFalse();
        assertThat(Band.CONFIDANT.key()).isEqualTo("confidant");
    }

    @Test
    void it_stays_within_its_bounds() {
        assertThat(Relation.STRANGER.moved(500).value()).isEqualTo(Relation.MAX);
        assertThat(Relation.STRANGER.moved(-500).value()).isEqualTo(Relation.MIN);
    }

    @Test
    void the_first_talk_of_a_day_is_worth_a_point_and_talk_alone_makes_no_friends() {
        var once = Relation.STRANGER.talked(3);
        assertThat(once.value()).isEqualTo(1);
        assertThat(once.talked(3).value()).as("again the same day").isEqualTo(1);
        assertThat(once.talked(4).value()).isEqualTo(2);

        var acquainted = new Relation(Relation.TALK_CAP, 0, -1, 0);
        assertThat(acquainted.talked(9).value()).isEqualTo(Relation.TALK_CAP);
    }

    @Test
    void gifts_of_one_day_are_worth_less_and_less_but_a_bad_gift_counts_whole() {
        var first = Relation.STRANGER.gifted(10, 5);
        assertThat(first.value()).isEqualTo(10);
        var second = first.gifted(10, 5);
        assertThat(second.value()).isEqualTo(15);
        var third = second.gifted(10, 5);
        assertThat(third.value()).isEqualTo(18);
        assertThat(third.gifted(10, 6).value()).as("a new day").isEqualTo(28);
        assertThat(third.gifted(-4, 5).value()).isEqualTo(14);
        assertThat(first.giftGain(10, 5)).isEqualTo(5);
    }
}
