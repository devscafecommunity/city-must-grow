package com.devscafe.citymustgrow.core.defense.cavalry;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.defense.cavalry.Saddle.Beast;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Stockpile;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** The book a mounted troop keeps of its horse: which one, where last seen, when lost, when replaced. */
class SteedLinkTest {

    private static final UUID HORSE = new UUID(7, 7);
    private static final UUID OTHER = new UUID(8, 8);
    private static final Position HERE = new Position(10, 64, -3);
    private static final ResourceId EMERALD = ResourceId.parse("minecraft:emerald");
    private static final ResourceId WHEAT = ResourceId.parse("minecraft:wheat");

    @Test
    void aTroopStartsWithNoHorse() {
        assertThat(SteedLink.NONE.steed()).isEmpty();
        assertThat(SteedLink.NONE.beast(Optional.of(Beast.BESIDE))).isEqualTo(Beast.NONE);
        assertThat(SteedLink.NONE.settled(0)).isTrue();
    }

    @Test
    void aHorseGivenIsItsAndJustChanged() {
        var link = SteedLink.NONE.given(HORSE, HERE, 100);
        assertThat(link.steed()).contains(HORSE);
        assertThat(link.lastSeen()).contains(HERE);
        assertThat(link.is(HORSE)).isTrue();
        assertThat(link.is(OTHER)).isFalse();
        assertThat(link.settled(100 + SteedLink.SETTLE_TICKS - 1)).isFalse();
        assertThat(link.settled(100 + SteedLink.SETTLE_TICKS)).isTrue();
    }

    static Stream<Arguments> sightings() {
        return Stream.of(
                Arguments.of(Optional.of(Beast.BESIDE), Beast.BESIDE),
                Arguments.of(Optional.of(Beast.NEAR), Beast.NEAR),
                Arguments.of(Optional.of(Beast.CUT_OFF), Beast.CUT_OFF),
                Arguments.of(Optional.empty(), Beast.UNSEEN));
    }

    @ParameterizedTest
    @MethodSource("sightings")
    void aKeptHorseIsWhereItWasSeen(Optional<Beast> sighting, Beast beast) {
        assertThat(SteedLink.NONE.given(HORSE, HERE, 0).beast(sighting)).isEqualTo(beast);
    }

    @Test
    void seeingItAgainMovesWhereItWasLastSeenOnly() {
        var there = new Position(1, 2, 3);
        var link = SteedLink.NONE.given(HORSE, HERE, 0).seen(there);
        assertThat(link.lastSeen()).contains(there);
        assertThat(link.steed()).contains(HORSE);
        assertThat(link.changedAt()).isZero();
    }

    @Test
    void aLostHorseIsForgottenAndRemembersWhen() {
        var link = SteedLink.NONE.given(HORSE, HERE, 0).lost(500);
        assertThat(link.steed()).isEmpty();
        assertThat(link.lastSeen()).isEmpty();
        assertThat(link.lostAt()).hasValue(500);
        assertThat(link.beast(Optional.of(Beast.BESIDE))).isEqualTo(Beast.LOST);
        // Lost twice is still lost since the first time.
        assertThat(link.lost(900).lostAt()).hasValue(500);
    }

    @Test
    void theVillageReplacesItADayLaterIfItsStockPays() {
        var link = SteedLink.NONE.given(HORSE, HERE, 0).lost(1000);
        var stock = new Stockpile();
        stock.deposit(EMERALD, 3);
        stock.deposit(WHEAT, 16);
        assertThat(link.replacementDue(1000 + SteedLink.REPLACE_AFTER - 1)).isFalse();
        assertThat(link.replacementDue(1000 + SteedLink.REPLACE_AFTER)).isTrue();
        assertThat(SteedLink.payForReplacement(stock)).isTrue();
        assertThat(stock.amount(EMERALD)).isZero();
        assertThat(stock.amount(WHEAT)).isZero();
    }

    @Test
    void aPoorVillagePaysNothingAndTriesTheNextDay() {
        var stock = new Stockpile();
        stock.deposit(EMERALD, 3);
        stock.deposit(WHEAT, 15);
        assertThat(SteedLink.payForReplacement(stock)).isFalse();
        assertThat(stock.amount(EMERALD)).isEqualTo(3);
        var link = SteedLink.NONE.given(HORSE, HERE, 0).lost(1000).retry(1000 + SteedLink.REPLACE_AFTER);
        assertThat(link.replacementDue(1000 + 2 * SteedLink.REPLACE_AFTER - 1)).isFalse();
        assertThat(link.replacementDue(1000 + 2 * SteedLink.REPLACE_AFTER)).isTrue();
    }

    @Test
    void theReplacementCostsEmeraldsAndWheatEveryVillageHas() {
        // Asserted literally: every village is founded with 40 emeralds and 80 wheat.
        assertThat(SteedLink.REPLACEMENT).extracting(price -> price.item().toString() + "x" + price.amount())
                .containsExactly("minecraft:emeraldx3", "minecraft:wheatx16");
        assertThat(SteedLink.REPLACE_AFTER).isEqualTo(24_000);
    }

    @Test
    void aReplacementIsANewHorseAndNoLongerLost() {
        var link = SteedLink.NONE.given(HORSE, HERE, 0).lost(1000).given(OTHER, HERE, 30_000);
        assertThat(link.lostAt()).isEmpty();
        assertThat(link.steed()).contains(OTHER);
        assertThat(link.replacementDue(Long.MAX_VALUE / 2)).isFalse();
    }

    @Test
    void aReleasedHorseLeavesNothingBehind() {
        assertThat(SteedLink.NONE.given(HORSE, HERE, 0).released()).isEqualTo(SteedLink.NONE);
    }

    @Test
    void mountingOrGettingOffIsAChange() {
        var link = SteedLink.NONE.given(HORSE, HERE, 0).changed(4000);
        assertThat(link.settled(4000 + SteedLink.SETTLE_TICKS - 1)).isFalse();
        assertThat(link.settled(4000 + SteedLink.SETTLE_TICKS)).isTrue();
        assertThat(link.steed()).contains(HORSE);
    }
}
