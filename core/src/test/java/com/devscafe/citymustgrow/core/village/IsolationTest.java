package com.devscafe.citymustgrow.core.village;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.devscafe.citymustgrow.core.village.Isolation.Spot;
import java.util.List;
import org.junit.jupiter.api.Test;

class IsolationTest {

    private static final Spot HERE = new Spot(1_000, -2_000);

    @Test
    void theNearestVillageAndTheCrowdWithinItsReachAreMeasured() {
        var others = List.of(new Spot(1_300, -2_000), new Spot(1_000, -1_400), new Spot(1_700, -2_000), new Spot(3_000, -2_000));

        var isolation = Isolation.of(HERE, others, 1_024);

        assertThat(isolation.nearest()).isEqualTo(300);
        // 300, 600 and 700 blocks away are within the crowd's reach (768); 2000 is not.
        assertThat(isolation.crowd()).isEqualTo(3);
    }

    @Test
    void aVillageAloneIsAsFarAsTheReachLooks() {
        var isolation = Isolation.of(HERE, List.of(new Spot(5_000, 5_000)), 1_024);

        assertThat(isolation.nearest()).isEqualTo(1_024);
        assertThat(isolation.crowd()).isZero();
    }

    @Test
    void theVillageItselfIsNoNeighbour() {
        var isolation = Isolation.of(HERE, List.of(HERE, new Spot(1_000, -1_500)), 1_024);

        assertThat(isolation.nearest()).isEqualTo(500);
        assertThat(isolation.crowd()).isEqualTo(1);
    }

    @Test
    void distancesAreStraightLinesRoundedDown() {
        var isolation = Isolation.of(new Spot(0, 0), List.of(new Spot(300, 400), new Spot(500, 500)), 2_000);

        assertThat(isolation.nearest()).isEqualTo(500);
    }

    @Test
    void aCrowdMakesAVillageLessRemoteThanItsNearestNeighbourAlone() {
        var alone = new Isolation(600, 0);
        var amongFew = new Isolation(600, 2);
        var amongMany = new Isolation(600, 4);
        var thronged = new Isolation(600, 9);

        assertThat(alone.remoteness()).isEqualTo(750);
        assertThat(amongFew.remoteness()).isEqualTo(600);
        assertThat(amongMany.remoteness()).isEqualTo(510);
        assertThat(thronged.remoteness()).isEqualTo(420);
    }

    @Test
    void noNegativeMeasures() {
        assertThatThrownBy(() -> new Isolation(-1, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Isolation(10, -1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Isolation.of(HERE, List.of(), 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
